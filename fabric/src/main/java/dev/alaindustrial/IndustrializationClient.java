package dev.alaindustrial;

import dev.alaindustrial.client.AlaClientConfig;
import dev.alaindustrial.client.ClientContentManifest;
import dev.alaindustrial.client.ClientPayloadManifest;
import dev.alaindustrial.client.ClientSetup;
import dev.alaindustrial.client.tooltip.MachineTooltips;
import dev.alaindustrial.client.ModKeyMappings;
import dev.alaindustrial.registry.ModAttachments;
import dev.alaindustrial.registry.ModPlayerAttachments;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client entrypoint for Industrialization. Binds machine menus to their screens and registers the
 * hover-tooltip provider. The tooltip content itself is loader-neutral in
 * {@link MachineTooltips} (common); this only hooks it onto Fabric's {@code ItemTooltipCallback}.
 *
 * <p>MOD-137: {@code onInitializeClient()} is a table of contents — each step is a named private
 * method, called in the same order the statements ran before.
 */
public class IndustrializationClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		dev.alaindustrial.client.RootSoilModels.init();
		dev.alaindustrial.client.PiezoPlateModels.init();
		initClientConfig();
		registerFluidRendering();
		registerItemModelCodecs();
		// MOD-962: the one-off client setup calls (item tints, oil fog, machine hum, ...), the list NeoForge
		// replays in its client setup. Still inside client init, so before the first resource reload.
		for (ClientSetup.Step step : ClientSetup.STEPS) {
			step.run().run();
		}
		registerMenuScreens();
		registerTooltips();
		registerHudAndKeys();
		registerPayloadReceivers();
		registerParticleProviders();
		registerBlockColors();
		registerClientHooks();
		registerBlockOutlines();
		registerBlockEntityRenderers();
		registerDevWindowTitle();
		// MOD-133/MOD-483: the dashboard and the skill screen read the local player's synced attachments
		// through their client caches — one loop over the shared list (MOD-708).
		for (ModPlayerAttachments.PlayerAttachmentDef<?> def
				: ModPlayerAttachments.PLAYER_ATTACHMENTS) {
			bindClientCache(def);
		}

		Industrialization.LOGGER.info("Industrialization client initialized.");
	}

	/**
	 * Dev-only tester hint: when {@code -Dalaindustrial.devtitle=...} is set (wired from the
	 * {@code -Pdevtitle} Gradle hook in {@code fabric/build.gradle}), stamp the tested task onto the
	 * game window title — so the tester can tell at a glance which task this client is for.
	 *
	 * <p>No-op in production: the property is never set for the shipped jar, so the release client
	 * keeps the vanilla title. Mirrors the {@code alaindustrial.guionly} dev gate.
	 */
	private void registerDevWindowTitle() {
		String tag = System.getProperty("alaindustrial.devtitle");
		if (tag == null || tag.isBlank()) {
			return;
		}
		final String title = "AlaIndustrial DEV — " + tag.trim();
		// Re-apply each client tick: vanilla rewrites the window title on world load / screen change,
		// so a one-shot set would not survive. setTitle is a cheap GLFW call and the gate above keeps
		// this off entirely in production.
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (client.getWindow() != null) {
				client.getWindow().setTitle(title);
			}
		});
		Industrialization.LOGGER.info("Dev window title set: {}", title);
	}

	/** Binds one attachment's client cache: a read that never installs the default (getAttachedOrElse). */
	private static <T> void bindClientCache(ModPlayerAttachments.PlayerAttachmentDef<T> def) {
		AttachmentType<T> type = ModAttachments.type(def);
		def.bindClientCache().accept(() -> {
			net.minecraft.client.player.LocalPlayer p = net.minecraft.client.Minecraft.getInstance().player;
			return p == null ? def.empty() : p.getAttachedOrElse(type, def.empty());
		});
	}

	/**
	 * Registers every fluid model of the shared {@link ClientContentManifest#FLUID_MODELS} (MOD-238,
	 * MOD-706) through Fabric's {@code FluidRenderingRegistry}; NeoForge replays the same list on its
	 * {@code RegisterFluidModelsEvent}. On 26.4 a liquid is one fluid, so each model is bound to that one.
	 */
	private void registerFluidRendering() {
		for (ClientContentManifest.FluidModelDef def : ClientContentManifest.FLUID_MODELS) {
			net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderingRegistry.register(
					def.stillFluid(), def.model());
		}
	}

	/**
	 * Writes the mod's item model and item tint source types ({@link dev.alaindustrial.client.ClientCodecTypes})
	 * into the client registries. fabric-registry-sync keeps those registries open through client init and
	 * freezes them right after it, before the first resource reload reads the item models; NeoForge writes the
	 * same lists on the registries' {@code RegisterEvent}.
	 */
	private void registerItemModelCodecs() {
		for (dev.alaindustrial.client.ClientCodecTypes.CodecDef<net.minecraft.client.renderer.item.ItemModel.Unbaked> def
				: dev.alaindustrial.client.ClientCodecTypes.ITEM_MODEL_TYPES) {
			Registry.register(BuiltInClientRegistries.ITEM_MODEL_TYPE, def.id(), def.codec());
		}
		for (dev.alaindustrial.client.ClientCodecTypes.CodecDef<net.minecraft.client.color.item.ItemTintSource> def
				: dev.alaindustrial.client.ClientCodecTypes.ITEM_TINT_SOURCE_TYPES) {
			Registry.register(BuiltInClientRegistries.ITEM_TINT_SOURCE_TYPE, def.id(), def.codec());
		}
	}

	/** Initialises the client config screen state. */
	private void initClientConfig() {
		AlaClientConfig.init(FabricLoader.getInstance().getConfigDir());
	}

	/**
	 * Binds each machine {@code MenuType} to its {@code Screen} (MOD-190: from the shared manifest).
	 * The pair stays typed end to end through {@code ScreenRegistrar}, so no cast is involved (MOD-198).
	 */
	private void registerMenuScreens() {
		dev.alaindustrial.client.screen.MenuScreenManifest.ScreenRegistrar registrar =
				new dev.alaindustrial.client.screen.MenuScreenManifest.ScreenRegistrar() {
					@Override
					public <M extends net.minecraft.world.inventory.AbstractContainerMenu,
							U extends net.minecraft.client.gui.screens.Screen
								& net.minecraft.client.gui.screens.inventory.MenuAccess<M>> void register(
							net.minecraft.world.inventory.MenuType<M> menuType,
							dev.alaindustrial.client.screen.MenuScreenManifest.ScreenFactory<M, U> screen) {
						// 26.4: screen constructors are entries of the MENU_SCREEN client registry, keyed by the
						// menu type's id (vanilla MenuScreens.menuTypeKey); the registry is open during client init.
						MenuScreens.ScreenConstructor<M, U> constructor = screen::create;
						Registry.register(BuiltInClientRegistries.MENU_SCREEN,
								BuiltInRegistries.MENU.getKey(menuType), constructor);
					}
				};
		for (dev.alaindustrial.client.screen.MenuScreenManifest.ScreenDef<?, ?> def
				: dev.alaindustrial.client.screen.MenuScreenManifest.SCREENS) {
			def.bindTo(registrar);
		}
	}

	/** Registers the machine hover-tooltip provider and the Battery Pouch bundle-style tooltip renderer. */
	private void registerTooltips() {
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) ->
				MachineTooltips.append(stack, lines, Minecraft.getInstance().hasShiftDown()));
		// Battery Pouch bundle-style tooltip (MOD-052): map the neutral TooltipComponent to its renderer.
		net.fabricmc.fabric.api.client.rendering.v1.ClientTooltipComponentCallback.EVENT.register(component ->
				component instanceof dev.alaindustrial.item.energy.PouchTooltip pouch
						? new dev.alaindustrial.client.tooltip.PouchClientTooltip(pouch)
						: null);
	}

	/**
	 * Registers the key mappings and the HUD layers from the shared {@link ClientContentManifest}
	 * (MOD-706), plus the client-tick input steps and the world-leave reset. The payloads that feed the
	 * HUD arrive through {@link #registerPayloadReceivers}.
	 */
	private void registerHudAndKeys() {
		// MOD-706: the key mappings and the HUD layers are ClientContentManifest lists, the same ones the
		// NeoForge client replays. The drawing is loader-neutral; on 26.4 Fabric's HudElement and NeoForge's
		// GuiLayer take only the GuiGraphicsExtractor, so the frame's DeltaTracker is read from the client.
		for (net.minecraft.client.KeyMapping mapping : ClientContentManifest.KEY_MAPPINGS) {
			KeyMappingHelper.registerKeyMapping(mapping);
		}
		// MOD-797: picture-in-picture renderers (the blueprint scene) from the shared list.
		for (ClientContentManifest.PipRendererDef<?> def : ClientContentManifest.PICTURE_IN_PICTURE_RENDERERS) {
			net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry.register(
					context -> def.factory().get());
		}
		ClientTickEvents.END_CLIENT_TICK.register(client -> ModKeyMappings.handleInput());
		// Jetpack thrust/glide (MOD-148) — player motion is client-authoritative, so the velocity
		// change lives in this end-of-tick step; the server burns the EU on its own input view.
		ClientTickEvents.END_CLIENT_TICK.register(client -> dev.alaindustrial.client.JetpackFlight.clientTick());
		// Leaving a world drops the client state that belongs to it (MOD-106 fade, MOD-513 archive record,
		// MOD-665 analyzer trace) — one shared list, the NeoForge counterpart hangs off LoggingOut.
		net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register(
				(handler, client) -> dev.alaindustrial.client.ClientDisconnectReset.run());
		// In list order, which is drawing order: the readouts stay legible over the teleport fade.
		for (ClientContentManifest.HudLayerDef def : ClientContentManifest.HUD_LAYERS) {
			switch (def.placement()) {
				case LAST -> HudElementRegistry.addLast(Industrialization.id(def.id()),
						graphics -> def.renderer().render(graphics, Minecraft.getInstance().getDeltaTracker()));
			}
		}
	}

	/**
	 * Registers one {@code ClientPlayNetworking} receiver per entry of the shared
	 * {@link ClientPayloadManifest#HANDLERS} (MOD-706) — the client half of every clientbound payload;
	 * NeoForge reaches the same list from its payload handler. Each entry keeps the hand-off its
	 * hand-written receiver had: {@code QUEUED} through {@code client().execute}, {@code INLINE} straight
	 * from the receiver (Fabric already calls it on the client thread; see the manifest's class doc).
	 */
	private void registerPayloadReceivers() {
		ClientPayloadManifest.Registrar registrar = new ClientPayloadManifest.Registrar() {
			@Override
			public <T extends CustomPacketPayload> void receiver(ClientPayloadManifest.ClientHandlerDef<T> def) {
				ClientPlayNetworking.registerGlobalReceiver(def.type(), (payload, context) -> {
					if (def.dispatch() == ClientPayloadManifest.Dispatch.QUEUED) {
						context.client().execute(() -> def.receive(payload));
					} else {
						def.receive(payload);
					}
				});
			}
		};
		for (ClientPayloadManifest.ClientHandlerDef<?> def : ClientPayloadManifest.HANDLERS) {
			def.bindTo(registrar);
		}
	}

	/**
	 * Registers every particle provider of the shared {@link ClientContentManifest#PARTICLE_PROVIDERS}
	 * (MOD-085, MOD-706); NeoForge replays the same list on its {@code RegisterParticleProvidersEvent}.
	 */
	private void registerParticleProviders() {
		ClientContentManifest.ParticleRegistrar registrar = new ClientContentManifest.ParticleRegistrar() {
			@Override
			public <T extends net.minecraft.core.particles.ParticleOptions> void register(
					net.minecraft.core.particles.ParticleType<T> type,
					java.util.function.Function<net.minecraft.client.particle.SpriteSet,
							net.minecraft.client.particle.ParticleProvider<T>> factory) {
				net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry.getInstance().register(
						type, factory::apply);
			}
		};
		for (ClientContentManifest.ParticleProviderDef<?> def : ClientContentManifest.PARTICLE_PROVIDERS) {
			def.bindTo(registrar);
		}
	}

	/**
	 * Registers the mod's block tint sources from the shared {@link ClientContentManifest} (MOD-403) —
	 * the incubator dome takes the colour of the glass it was built from (MOD-118), the fluid pipe the
	 * colour of what flows through it.
	 *
	 * <p>Verified against fabric-rendering-v1 25.2.0+2b0d8a229e (the module bundled in fabric-api
	 * {@code 0.153.0+26.2}): {@code BlockColorRegistry.register(List<BlockTintSource>, Block...)},
	 * where the list index is the model's {@code tintindex}. Note that 26.2 has no {@code BlockColor}
	 * / {@code ColorProviderRegistry} any more — a tint layer is a {@code BlockTintSource} and the
	 * in-world hook is {@code colorInWorld(state, level, pos)}, with no tint-index argument.
	 */
	private void registerBlockColors() {
		for (ClientContentManifest.BlockTintDef def : ClientContentManifest.BLOCK_TINTS) {
			net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry.register(
					def.sources(), def.block().get());
		}
	}

	/** Installs the world-overlay singletons (network viz, cable preview) and the profile button. */
	private void registerClientHooks() {
		dev.alaindustrial.client.NetworkVisualizationClient.init();
		dev.alaindustrial.client.CablePlacementPreview.init();
		// MOD-133: add the profile button to the survival inventory screen (creative uses a different
		// screen class, so this instanceof already excludes it). No injected mixin — a Fabric screen event.
		net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen) {
				net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(screen)
						.add(dev.alaindustrial.client.dashboard.InventoryProfileButton.install(screen));
			}
		});
	}

	/**
	 * Replays the shared {@link ClientContentManifest#BLOCK_OUTLINES} (MOD-778): once vanilla has extracted
	 * the hovered block's outline, the first entry that answers swaps the drawn shape and keeps the rest of
	 * the extracted state — position, translucency, contrast — so the outline is styled exactly as vanilla
	 * draws it. NeoForge does the same on its {@code ExtractBlockOutlineRenderStateEvent}.
	 */
	private void registerBlockOutlines() {
		net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents.AFTER_BLOCK_OUTLINE_EXTRACTION
				.register((context, hit) -> {
					net.minecraft.client.renderer.state.level.LevelRenderState levelState = context.levelState();
					// MOD-1017: a mod that renders a second world through LevelExtractor.extract (a portal mod)
					// can hand over no level state; there is no outline to restyle then.
					if (levelState == null || context.level() == null) {
						return;
					}
					net.minecraft.client.renderer.state.level.BlockOutlineRenderState outline =
							levelState.blockOutlineRenderState;
					if (outline == null) {
						return;
					}
					net.minecraft.world.level.block.state.BlockState state =
							context.level().getBlockState(outline.pos());
					for (ClientContentManifest.BlockOutline def : ClientContentManifest.BLOCK_OUTLINES) {
						net.minecraft.world.phys.shapes.VoxelShape shape =
								def.shape(context.level(), outline.pos(), state);
						if (shape != null) {
							levelState.blockOutlineRenderState =
									new net.minecraft.client.renderer.state.level.BlockOutlineRenderState(
											outline.pos(), outline.isTranslucent(), outline.highContrast(), shape,
											outline.collisionShape(), outline.occlusionShape(),
											outline.interactionShape());
							return;
						}
					}
				});
	}

	/**
	 * Registers the block-entity renderers and bakes their model layers, both replayed from the shared
	 * {@link ClientContentManifest} (MOD-403) — the same set the NeoForge client plays, so a renderer can
	 * no longer exist on one loader only. The pair stays typed end to end through {@code RendererRegistrar},
	 * so no cast is involved.
	 * The entity renderers follow, replayed the same way from {@code MOB_RENDERERS} and {@code ENTITY_RENDERERS}.
	 */
	private void registerBlockEntityRenderers() {
		ClientContentManifest.RendererRegistrar registrar = new ClientContentManifest.RendererRegistrar() {
			@Override
			public <T extends net.minecraft.world.level.block.entity.BlockEntity,
					S extends net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState>
					void register(net.minecraft.world.level.block.entity.BlockEntityType<T> type,
							net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider<T, S> provider) {
				// 26.4: block-entity renderers are entries of the BLOCK_ENTITY_RENDERER client registry, keyed by
				// the block-entity type's id (vanilla BlockEntityRenderers.blockEntityKey). Fabric removed its
				// BlockEntityRendererRegistry wrapper; the registry is open during client init.
				Registry.register(BuiltInClientRegistries.BLOCK_ENTITY_RENDERER,
						BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(type), provider);
			}
		};
		for (ClientContentManifest.BlockEntityRendererDef<?, ?> def
				: ClientContentManifest.BLOCK_ENTITY_RENDERERS) {
			def.bindTo(registrar);
		}
		for (ClientContentManifest.ModelLayerDef def : ClientContentManifest.MODEL_LAYERS) {
			ModelLayerRegistry.registerModelLayer(def.location(), def.definition()::get);
		}

		// The mobs (MOD-767) and the other entities (MOD-959), replayed from the shared ClientContentManifest. 26.4: an
		// entity renderer is an entry of the ENTITY_RENDERER client registry keyed by the entity type's id, exactly
		// what vanilla EntityRenderers.register writes; Fabric removed its EntityRendererRegistry wrapper.
		ClientContentManifest.EntityRendererRegistrar entities = new ClientContentManifest.EntityRendererRegistrar() {
			@Override
			public <T extends net.minecraft.world.entity.Entity> void register(
					net.minecraft.world.entity.EntityType<? extends T> type,
					net.minecraft.client.renderer.entity.EntityRendererProvider<T> provider) {
				Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, BuiltInRegistries.ENTITY_TYPE.getKey(type),
						provider);
			}
		};
		for (ClientContentManifest.MobRendererDef<?> def : ClientContentManifest.MOB_RENDERERS) {
			def.bindTo(entities);
		}
		for (ClientContentManifest.EntityRendererDef<?> def : ClientContentManifest.ENTITY_RENDERERS) {
			def.bindTo(entities);
		}
	}
}
