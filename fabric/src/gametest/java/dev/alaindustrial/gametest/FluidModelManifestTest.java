package dev.alaindustrial.gametest;

import dev.alaindustrial.client.ClientContentManifest;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/**
 * L3 characterization of the client fluid models (MOD-708, batch 0): the shared
 * {@link ClientContentManifest#FLUID_MODELS} names the same eight (texture, fluid, still sprite, flowing sprite)
 * lines, in the same order, that both clients register today. Deriving that list from the shared fluid
 * declarations must leave it unchanged.
 *
 * <p>Minecraft 26.4 keeps one fluid per liquid (MOD-1059): a model names one fluid, whose still and flowing
 * states it draws with its two sprites, so the 26.3 column of the flowing fluid became the pair of sprites.
 *
 * <p>On the Fabric client lane because the manifest is a client class: initialising it builds key
 * mappings and renderer providers, which neither server gametest lane nor the NeoForge L1.5 lane loads
 * (MOD-699 research). It takes no frame. {@link #check} is plain Java, so the comparison can also be run
 * against the manifest outside the game.
 *
 * <p><b>Updated only by hand</b>, in a commit that names the behaviour change (ADR-032).
 */
public class FluidModelManifestTest implements FabricClientGameTest {

	/** The reference: {@code <texture> <fluid> <still sprite> <flowing sprite>}, in registration order. */
	public static final List<String> EXPECTED = List.of(
			"oil oil alaindustrial:block/oil_still alaindustrial:block/oil_flow",
			"diesel diesel alaindustrial:block/diesel_still alaindustrial:block/diesel_flow",
			"fuel_oil fuel_oil alaindustrial:block/fuel_oil_still alaindustrial:block/fuel_oil_flow",
			"biofuel biofuel alaindustrial:block/biofuel_still alaindustrial:block/biofuel_flow",
			"nutrient_solution nutrient_solution alaindustrial:block/nutrient_solution_still"
					+ " alaindustrial:block/nutrient_solution_flow",
			"honey honey alaindustrial:block/honey_still alaindustrial:block/honey_flow",
			"steam steam alaindustrial:block/steam_still alaindustrial:block/steam_flow",
			"experience experience alaindustrial:block/experience_still alaindustrial:block/experience_flow");

	/** The lines of {@code models}, in order. */
	public static List<String> lines(List<ClientContentManifest.FluidModelDef> models) {
		List<String> lines = new ArrayList<>();
		for (ClientContentManifest.FluidModelDef def : models) {
			var model = def.model();
			lines.add(def.texture() + " " + def.still() + " " + model.stillMaterial().sprite() + " "
					+ model.flowingMaterial().sprite());
		}
		return lines;
	}

	/** {@code null} when {@code models} matches {@link #EXPECTED}, else what differs. */
	public static String check(List<ClientContentManifest.FluidModelDef> models) {
		List<String> actual = lines(models);
		return actual.equals(EXPECTED) ? null
				: "MOD-708: client fluid models differ — expected " + EXPECTED + ", got " + actual;
	}

	/**
	 * @implements MOD-708-FLD03 — the client registers the same eight fluid models, texture, fluid and sprites,
	 *     in the same order
	 */
	@Override
	public void runTest(ClientGameTestContext context) {
		String problem = context.computeOnClient(client -> check(ClientContentManifest.FLUID_MODELS));
		if (problem != null) {
			throw new AssertionError(problem);
		}
	}
}
