package dev.alaindustrial.gametest;

import dev.alaindustrial.Industrialization;
import dev.alaindustrial.fluid.BiofuelFluid;
import dev.alaindustrial.fluid.DieselFluid;
import dev.alaindustrial.fluid.ExperienceFluid;
import dev.alaindustrial.fluid.FuelOilFluid;
import dev.alaindustrial.fluid.HoneyFluid;
import dev.alaindustrial.fluid.NutrientSolutionFluid;
import dev.alaindustrial.fluid.OilFluid;
import dev.alaindustrial.fluid.SteamFluid;
import dev.alaindustrial.registry.ModContent;
import dev.alaindustrial.registry.ModFluidsManifest;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.jspecify.annotations.Nullable;

/**
 * L2 characterization of the mod's fluids (MOD-708, batch 0; MOD-1059 for Minecraft 26.4), on both loaders.
 *
 * <p>Every one of the eight registered fluids is described by one line: the common fluid family it belongs to,
 * whether its source and flowing states are states of the one fluid, whether its default state is a source, the
 * 26.3 flowing id it used to have and the fluid that id reads as today, its bucket, the block its default state
 * becomes, and whether the loader-neutral {@link ModContent} handles resolve to the very object in the registry.
 * Since 26.4 a liquid is ONE fluid whose states carry {@code source} and {@code level}; the six
 * {@code flowing_<id>} fluids of 26.3 are no longer registered, and their ids read back as the fluid they became
 * ({@code LegacyFluidIds}). The {@code FLOWING_*} slots of {@link ModContent} name that same fluid.
 *
 * <p>The family is asked by {@code instanceof} against the common classes, never by the concrete class:
 * NeoForge registers its own subclasses, and the class itself is not behaviour.
 *
 * <p><b>Updated only by hand</b> from the capture this scenario logs on a mismatch, in a commit that names
 * the behaviour change (ADR-032).
 */
public final class FluidDefinitionScenarios {

	/** This class's world gametests for both loaders (ADR-038); nested so reading them does not initialise it. */
	public static final class Roster {
		public static final List<RosterEntry> ENTRIES = List.of(
				RosterEntry.of(FluidDefinitionScenarios::fluidDefinitionsMatchTheReference,
						"fluid_definitions_match_reference").ticks(40));

		private Roster() {}
	}

	private FluidDefinitionScenarios() {}

	/**
	 * One fluid and the loader-neutral handles that must name it, its bucket and its liquid block; {@code flowing}
	 * is the {@link ModContent} slot that held the 26.3 flowing form, or {@code null} for a tank-only fluid.
	 */
	private record Expected(String id, Supplier<? extends Fluid> fluid, @Nullable Supplier<? extends Fluid> flowing,
			Supplier<Item> bucket, Supplier<Block> block) {}

	/** The eight fluids in registration order, with the {@link ModContent} slots each loader binds. */
	private static List<Expected> fluids() {
		return List.of(
				new Expected("oil", () -> ModContent.OIL.get(), () -> ModContent.FLOWING_OIL.get(),
						() -> ModContent.OIL_BUCKET.get(), () -> ModContent.OIL_BLOCK.get()),
				new Expected("diesel", () -> ModContent.DIESEL.get(), () -> ModContent.FLOWING_DIESEL.get(),
						() -> ModContent.DIESEL_BUCKET.get(), () -> ModContent.DIESEL_BLOCK.get()),
				new Expected("fuel_oil", () -> ModContent.FUEL_OIL.get(), () -> ModContent.FLOWING_FUEL_OIL.get(),
						() -> ModContent.FUEL_OIL_BUCKET.get(), () -> ModContent.FUEL_OIL_BLOCK.get()),
				new Expected("biofuel", () -> ModContent.BIOFUEL.get(), () -> ModContent.FLOWING_BIOFUEL.get(),
						() -> ModContent.BIOFUEL_BUCKET.get(), () -> ModContent.BIOFUEL_BLOCK.get()),
				new Expected("nutrient_solution", () -> ModContent.NUTRIENT_SOLUTION.get(),
						() -> ModContent.FLOWING_NUTRIENT_SOLUTION.get(),
						() -> ModContent.NUTRIENT_SOLUTION_BUCKET.get(),
						() -> ModContent.NUTRIENT_SOLUTION_BLOCK.get()),
				new Expected("honey", () -> ModContent.HONEY.get(), () -> ModContent.FLOWING_HONEY.get(),
						() -> ModContent.HONEY_BUCKET.get(), () -> ModContent.HONEY_BLOCK.get()),
				new Expected("steam", () -> ModContent.STEAM.get(), null, () -> net.minecraft.world.item.Items.AIR,
						() -> net.minecraft.world.level.block.Blocks.AIR),
				new Expected("experience", () -> ModContent.EXPERIENCE.get(), null,
						() -> net.minecraft.world.item.Items.AIR, () -> net.minecraft.world.level.block.Blocks.AIR));
	}

	/** The reference: one line per fluid, in the order of {@link #fluids()}. */
	static final List<String> EXPECTED = List.of(
			"oil family=OilFluid forms=one isSource=true legacy=alaindustrial:flowing_oil>alaindustrial:oil"
					+ " bucket=alaindustrial:oil_bucket block=alaindustrial:oil handles=bound",
			"diesel family=DieselFluid forms=one isSource=true"
					+ " legacy=alaindustrial:flowing_diesel>alaindustrial:diesel"
					+ " bucket=alaindustrial:diesel_bucket block=alaindustrial:diesel handles=bound",
			"fuel_oil family=FuelOilFluid forms=one isSource=true"
					+ " legacy=alaindustrial:flowing_fuel_oil>alaindustrial:fuel_oil"
					+ " bucket=alaindustrial:fuel_oil_bucket block=alaindustrial:fuel_oil handles=bound",
			"biofuel family=BiofuelFluid forms=one isSource=true"
					+ " legacy=alaindustrial:flowing_biofuel>alaindustrial:biofuel"
					+ " bucket=alaindustrial:biofuel_bucket block=alaindustrial:biofuel handles=bound",
			"nutrient_solution family=NutrientSolutionFluid forms=one isSource=true"
					+ " legacy=alaindustrial:flowing_nutrient_solution>alaindustrial:nutrient_solution"
					+ " bucket=alaindustrial:nutrient_solution_bucket block=alaindustrial:nutrient_solution"
					+ " handles=bound",
			"honey family=HoneyFluid forms=one isSource=true legacy=alaindustrial:flowing_honey>alaindustrial:honey"
					+ " bucket=alaindustrial:honey_bucket block=alaindustrial:honey handles=bound",
			"steam family=SteamFluid forms=- isSource=true legacy=- bucket=minecraft:air block=minecraft:air"
					+ " handles=bound",
			"experience family=ExperienceFluid forms=- isSource=true legacy=- bucket=minecraft:air"
					+ " block=minecraft:air handles=bound");

	/** Every line this loader produces, in the order of {@link #fluids()}. */
	static List<String> capture() {
		List<String> lines = new ArrayList<>();
		for (Expected entry : fluids()) {
			lines.add(describe(entry));
		}
		return lines;
	}

	private static String describe(Expected entry) {
		Identifier key = Industrialization.id(entry.id());
		if (!BuiltInRegistries.FLUID.keySet().contains(key)) {
			return entry.id() + " unregistered";
		}
		Fluid fluid = BuiltInRegistries.FLUID.getValue(key);
		String forms = "-";
		if (fluid instanceof FlowingFluid flowingFluid) {
			FluidState source = flowingFluid.getSource();
			FluidState flowing = flowingFluid.getFlowing(7);
			boolean one = source.getType() == fluid && source.isSource() && flowing.getType() == fluid
					&& !flowing.isSource();
			forms = one ? "one" : "split";
		}
		Block block = fluid.defaultFluidState().createLegacyBlock().getBlock();
		boolean handles = entry.fluid().get() == fluid
				&& (entry.flowing() == null || entry.flowing().get() == fluid)
				&& fluid.getBucket().equals(BuiltInRegistries.ITEM.getResourceKey(entry.bucket().get()).orElse(null))
				&& entry.block().get() == block;
		return entry.id() + " family=" + family(fluid) + " forms=" + forms
				+ " isSource=" + fluid.defaultFluidState().isSource() + " legacy=" + legacy(entry.id())
				+ " bucket=" + fluid.getBucket().identifier()
				+ " block=" + BuiltInRegistries.BLOCK.getKey(block)
				+ " handles=" + (handles ? "bound" : "DIFFERENT");
	}

	/**
	 * The 26.3 flowing id of the fluid {@code id} and the fluid it reads as through the registry today
	 * ({@code <legacy>><current>}), {@code registered} appended if that id is still a registry entry of its own;
	 * {@code -} for a fluid that never had a flowing form.
	 */
	private static String legacy(String id) {
		String flowingId = ModFluidsManifest.byId(id).flowingId();
		if (flowingId == null) {
			return "-";
		}
		Identifier legacyId = Industrialization.id(flowingId);
		Fluid read = BuiltInRegistries.FLUID.getValue(legacyId);
		return legacyId + ">" + (read == null ? "nothing" : fluidId(read))
				+ (BuiltInRegistries.FLUID.keySet().contains(legacyId) ? " registered" : "");
	}

	private static String family(Fluid fluid) {
		if (fluid instanceof OilFluid) {
			return "OilFluid";
		}
		if (fluid instanceof DieselFluid) {
			return "DieselFluid";
		}
		if (fluid instanceof FuelOilFluid) {
			return "FuelOilFluid";
		}
		if (fluid instanceof BiofuelFluid) {
			return "BiofuelFluid";
		}
		if (fluid instanceof NutrientSolutionFluid) {
			return "NutrientSolutionFluid";
		}
		if (fluid instanceof HoneyFluid) {
			return "HoneyFluid";
		}
		if (fluid instanceof SteamFluid) {
			return "SteamFluid";
		}
		if (fluid instanceof ExperienceFluid) {
			return "ExperienceFluid";
		}
		return "other";
	}

	private static String fluidId(Fluid fluid) {
		return String.valueOf(BuiltInRegistries.FLUID.getKey(fluid));
	}

	/**
	 * @implements MOD-708-FLD01 — every fluid keeps its family, its source and flowing states as one fluid,
	 *     its 26.3 flowing id read as itself, bucket, liquid block and the {@code ModContent} handles bound to
	 *     the registered object, on both loaders
	 */
	public static void fluidDefinitionsMatchTheReference(GameTestHelper helper) {
		List<String> actual = capture();
		if (!actual.equals(EXPECTED)) {
			Industrialization.LOGGER.info("MOD-708 fluid definitions differ ({} lines)\n{}", actual.size(),
					String.join("\n", actual));
			int index = 0;
			while (index < Math.min(actual.size(), EXPECTED.size()) && actual.get(index).equals(EXPECTED.get(index))) {
				index++;
			}
			helper.fail("MOD-708: fluid definition differs at line " + (index + 1) + ": expected '"
					+ (index < EXPECTED.size() ? EXPECTED.get(index) : "<end>") + "', got '"
					+ (index < actual.size() ? actual.get(index) : "<end>") + "'. The full capture is in the log.");
			return;
		}
		helper.succeed();
	}
}
