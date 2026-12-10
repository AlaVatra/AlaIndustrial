package dev.alaindustrial.registry;

import dev.alaindustrial.Industrialization;
import dev.alaindustrial.fluid.BiofuelFluid;
import dev.alaindustrial.fluid.DieselFluid;
import dev.alaindustrial.fluid.ExperienceFluid;
import dev.alaindustrial.fluid.FuelOilFluid;
import dev.alaindustrial.fluid.HoneyFluid;
import dev.alaindustrial.fluid.NutrientSolutionFluid;
import dev.alaindustrial.fluid.OilFluid;
import dev.alaindustrial.fluid.SteamFluid;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import org.jspecify.annotations.Nullable;

/**
 * Every fluid the mod registers, declared once (MOD-708) and replayed by both loaders: Fabric registers
 * the entries eagerly in {@code ModFluids}, NeoForge queues them, with its extended fluid properties, in
 * {@code ModFluidsNeoForge}; both clients derive their fluid models from this list
 * ({@code ClientContentManifest.FLUID_MODELS}).
 *
 * <p>A new fluid is one {@link #pair} or {@link #single} entry here plus its {@code Fluid} class and its
 * assets; neither loader's source changes. The entry carries the ids, the factories, the
 * {@link FluidPhysics} and description key both loaders report to other mods, and the
 * {@link ModContent} slots each loader binds.
 *
 * <p><b>Order is registration order</b> on both loaders. The factories construct the common fluid classes
 * only when a loader registers them, never during this class's initialisation.
 */
public final class ModFluidsManifest {
	private ModFluidsManifest() {
	}

	/**
	 * The numbers a loader may state about a fluid: density, viscosity and temperature (kelvin) — what the
	 * Fabric Transfer API attribute handler reports to other mods (Fabric has no density attribute; it states
	 * only its sign, as {@code isLighterThanAir}). NeoForge for Minecraft 26.4 has no such attributes any more
	 * (its {@code FluidType} is gone). Physics the player meets (damping, spread) lives in the fluid classes.
	 */
	public record FluidPhysics(int density, int viscosity, int temperature) {
		/**
		 * Whether the fluid rises rather than sinks — the rule NeoForge's {@code FluidType.isLighterThanAir()}
		 * used up to 26.3 ({@code getDensity() <= 0}), kept so the Fabric attribute handler answers as before.
		 */
		public boolean lighterThanAir() {
			return density <= 0;
		}
	}

	/**
	 * One fluid. Since Minecraft 26.4 a liquid is ONE fluid whose states carry {@code source} and {@code level},
	 * exactly like vanilla water and lava; the separate flowing fluid of 26.3 is gone (MOD-1059).
	 *
	 * @param id            the fluid's registry path, also its model texture's
	 * @param factory       builds the fluid from its properties; a loader may add its own properties first
	 *                      (NeoForge's extended fluid properties)
	 * @param properties    the vanilla {@link Fluid.Properties} of the fluid, built fresh on each call
	 * @param flowingId     for a world fluid, the id its flowing form had up to 26.3 ({@code flowing_<id>}): no
	 *                      longer registered, it is read back as this fluid in an old world
	 *                      ({@code LegacyFluidIds}) and still names the flowing texture; {@code null} for a
	 *                      fluid without a world form
	 * @param physics       what the loaders report to other mods (MOD-728)
	 * @param descriptionId the translation key both loaders name the fluid by
	 * @param bindSource    publishes the registered fluid into its {@link ModContent} slot
	 * @param bindFlowing   publishes the same fluid into the slot that held the 26.3 flowing form, or
	 *                      {@code null} with {@code flowingId}
	 * @param <T>           the handle type of the {@link ModContent} slots
	 */
	public record FluidDef<T extends Fluid>(String id, Function<Fluid.Properties, ? extends T> factory,
			Supplier<Fluid.Properties> properties, @Nullable String flowingId, FluidPhysics physics,
			String descriptionId, Consumer<Supplier<T>> bindSource, @Nullable Consumer<Supplier<T>> bindFlowing) {
		public FluidDef {
			Objects.requireNonNull(id, "id");
			Objects.requireNonNull(factory, "factory");
			Objects.requireNonNull(properties, "properties");
			Objects.requireNonNull(physics, "physics");
			Objects.requireNonNull(descriptionId, "descriptionId");
			Objects.requireNonNull(bindSource, "bindSource");
			if ((flowingId == null) != (bindFlowing == null)) {
				throw new IllegalArgumentException("fluid " + id + ": the legacy flowing id and its slot go together");
			}
		}

		/** Whether the fluid exists in the world (and so has a liquid block, a bucket and a 26.3 flowing id). */
		public boolean hasFlowing() {
			return flowingId != null;
		}

		/** A new instance of the fluid with its vanilla properties, as Fabric registers it. */
		public T create() {
			return factory.apply(properties.get());
		}
	}

	/**
	 * Drag an entity's flight keeps inside a world fluid. Since 26.4 vanilla applies a fluid's drag to every
	 * flying mob in it ({@code LivingEntity#travelFlying}); up to 26.3 a flying mob in a modded fluid kept
	 * air physics, whose drag this is. The default of 1.0 would remove all friction inside the fluid.
	 */
	private static final float AIR_DRAG = 0.91F;

	/**
	 * The vanilla properties of a world fluid, the 26.3 behaviour stated as data: its bucket, the bucket-fill
	 * pickup sound, explosion resistance 100 (water's), no fall damage once inside (the mod's immersion
	 * physics reset it too), air drag, and mobs may path through it (26.3's {@code LiquidBlock} let them
	 * through every liquid but lava).
	 */
	private static Fluid.Properties worldFluid(String bucketId) {
		return Fluid.Properties.of()
				.bucketItem(ResourceKey.create(Registries.ITEM, Industrialization.id(bucketId)))
				.soundEvent(SoundEvents.BUCKET_FILL)
				.explosionResistance(100.0F)
				.drag(AIR_DRAG)
				.fallDistanceMultiplier(0.0F)
				.pathfindable();
	}

	/** A world fluid: one fluid, its bucket {@code <id>_bucket}, its 26.3 flowing id {@code flowing_<id>}. */
	private static FluidDef<FlowingFluid> pair(String id, Function<Fluid.Properties, ? extends FlowingFluid> factory,
			FluidPhysics physics, Consumer<Supplier<FlowingFluid>> bindSource,
			Consumer<Supplier<FlowingFluid>> bindFlowing) {
		return new FluidDef<>(id, factory, () -> worldFluid(id + "_bucket"), "flowing_" + id, physics,
				"block.alaindustrial." + id, bindSource, bindFlowing);
	}

	/** A fluid without a world form: no block, no bucket, vanilla's default properties. */
	private static FluidDef<Fluid> single(String id, Function<Fluid.Properties, ? extends Fluid> factory,
			FluidPhysics physics, String descriptionId, Consumer<Supplier<Fluid>> bind) {
		return new FluidDef<>(id, factory, Fluid.Properties::of, null, physics, descriptionId, bind, null);
	}

	/** Every fluid, in registration order. */
	public static final List<FluidDef<?>> FLUIDS = List.of(
			// MOD-238: crude oil — heavy-ish and thick.
			pair("oil", OilFluid::new, new FluidPhysics(900, 3000, 300),
					s -> ModContent.OIL = s, s -> ModContent.FLOWING_OIL = s),
			// MOD-251: the distillation fractions — diesel light and thin, fuel oil the heavy residue.
			pair("diesel", DieselFluid::new, new FluidPhysics(850, 1200, 300),
					s -> ModContent.DIESEL = s, s -> ModContent.FLOWING_DIESEL = s),
			pair("fuel_oil", FuelOilFluid::new, new FluidPhysics(950, 2400, 300),
					s -> ModContent.FUEL_OIL = s, s -> ModContent.FLOWING_FUEL_OIL = s),
			// MOD-146/MOD-525: the organic chain — brewed biofuel, and the thinnest thing the mod makes.
			pair("biofuel", BiofuelFluid::new, new FluidPhysics(900, 1000, 300),
					s -> ModContent.BIOFUEL = s, s -> ModContent.FLOWING_BIOFUEL = s),
			pair("nutrient_solution", NutrientSolutionFluid::new, new FluidPhysics(1000, 900, 300),
					s -> ModContent.NUTRIENT_SOLUTION = s, s -> ModContent.FLOWING_NUTRIENT_SOLUTION = s),
			// MOD-922: liquid honey, the apiary's product — the densest and thickest thing the mod pours.
			pair("honey", HoneyFluid::new, new FluidPhysics(1400, 6000, 300),
					s -> ModContent.HONEY = s, s -> ModContent.FLOWING_HONEY = s),
			// MOD-468: steam lives only in tanks and pipes — "water vapour at the boil". It has no block to
			// borrow a name from, so its type uses the fluid key every lang file carries.
			single("steam", SteamFluid::new, new FluidPhysics(1, 200, 373), "fluid.alaindustrial.steam",
					s -> ModContent.STEAM = s),
			// MOD-818: liquid experience, the Electric Mob Trap's second product. Tank-only like steam (no
			// block, no bucket), at the water-like physics other mods give theirs.
			single("experience", ExperienceFluid::new, new FluidPhysics(1000, 1000, 300),
					"fluid.alaindustrial.experience", s -> ModContent.EXPERIENCE = s));

	/** The entry with the still id {@code id}; throws for an unknown id. */
	public static FluidDef<?> byId(String id) {
		for (FluidDef<?> def : FLUIDS) {
			if (def.id().equals(id)) {
				return def;
			}
		}
		throw new IllegalArgumentException("no fluid " + id + " in ModFluidsManifest.FLUIDS");
	}
}
