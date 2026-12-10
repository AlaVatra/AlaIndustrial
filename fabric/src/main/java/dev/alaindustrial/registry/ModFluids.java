package dev.alaindustrial.registry;

import dev.alaindustrial.Industrialization;
import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributeHandler;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;

/**
 * Fabric fluid registration: a replay of the shared {@link ModFluidsManifest#FLUIDS} list (MOD-708).
 * Eager {@code Registry.register} like the vanilla {@code Fluids} class; NeoForge queues the same entries
 * through {@code ModFluidsNeoForge}, with its extended fluid properties.
 *
 * <p><b>Order is load-bearing:</b> the fluids must be registered and bound before {@code ModBlocks}
 * builds the liquid blocks — each liquid block's factory reads its fluid from the {@link ModContent} handle
 * bound here, and the {@code LiquidBlock} constructor builds its fluid-state cache from that fluid.
 */
public final class ModFluids {
	private ModFluids() {
	}

	/**
	 * Every fluid, registered and bound into {@link ModContent} the moment this class loads — not only in
	 * {@link #init()}. "ModFluids.init() runs before ModBlocks.init()" is not enough: the Fabric gametest
	 * entrypoint locator ({@code FabricGameTestModInitializer}, a 'main' entrypoint of fabric-gametest-api-v1)
	 * class-loads the {@code @GameTest} suites — and through them {@code ModBlocks} — BEFORE this mod's
	 * {@code onInitialize} ever runs, and the {@code OilLiquidBlock} constructor immediately reads
	 * {@code ModContent.OIL} while building its fluid-state cache. {@code ModBlocks} calls {@link #init()}
	 * before its first block factory, so this class's initialisation has completed by then (JLS class-init
	 * happens-before the call returns).
	 */
	private static final Map<String, Fluid> REGISTERED = registerAll();

	private static Map<String, Fluid> registerAll() {
		Map<String, Fluid> registered = new LinkedHashMap<>();
		for (ModFluidsManifest.FluidDef<?> def : ModFluidsManifest.FLUIDS) {
			register(def, registered);
		}
		return Map.copyOf(registered);
	}

	/**
	 * One entry: its fluid, bound into its slot as a constant supplier — and, for a world fluid, into the slot
	 * its 26.3 flowing form had, which is the same fluid since Minecraft 26.4.
	 */
	private static <T extends Fluid> void register(ModFluidsManifest.FluidDef<T> def, Map<String, Fluid> registered) {
		T fluid = Registry.register(BuiltInRegistries.FLUID, key(def.id()), def.create());
		def.bindSource().accept(() -> fluid);
		if (def.bindFlowing() != null) {
			def.bindFlowing().accept(() -> fluid);
		}
		put(registered, def.id(), fluid);
	}

	private static void put(Map<String, Fluid> registered, String id, Fluid fluid) {
		if (registered.put(id, fluid) != null) {
			throw new IllegalStateException("ModFluidsManifest.FLUIDS declares fluid id '" + id + "' twice");
		}
	}

	private static ResourceKey<Fluid> key(String path) {
		return ResourceKey.create(Registries.FLUID, Industrialization.id(path));
	}

	/**
	 * Class-load trigger: registration and binding happen in the static initializer above, so this only has
	 * to touch the class. Idempotent; {@code ModBlocks} calls it before its first block factory.
	 */
	public static void init() {
		if (REGISTERED.isEmpty()) {
			throw new IllegalStateException("ModFluids registered no fluid");
		}
	}

	/**
	 * Registers one Transfer API attribute handler per entry (MOD-728). Every number and the name come from the
	 * entry's {@link ModFluidsManifest.FluidPhysics} and description key — the key NeoForge names the fluid by
	 * too. Light emission, sounds and colour keep the Transfer API defaults.
	 */
	public static void registerTransferAttributes() {
		for (ModFluidsManifest.FluidDef<?> def : ModFluidsManifest.FLUIDS) {
			ModFluidsManifest.FluidPhysics physics = def.physics();
			String descriptionId = def.descriptionId();
			FluidVariantAttributeHandler handler = new FluidVariantAttributeHandler() {
				@Override
				public Component getName(FluidVariant variant) {
					return Component.translatable(descriptionId);
				}

				@Override
				public int getTemperature(FluidVariant variant) {
					return physics.temperature();
				}

				@Override
				public int getViscosity(FluidVariant variant, Level level) {
					return physics.viscosity();
				}

				@Override
				public boolean isLighterThanAir(FluidVariant variant) {
					return physics.lighterThanAir();
				}
			};
			FluidVariantAttributes.register(REGISTERED.get(def.id()), handler);
		}
	}
}
