package dev.alaindustrial.journal;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * What a player can make, read from the mod's shipped recipes, tags and advancements: the oracle of
 * {@link JournalManifestTest}.
 *
 * <p>Vanilla items count as found. The mod's own come from the world only through {@link #FOUND}, and everything else
 * must have a recipe; a machine's recipe also needs the machine. A recipe of a type missing from {@link #STATION} is
 * ignored, which can only make an item harder to reach, never easier.
 */
final class JournalWorld {

	private static final String MOD = "alaindustrial:";

	/** Dug, picked or filled in the world. */
	private static final Set<String> FOUND = Set.of(MOD + "raw_tin", MOD + "raw_silver", MOD + "raw_nickel",
			MOD + "raw_uranium", MOD + "raw_sulfur", MOD + "kok_sagyz_root",
			MOD + "kok_sagyz_seeds", MOD + "oil_bucket");

	/** The machine a recipe type needs. */
	private static final Map<String, String> STATION = Map.of("maceration", "macerator", "compressing", "compressor",
			"extracting", "extractor", "smelting", "electric_furnace", "alloying", "alloy_smelter",
			"vulcanizing", "vulcanizer");

	private record Recipe(String result, List<JsonElement> ingredients, String station) {
	}

	private final List<Recipe> recipes = new ArrayList<>();
	private final Map<String, JsonArray> tags = new HashMap<>();
	private final Set<String> guidePages = new HashSet<>();

	private JournalWorld() {
	}

	static JournalWorld shipped() {
		JournalWorld world = new JournalWorld();
		forEachJson("/data/alaindustrial/recipe", (id, json) -> world.addRecipe(json.getAsJsonObject()));
		for (String namespace : List.of("alaindustrial", "c")) {
			forEachJson("/data/" + namespace + "/tags/item", (id, json) ->
					world.tags.put(namespace + ":" + id, json.getAsJsonObject().getAsJsonArray("values")));
		}
		// The one part with no recipe: a blank becomes it once it is charged full.
		world.recipes.add(new Recipe(MOD + "energy_crystal", List.of(new JsonPrimitive(MOD + "energy_crystal_blank")),
				null));
		JsonObject book = parse(resource("/assets/alaindustrial/guide_book/en_us.json")).getAsJsonObject();
		for (JsonElement tab : book.getAsJsonArray("tabs")) {
			for (JsonElement entry : tab.getAsJsonObject().getAsJsonArray("entries")) {
				world.guidePages.add(id(tab) + "/" + id(entry));
			}
		}
		return world;
	}

	boolean itemExists(String item) {
		return !item.startsWith(MOD) || exists("/assets/alaindustrial/items/" + item.substring(MOD.length()) + ".json");
	}

	boolean advancementExists(String path) {
		return exists("/data/alaindustrial/advancement/" + path + ".json");
	}

	boolean guidePageExists(JournalItem.GuideLink link) {
		return guidePages.contains(link.tab() + "/" + link.entry());
	}

	/** Everything that can be made without ever holding one of {@code without}. */
	Set<String> reachable(Set<String> without) {
		Set<String> have = new HashSet<>(FOUND);
		have.removeAll(without);
		boolean grew = true;
		while (grew) {
			grew = false;
			for (Recipe recipe : recipes) {
				if (!without.contains(recipe.result()) && !have.contains(recipe.result())
						&& (recipe.station() == null || have.contains(recipe.station()))
						&& recipe.ingredients().stream().allMatch(ingredient -> available(ingredient, have))) {
					have.add(recipe.result());
					grew = true;
				}
			}
		}
		return have;
	}

	/** Whether the thing the item is about can be made, and some advancement of it earned. */
	boolean canEarn(JournalItem item, Set<String> have) {
		return available(item.icon(), have) && item.advancements().stream().anyMatch(path -> {
			JsonObject json = parse(resource("/data/alaindustrial/advancement/" + path + ".json")).getAsJsonObject();
			JsonObject criteria = json.getAsJsonObject("criteria");
			for (JsonElement anyOf : json.getAsJsonArray("requirements")) {
				boolean met = false;
				for (JsonElement name : anyOf.getAsJsonArray()) {
					met |= canMeet(criteria.getAsJsonObject(name.getAsString()), have);
				}
				if (!met) {
					return false;
				}
			}
			return true;
		});
	}

	/** Item and block conditions are followed; any other trigger is a deed, and its tool is the item's icon. */
	private boolean canMeet(JsonObject criterion, Set<String> have) {
		JsonObject conditions = criterion.getAsJsonObject("conditions");
		return switch (criterion.get("trigger").getAsString()) {
			case "minecraft:inventory_changed" -> {
				for (JsonElement item : conditions.getAsJsonArray("items")) {
					JsonElement ids = item.getAsJsonObject().get("items");
					if (ids != null && !available(ids, have)) {
						yield false;
					}
				}
				yield true;
			}
			case "minecraft:placed_block" -> {
				JsonElement blocks = conditions.get("location").isJsonObject()
						? conditions.getAsJsonObject("location").get("blocks") : null;
				yield blocks == null || available(blocks, have);
			}
			default -> true;
		};
	}

	private void addRecipe(JsonObject json) {
		JsonElement result = json.get("result");
		if (result == null) {
			return;
		}
		String[] type = json.get("type").getAsString().split(":");
		boolean ours = type[0].equals("alaindustrial") && !type[1].startsWith("crafting");
		if (ours && !STATION.containsKey(type[1])) {
			return;
		}
		List<JsonElement> ingredients = new ArrayList<>();
		for (String field : List.of("ingredient", "template", "base", "addition", "input", "material")) {
			if (json.has(field)) {
				ingredients.add(json.get(field));
			}
		}
		if (json.has("ingredients")) {
			json.getAsJsonArray("ingredients").forEach(ingredients::add);
		}
		if (json.has("key")) {
			json.getAsJsonObject("key").asMap().values().forEach(ingredients::add);
		}
		if (json.has("components")) {
			json.getAsJsonArray("components").forEach(part ->
					ingredients.add(part.getAsJsonObject().get("ingredient")));
		}
		if (ingredients.isEmpty()) {
			throw new IllegalStateException("a recipe with no ingredient this test can read: " + json);
		}
		recipes.add(new Recipe(result.isJsonObject() ? id(result) : result.getAsString(), ingredients,
				ours ? MOD + STATION.get(type[1]) : null));
	}

	/** An id, a tag, or a list of either. */
	private boolean available(JsonElement ingredient, Set<String> have) {
		if (ingredient.isJsonArray()) {
			for (JsonElement option : ingredient.getAsJsonArray()) {
				if (available(option, have)) {
					return true;
				}
			}
			return false;
		}
		return available(ingredient.isJsonObject() ? id(ingredient) : ingredient.getAsString(), have);
	}

	/** A tag the mod does not write into is a vanilla or loader one, and those have vanilla items. */
	private boolean available(String id, Set<String> have) {
		if (!id.startsWith("#")) {
			return !id.startsWith(MOD) || have.contains(id);
		}
		JsonArray values = tags.get(id.substring(1));
		return values == null || available(values, have);
	}

	private static String id(JsonElement json) {
		return json.getAsJsonObject().get("id").getAsString();
	}

	@FunctionalInterface
	private interface JsonVisitor {
		void visit(String id, JsonElement json);
	}

	private static void forEachJson(String folder, JsonVisitor visitor) {
		Path root = resource(folder);
		try (Stream<Path> files = Files.walk(root)) {
			files.filter(file -> file.toString().endsWith(".json")).sorted().forEach(file -> visitor.visit(
					root.relativize(file).toString().replace('\\', '/').replaceFirst("\\.json$", ""), parse(file)));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static boolean exists(String path) {
		return JournalWorld.class.getResource(path) != null;
	}

	private static Path resource(String path) {
		try {
			return Path.of(JournalWorld.class.getResource(path).toURI());
		} catch (URISyntaxException e) {
			throw new IllegalStateException(e);
		}
	}

	private static JsonElement parse(Path file) {
		try {
			return JsonParser.parseString(Files.readString(file));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
