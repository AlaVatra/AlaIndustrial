package dev.alaindustrial;

import dev.alaindustrial.client.AlaClientConfig;
import dev.alaindustrial.client.ClientContentManifest;
import dev.alaindustrial.client.ClientSetup;
import dev.alaindustrial.client.screen.AlaConfigScreen;
import dev.alaindustrial.client.ModKeyMappings;
import dev.alaindustrial.client.tooltip.MachineTooltips;
import dev.alaindustrial.client.render.CableGhostGizmos;
import dev.alaindustrial.client.neoforge.NeoForgeNetworkVisualization;
import dev.alaindustrial.registry.ModPlayerAttachments;
import dev.alaindustrial.registry.neoforge.ModAttachmentsNeoForge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.fml.ModContainer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ExtractBlockOutlineRenderStateEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * NeoForge client entrypoint (MOD-022 Phase 3). A {@code dist = Dist.CLIENT} companion to
 * {@link IndustrializationNeoForge} — NeoForge instantiates it only on the physical client and
 * injects the mod event bus, mirroring the Fabric {@code IndustrializationClient} client initializer.
 *
 * <p>Its job is the machine screen binding: on 26.4 a screen constructor is an entry of the client registry
 * {@code ClientRegistries.MENU_SCREEN}, written on that registry's {@link RegisterEvent} — the NeoForge counterpart
 * to the Fabric {@code Registry.register(BuiltInClientRegistries.MENU_SCREEN, ...)} calls.
 */
@Mod(value = Industrialization.MOD_ID, dist = {Dist.CLIENT})
public final class IndustrializationNeoForgeClient {

	/**
	 * MOD-137: the constructor is a table of contents. {@link #registerClientEvents} keeps every
	 * listener registration in one method rather than splitting mod-bus from game-bus, because the
	 * original order interleaves the two buses and reordering across that boundary is avoided.
	 */
	public IndustrializationNeoForgeClient(IEventBus modBus, ModContainer container) {
		initClientConfig(container);
		registerClientEvents(modBus);
		// MOD-133/MOD-483: the dashboard and the skill screen read the local player's synced attachments
		// through their client caches — one loop over the shared list (MOD-708).
		for (ModPlayerAttachments.PlayerAttachmentDef<?> def
				: ModPlayerAttachments.PLAYER_ATTACHMENTS) {
			bindClientCache(def);
		}

		Industrialization.LOGGER.info("Industrialization (NeoForge client) initialized.");
	}

	/** Initialises the client config screen state and the config-screen factory. */
	private void initClientConfig(ModContainer container) {
		AlaClientConfig.init(FMLPaths.CONFIGDIR.get());
		container.registerExtensionPoint(IConfigScreenFactory.class,
				(modContainer, parent) -> new AlaConfigScreen(parent));
	}

	/**
	 * Registers every client-side listener in the original order. The order interleaves mod-bus
	 * registrations (menu screens, particle providers, tooltip factories, renderers, layer definitions,
	 * key mappings, GUI layers) with game-bus registrations (item tooltips, world overlays, client tick,
	 * disconnect cleanup) and the one-off client setup steps (ClientSetup.STEPS). MOD-137 kept it as
	 * one method to preserve that order; MOD-706 cut it into three consecutive slices called in that same
	 * order, so no registration moved across another.
	 */
	private void registerClientEvents(IEventBus modBus) {
		registerContentListeners(modBus);
		registerClientHooks();
		registerInputAndHud(modBus);
	}

	/**
	 * The first slice of {@link #registerClientEvents}: menu screens, root-soil models, the client setup steps, fluid
	 * models and particles, block tints, the pouch tooltip, block-entity renderers and model layers.
	 */
	private void registerContentListeners(IEventBus modBus) {
		// 26.4: menu screens, block-entity and entity renderers, particle providers and the item model / tint source
		// codecs are entries of the client registries, all written on their RegisterEvent (it fires once per registry,
		// the client ones after every common registry is filled).
		modBus.addListener(this::registerMenuScreens);
		modBus.addListener(this::registerRenderers);
		modBus.addListener(IndustrializationNeoForgeClient::registerItemModelCodecs);
		dev.alaindustrial.client.neoforge.NeoForgeRootSoilModels.init();
		modBus.addListener(dev.alaindustrial.client.neoforge.NeoForgeRootSoilModels::onBake);
		modBus.addListener(dev.alaindustrial.client.neoforge.NeoForgePiezoPlateModels::onBake);
		// MOD-962: the one-off client setup calls (item tints, oil fog, machine hum, ...), the list Fabric replays
		// in onInitializeClient. FMLClientSetupEvent runs in ClientModLoader.finish(), before Minecraft starts
		// the first resource reload, so the item-model codecs are in place when the models are parsed;
		// enqueueWork puts the loop on the render thread. MOD-248: NeoForge's IClientFluidTypeExtensions
		// overlay hook is deliberately left unregistered for the oil fog - see OilScreenEffects.
		modBus.addListener((net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) -> event.enqueueWork(() -> {
			for (ClientSetup.Step step : ClientSetup.STEPS) {
				step.run().run();
			}
		}));
		registerFluidModelsAndParticles(modBus);
		// MOD-118: the incubator dome takes the colour of the glass it was built from — the mod's
		// first block colour provider. Verified pattern (neoforge-26.2.0.67):
		// RegisterColorHandlersEvent.BlockTintSources#register(List<BlockTintSource>, Block...), the
		// same signature as the Fabric BlockColorRegistry call in IndustrializationClient, with the
		// list index being the model's tintindex. 26.2 dropped BlockColor: a tint layer is a
		// BlockTintSource and the in-world hook is colorInWorld(state, level, pos).
		// MOD-403: the pairs themselves come from the shared ClientContentManifest, so this list cannot
		// drift from the Fabric one any more; only the event call stays loader-specific.
		modBus.addListener((net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.BlockTintSources event) -> {
			for (ClientContentManifest.BlockTintDef def : ClientContentManifest.BLOCK_TINTS) {
				event.register(def.sources(), def.block().get());
			}
		});
		// Battery Pouch bundle-style tooltip (MOD-052) — NeoForge counterpart to the Fabric
		// ClientTooltipComponentCallback mapping in IndustrializationClient.
		modBus.addListener((net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent event) ->
				event.register(dev.alaindustrial.item.energy.PouchTooltip.class,
						dev.alaindustrial.client.tooltip.PouchClientTooltip::new));
		// The model layers the block-entity renderers bake, the NeoForge counterpart to the Fabric
		// ModelLayerRegistry calls in IndustrializationClient (the renderers themselves: registerRenderers above).
		modBus.addListener(this::registerLayerDefinitions);
	}

	/**
	 * Fluid models and particle providers from the shared {@link ClientContentManifest} (MOD-238, MOD-706) —
	 * the same lists the Fabric client replays. A fluid model is registered on the fluid the registry holds
	 * under the entry's id (26.4: one fluid per liquid); the {@code RegisterFluidModelsEvent} fires after every fluid
	 * is registered. A particle provider is an entry of the {@code PARTICLE_PROVIDER} client registry on 26.4, its
	 * sprite set made by NeoForge's {@code ParticleResources.instantiateSpriteParticleRegistration}.
	 */
	private void registerFluidModelsAndParticles(IEventBus modBus) {
		modBus.addListener((net.neoforged.neoforge.client.event.RegisterFluidModelsEvent event) -> {
			for (ClientContentManifest.FluidModelDef def : ClientContentManifest.FLUID_MODELS) {
				event.register(def.stillFluid(), def.model());
			}
		});
		modBus.addListener((RegisterEvent event) -> event.register(ClientRegistries.PARTICLE_PROVIDER, helper -> {
			ClientContentManifest.ParticleRegistrar registrar = new ClientContentManifest.ParticleRegistrar() {
				@Override
				public <T extends net.minecraft.core.particles.ParticleOptions> void register(
						net.minecraft.core.particles.ParticleType<T> type,
						java.util.function.Function<net.minecraft.client.particle.SpriteSet,
								net.minecraft.client.particle.ParticleProvider<T>> factory) {
					helper.register(BuiltInRegistries.PARTICLE_TYPE.getKey(type),
							net.minecraft.client.particle.ParticleResources.instantiateSpriteParticleRegistration(
									type, factory::apply));
				}
			};
			for (ClientContentManifest.ParticleProviderDef<?> def : ClientContentManifest.PARTICLE_PROVIDERS) {
				def.bindTo(registrar);
			}
		}));
	}

	/** The second slice of {@link #registerClientEvents}: item tooltips and world overlays. */
	private void registerClientHooks() {
		// Hover tooltips for machine block items + the Network Analyzer. Counterpart to the Fabric
		// ItemTooltipCallback in IndustrializationClient; the content is loader-neutral in MachineTooltips.
		// ItemTooltipEvent fires on the game bus (client only), so it goes on NeoForge.EVENT_BUS.
		NeoForge.EVENT_BUS.addListener((ItemTooltipEvent event) ->
				MachineTooltips.append(event.getItemStack(), event.getToolTip(), Minecraft.getInstance().hasShiftDown()));
		// World overlays (counterparts to the Fabric NetworkVisualizationClient + CablePlacementPreview).
		// The analyzer overlay submits per-frame custom geometry: SubmitCustomGeometryEvent exposes the
		// render-time SubmitNodeCollector (RenderLevelStageEvent does not), firing at the same frame point
		// as the Fabric AFTER_TRANSLUCENT_FEATURES hook — full visual parity via the common
		// NetworkOverlayRenderer (MOD-033/MOD-060). The cable ghost stays on the vanilla per-tick gizmo
		// API: a static block-shaped preview gains nothing from per-frame submission.
		NeoForge.EVENT_BUS.addListener(NeoForgeNetworkVisualization::onSubmitCustomGeometry);
		NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> CableGhostGizmos.tick());
		// MOD-778: the shared block outlines. LOWEST so every other listener has had its say (and added its
		// custom renderers) before the outline is decided.
		NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, IndustrializationNeoForgeClient::replaceBlockOutline);
		// MOD-961: the slingshot's pouch hand and zoom, the Electric Bow's hidden hand and zoom (the Fabric client
		// does this by optional mixins).
		dev.alaindustrial.client.neoforge.NeoForgeSlingshotHooks.register();
		dev.alaindustrial.client.neoforge.NeoForgeElectricBowHooks.register();
		// MOD-905: the to-do clipboard held in the hands like a map.
		dev.alaindustrial.client.neoforge.NeoForgeTodoClipboardHooks.register();
	}

	/**
	 * Replays the shared {@link ClientContentManifest#BLOCK_OUTLINES} (MOD-778): the first entry that answers
	 * for the hovered block becomes the extracted outline's shape. The event fires before vanilla builds the
	 * render state, and cancelling it leaves the field to whoever set it — so the state is built here with
	 * the event's own translucency, contrast and custom renderers, and vanilla draws it with its usual
	 * styling. The Fabric client swaps the shape of the extracted state the same way.
	 */
	private static void replaceBlockOutline(ExtractBlockOutlineRenderStateEvent event) {
		for (ClientContentManifest.BlockOutline def : ClientContentManifest.BLOCK_OUTLINES) {
			net.minecraft.world.phys.shapes.VoxelShape shape =
					def.shape(event.getLevel(), event.getBlockPos(), event.getBlockState());
			if (shape != null) {
				event.getLevelRenderState().blockOutlineRenderState =
						new net.minecraft.client.renderer.state.level.BlockOutlineRenderState(event.getBlockPos(),
								event.isInTranslucentPass(), event.isHighContrast(), shape, event.getCustomRenderers());
				event.setCanceled(true);
				return;
			}
		}
	}

	/**
	 * The last slice of {@link #registerClientEvents}: key mappings and HUD layers (shared lists, MOD-706),
	 * the client-tick input steps, the profile button and the world-leave reset.
	 */
	private void registerInputAndHud(IEventBus modBus) {
		// MOD-706: the key mappings and the HUD layers are ClientContentManifest lists, the same ones the Fabric
		// client replays. Only the mappings are registered here, NOT their category: ModKeyMappings builds it
		// with the vanilla KeyMapping.Category.register, which already appends it to the sort order on both
		// loaders; event.registerCategory as well would list it twice on NeoForge.
		modBus.addListener((RegisterKeyMappingsEvent event) -> {
			for (net.minecraft.client.KeyMapping mapping : ClientContentManifest.KEY_MAPPINGS) {
				event.register(mapping);
			}
		});
		// MOD-797: picture-in-picture renderers (the blueprint scene) from the shared list.
		modBus.addListener((net.neoforged.neoforge.client.event.RegisterPictureInPictureRenderersEvent event) -> {
			for (ClientContentManifest.PipRendererDef<?> def : ClientContentManifest.PICTURE_IN_PICTURE_RENDERERS) {
				registerPip(event, def);
			}
		});

		// In list order, which is drawing order: the readouts stay legible over the teleport fade. The
		// drawing is loader-neutral; on 26.4 NeoForge's GuiLayer and Fabric's HudElement take only the
		// GuiGraphicsExtractor, so the frame's DeltaTracker is read from the client.
		modBus.addListener((RegisterGuiLayersEvent event) -> {
			for (ClientContentManifest.HudLayerDef def : ClientContentManifest.HUD_LAYERS) {
				switch (def.placement()) {
					case LAST -> event.registerAboveAll(Industrialization.id(def.id()),
							graphics -> def.renderer().render(graphics, Minecraft.getInstance().getDeltaTracker()));
				}
			}
		});
		NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> ModKeyMappings.handleInput());
		// Jetpack thrust/glide (MOD-148) — counterpart of the Fabric END_CLIENT_TICK registration.
		NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> dev.alaindustrial.client.JetpackFlight.clientTick());
		// MOD-133: add the profile button to the survival inventory screen (creative is a different screen
		// class, excluded by this instanceof). No injected mixin — a NeoForge screen-init event.
		NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ScreenEvent.Init.Post event) -> {
			if (event.getScreen() instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen) {
				event.addListener(dev.alaindustrial.client.dashboard.InventoryProfileButton.install(event.getScreen()));
			}
		});
		// Leaving a world drops the client state that belongs to it (MOD-106 fade, MOD-513 archive record,
		// MOD-665 analyzer trace) — one shared list; the Fabric counterpart hangs off
		// ClientPlayConnectionEvents.DISCONNECT.
		NeoForge.EVENT_BUS.addListener(
				(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) ->
						dev.alaindustrial.client.ClientDisconnectReset.run());
	}

	private static <T extends net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState> void registerPip(
			net.neoforged.neoforge.client.event.RegisterPictureInPictureRenderersEvent event,
			ClientContentManifest.PipRendererDef<T> def) {
		event.register(def.stateClass(), def.factory());
	}

	/**
	 * Binds each machine {@code MenuType} to its {@code Screen} (MOD-190: from the shared manifest).
	 * 26.4: a screen constructor is an entry of the {@code MENU_SCREEN} client registry keyed by the menu type's id
	 * (vanilla {@code MenuScreens.menuTypeKey}); NeoForge removed {@code RegisterMenuScreensEvent}. The constructor
	 * matches {@code MenuScreens.ScreenConstructor<M, U>} — {@code (M menu, Inventory, Component)}, exactly the common
	 * {@code Screen} constructors. The pair stays typed end to end through {@code ScreenRegistrar}, so no cast is
	 * involved (MOD-198). This is the NeoForge counterpart to {@code registerMenuScreens} in
	 * {@code IndustrializationClient}.
	 */
	private void registerMenuScreens(RegisterEvent event) {
		event.register(ClientRegistries.MENU_SCREEN, helper -> {
			dev.alaindustrial.client.screen.MenuScreenManifest.ScreenRegistrar registrar =
					new dev.alaindustrial.client.screen.MenuScreenManifest.ScreenRegistrar() {
						@Override
						public <M extends net.minecraft.world.inventory.AbstractContainerMenu,
								U extends net.minecraft.client.gui.screens.Screen
									& net.minecraft.client.gui.screens.inventory.MenuAccess<M>> void register(
								net.minecraft.world.inventory.MenuType<M> menuType,
								dev.alaindustrial.client.screen.MenuScreenManifest.ScreenFactory<M, U> screen) {
							net.minecraft.client.gui.screens.MenuScreens.ScreenConstructor<M, U> constructor =
									screen::create;
							helper.register(BuiltInRegistries.MENU.getKey(menuType), constructor);
						}
					};
			for (dev.alaindustrial.client.screen.MenuScreenManifest.ScreenDef<?, ?> def
					: dev.alaindustrial.client.screen.MenuScreenManifest.SCREENS) {
				def.bindTo(registrar);
			}
		});
	}

	/**
	 * Binds every block-entity renderer from the shared {@link ClientContentManifest} (MOD-403) — the same
	 * list the Fabric client plays, so a renderer can no longer exist on one loader only. That mattered
	 * most here: NeoForge has no client test lane, and a line missing from this method used to be noticed
	 * first by a player looking at an unrendered block.
	 *
	 * <p>26.4: a renderer is an entry of the {@code BLOCK_ENTITY_RENDERER} / {@code ENTITY_RENDERER} client registry,
	 * keyed by the block-entity or entity type's id (vanilla {@code BlockEntityRenderers.blockEntityKey},
	 * {@code EntityRenderers.register}); NeoForge removed {@code EntityRenderersEvent.RegisterRenderers}. The pair
	 * stays typed end to end through {@code RendererRegistrar}, so no cast is involved.
	 * The entity renderers follow, replayed the same way from {@code MOB_RENDERERS} and {@code ENTITY_RENDERERS}.
	 */
	private void registerRenderers(RegisterEvent event) {
		event.register(ClientRegistries.BLOCK_ENTITY_RENDERER, helper -> {
			ClientContentManifest.RendererRegistrar registrar = new ClientContentManifest.RendererRegistrar() {
				@Override
				public <T extends net.minecraft.world.level.block.entity.BlockEntity,
						S extends net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState>
						void register(net.minecraft.world.level.block.entity.BlockEntityType<T> type,
								net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider<T, S> provider) {
					helper.register(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(type), provider);
				}
			};
			for (ClientContentManifest.BlockEntityRendererDef<?, ?> def
					: ClientContentManifest.BLOCK_ENTITY_RENDERERS) {
				def.bindTo(registrar);
			}
		});
		// The mobs (MOD-767) and the other entities (MOD-959), replayed from the shared ClientContentManifest.
		event.register(ClientRegistries.ENTITY_RENDERER, helper -> {
			ClientContentManifest.EntityRendererRegistrar entities = new ClientContentManifest.EntityRendererRegistrar() {
				@Override
				public <T extends net.minecraft.world.entity.Entity> void register(
						net.minecraft.world.entity.EntityType<? extends T> type,
						net.minecraft.client.renderer.entity.EntityRendererProvider<T> provider) {
					helper.register(BuiltInRegistries.ENTITY_TYPE.getKey(type), provider);
				}
			};
			for (ClientContentManifest.MobRendererDef<?> def : ClientContentManifest.MOB_RENDERERS) {
				def.bindTo(entities);
			}
			for (ClientContentManifest.EntityRendererDef<?> def : ClientContentManifest.ENTITY_RENDERERS) {
				def.bindTo(entities);
			}
		});
	}

	/**
	 * The mod's item model and item tint source types ({@link dev.alaindustrial.client.ClientCodecTypes}), written
	 * on the RegisterEvent of the two client registries — before the first resource reload parses the item models.
	 * The Fabric client writes the same lists during its client init.
	 */
	private static void registerItemModelCodecs(RegisterEvent event) {
		event.register(ClientRegistries.ITEM_MODEL_TYPE, helper -> {
			for (dev.alaindustrial.client.ClientCodecTypes.CodecDef<net.minecraft.client.renderer.item.ItemModel.Unbaked> def
					: dev.alaindustrial.client.ClientCodecTypes.ITEM_MODEL_TYPES) {
				helper.register(def.id(), def.codec());
			}
		});
		event.register(ClientRegistries.ITEM_TINT_SOURCE_TYPE, helper -> {
			for (dev.alaindustrial.client.ClientCodecTypes.CodecDef<net.minecraft.client.color.item.ItemTintSource> def
					: dev.alaindustrial.client.ClientCodecTypes.ITEM_TINT_SOURCE_TYPES) {
				helper.register(def.id(), def.codec());
			}
		});
	}

	/**
	 * Bakes every model layer from the shared {@link ClientContentManifest} (MOD-403) so the renderers can
	 * resolve their {@code ModelPart}s via {@code EntityModelSet#bakeLayer}. NeoForge counterpart to the
	 * Fabric {@code ModelLayerRegistry.registerModelLayer} loop; both take the same
	 * {@code (ModelLayerLocation, () -> LayerDefinition)} pair, which is why the manifest needs no
	 * registrar interface for this one.
	 */
	private void registerLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
		for (ClientContentManifest.ModelLayerDef def : ClientContentManifest.MODEL_LAYERS) {
			event.registerLayerDefinition(def.location(), def.definition());
		}
	}

	/** Binds one attachment's client cache; the client reads its synced copy with {@code getData}, as before. */
	private static <T> void bindClientCache(ModPlayerAttachments.PlayerAttachmentDef<T> def) {
		var type = ModAttachmentsNeoForge.holder(def);
		def.bindClientCache().accept(() -> {
			net.minecraft.client.player.LocalPlayer p = net.minecraft.client.Minecraft.getInstance().player;
			return p == null ? def.empty() : p.getData(type);
		});
	}
}
