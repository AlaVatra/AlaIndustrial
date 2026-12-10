package dev.alaindustrial.registry.neoforge;

import dev.alaindustrial.Industrialization;
import dev.alaindustrial.fluid.FluidImmersion;
import dev.alaindustrial.registry.ModContent;
import dev.alaindustrial.registry.ModFluidsManifest;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * NeoForge fluid registration: a replay of the shared {@link ModFluidsManifest#FLUIDS} list (MOD-708)
 * through a {@link DeferredRegister} of the vanilla FLUID registry, one fluid per entry under the entry's id.
 *
 * <p><b>No fluid type any more.</b> NeoForge for Minecraft 26.4 removed {@code FluidType}: what a type used to
 * say is now part of the fluid's own {@link Fluid.Properties}, through NeoForge's extension of that class
 * ({@code FluidPropertiesExtension}). So the common properties of an entry get NeoForge's settings added here,
 * {@link #extendedProperties}, and the common fluid class is built from them — no subclass, no lookup table,
 * no mixin (MOD-1059). Density, viscosity and temperature have no NeoForge counterpart on 26.4; only the Fabric
 * Transfer API still reports them.
 *
 * <p><b>Event order:</b> the FLUID RegisterEvent fires before BLOCK (vanilla registration order in
 * {@code BuiltInRegistries}), so the liquid block factories may resolve their fluids while they build the
 * {@code LiquidBlock} fluid-state cache.
 */
public final class ModFluidsNeoForge {
	public static final DeferredRegister<Fluid> FLUIDS =
			DeferredRegister.create(Registries.FLUID, Industrialization.MOD_ID);

	/** The {@link ModContent} bindings, run by {@link #init()}. */
	private static final List<Runnable> BINDERS = new ArrayList<>();

	static {
		for (ModFluidsManifest.FluidDef<?> def : ModFluidsManifest.FLUIDS) {
			register(def);
		}
	}

	private ModFluidsNeoForge() {
	}

	/**
	 * One entry: its fluid, bound into its slot — and, for a world fluid, into the slot its 26.3 flowing form
	 * had, which is the same fluid since 26.4.
	 */
	private static <T extends Fluid> void register(ModFluidsManifest.FluidDef<T> def) {
		DeferredHolder<Fluid, T> fluid =
				FLUIDS.register(def.id(), () -> def.factory().apply(extendedProperties(def.properties().get(), def)));
		BINDERS.add(() -> def.bindSource().accept(fluid::get));
		if (def.bindFlowing() != null) {
			BINDERS.add(() -> def.bindFlowing().accept(fluid::get));
		}
	}

	/**
	 * NeoForge's settings for an entry, added to its common {@link Fluid.Properties}.
	 *
	 * <p><b>Every entity-physics setting is explicit, and that is the point (MOD-238 audit, MOD-495).</b> The
	 * defaults are {@code canPushEntity=true}, {@code canDrown=true}, path type {@code WATER} — "behaves like
	 * water" — and NeoForge acts on them (its breathing hook drowns in any fluid whose {@code canDrownIn} is
	 * true, a pushing fluid shoves). The common fluid classes carry the shared immersion physics
	 * ({@code FluidImmersion}) instead, on both loaders, so here:
	 * <ul>
	 *   <li>no fluid pushes an entity (the flow scale of the vanilla properties is 0 as well);</li>
	 *   <li>a fluid drowns exactly when its immersion profile does — crude oil. On Fabric the same answer comes
	 *       from {@code LivingEntityOilDrowningMixin}; on NeoForge that redirect has no target, because
	 *       NeoForge moved vanilla's breathing into its own hook, which reads this flag;</li>
	 *   <li>no boat floats on it and it puts no fire out.</li>
	 * </ul>
	 *
	 * <p>{@code descriptionId} comes from the entry: the block's existing key for a world fluid, rather than
	 * the derived {@code fluid.alaindustrial.<id>} that has no translation for a world fluid — any foreign GUI
	 * naming the fluid would print the raw key.
	 */
	public static Fluid.Properties extendedProperties(Fluid.Properties properties, ModFluidsManifest.FluidDef<?> def) {
		return properties
				.descriptionId(def.descriptionId())
				.canPushEntity(false)
				.canDrown(FluidImmersion.drowns(def.id()))
				.canExtinguish(false)
				.supportsBoating(false);
	}

	/**
	 * Binds the fluid {@code DeferredHolder}s into the loader-neutral {@link ModContent} facade, mirroring the
	 * Fabric {@code ModFluids}. Called from the {@code @Mod} constructor after {@code FLUIDS.register(modBus)};
	 * the holders resolve lazily after the FLUID RegisterEvent.
	 */
	public static void init() {
		for (Runnable binder : BINDERS) {
			binder.run();
		}
	}
}
