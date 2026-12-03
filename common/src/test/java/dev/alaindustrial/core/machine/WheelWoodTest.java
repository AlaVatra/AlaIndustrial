package dev.alaindustrial.core.machine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** The woods of a wooden water wheel (MOD-1012). */
class WheelWoodTest {

	@Test
	void theSpokesAreTheStrippedLogUnderTheGamesOwnName() {
		assertEquals("stripped_oak_log", WheelWood.spokeTexture(WheelWood.DEFAULT_PLANKS));
		assertEquals("stripped_dark_oak_log", WheelWood.spokeTexture("dark_oak_planks"));
		assertEquals("stripped_crimson_stem", WheelWood.spokeTexture("crimson_planks"));
		assertEquals("stripped_warped_stem", WheelWood.spokeTexture("warped_planks"));
		assertEquals("stripped_bamboo_block", WheelWood.spokeTexture("bamboo_planks"));
	}

	@Test
	void everyWoodOfTheIconHasItsRecipe() throws IOException {
		Matcher wood = Pattern.compile("\"when\"\\s*:\\s*\"minecraft:([a-z_]+)_planks\"")
				.matcher(read("assets/alaindustrial/items/water_mill_wheel.json"));
		int woods = 0;
		while (wood.find()) {
			woods++;
			String recipe = read("data/alaindustrial/recipe/water_mill_wheel_" + wood.group(1) + ".json");
			assertEquals(2, recipe.split("minecraft:" + wood.group(1) + "_planks", -1).length - 1,
					"the recipe of " + wood.group(1) + " names its planks as material and as the result's wood");
		}
		assertTrue(woods >= 11, "the woods besides oak: " + woods);
	}

	private static String read(String path) throws IOException {
		try (InputStream in = WheelWoodTest.class.getClassLoader().getResourceAsStream(path)) {
			assertNotNull(in, path);
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}
}
