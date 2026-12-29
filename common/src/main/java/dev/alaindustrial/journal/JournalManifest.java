package dev.alaindustrial.journal;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * Every chapter of the Engineer's Journal in order (MOD-1049): the content, once, for the server's rules and the
 * client's screen alike. Minecraft-free, so {@code JournalManifestTest} can prove the whole graph on the L1 lane.
 *
 * <p>The spec is {@code docs/blocks/utility/engineer_journal.md}. The ids are what player files hold: an item or a
 * chapter may be added, but a shipped id is never renamed or reused.
 */
public final class JournalManifest {

	/** Chapter 0: the first hour, by hand. */
	public static final JournalChapter RECORD = chapter("record", "alaindustrial:guide_book", JournalReward.NONE,
			item("guide_book", "alaindustrial:guide_book").earnedBy("root").where()
					.guide("getting_started", "welcome"),
			item("wooden_gear", "alaindustrial:wooden_gear").earnedBy("wooden_gear")
					.guide("items", "iron_gear").blueprint("gears_and_bearings"),
			item("first_plate", "alaindustrial:iron_plate").earnedBy("first_plate").where()
					.guide("items", "forge_hammer").blueprint("forge_hammer"),
			item("machine_casing", "alaindustrial:machine_casing").earnedBy("machine_casing")
					.guide("items", "machine_casing").blueprint("circuits"),
			item("copper_cable", "alaindustrial:copper_cable").milestone().earnedBy("first_wire")
					.guide("energy", "copper_cable").blueprint("energy_basics"));

	/** Chapter 1: power and the first machine. */
	public static final JournalChapter FIRST_CURRENT = chapter("first_current", "alaindustrial:battery_box",
			JournalReward.item("alaindustrial:electronic_circuit", 1),
			item("free_power", "alaindustrial:water_mill").earnedBy("free_power").choice().where()
					.guide("energy", "water_mill").blueprint("wind_and_water"),
			item("battery_box", "alaindustrial:battery_box").earnedBy("first_storage").where()
					.guide("energy", "battery_box").blueprint("solar_storage"),
			item("first_machine", "alaindustrial:block_breaker").milestone().earnedBy("cable_power").where()
					.guide("processing", "block_breaker").blueprint("automation"),
			item("wrench", "alaindustrial:wrench").earnedBy("wrench_work").where()
					.guide("items", "wrench").blueprint("tool_kit"),
			item("first_trade", "minecraft:emerald").earnedBy("first_trade").where()
					.guide("other", "industrial_workbench").blueprint("industrial_workbench"),
			item("night_shift", "minecraft:clock").optional().earnedBy("night_shift")
					.guide("energy", "battery_box").blueprint("solar_storage"));

	/** Chapter 2: ores and electronics. */
	public static final JournalChapter CIRCUIT = chapter("circuit", "alaindustrial:electronic_circuit",
			JournalReward.item("alaindustrial:kok_sagyz_seeds", 4),
			item("ores", "alaindustrial:raw_tin").earnedBy("ore_hunter", "smelter").choice().where()
					.guide("world_automation", "tin_ore").blueprint("mod_ores"),
			item("circuit", "alaindustrial:electronic_circuit").milestone().earnedBy("first_circuit").choice().where()
					.guide("items", "electronic_circuit").blueprint("circuits"),
			item("macerator", "alaindustrial:macerator").milestone().earnedBy("dust_to_dust")
					.guide("processing", "macerator").blueprint("ore_processing"),
			item("second_power", "alaindustrial:solar_panel").earnedBy("solar_power", "first_generator").choice()
					.guide("energy", "solar_panel").blueprint("solar_storage"),
			item("alloy", "alaindustrial:alloy_smelter").earnedBy("first_alloy").where()
					.guide("processing", "alloy_smelter").blueprint("smelting"),
			item("analyzer", "alaindustrial:network_analyzer").earnedBy("network_analyst")
					.guide("items", "network_analyzer").blueprint("tool_kit"),
			item("industrialization", "alaindustrial:compressor").optional().earnedBy("industrialization")
					.guide("processing", "electric_furnace").blueprint("ore_processing"));

	/** Chapter 3: rubber and insulated cable. */
	public static final JournalChapter RUBBER = chapter("rubber", "alaindustrial:rubber",
			JournalReward.item("alaindustrial:tempered_iron_plate", 2),
			item("rubber_source", "alaindustrial:kok_sagyz_root").earnedBy("kok_sagyz_root", "first_oil")
					.choice().where()
					.guide("world_automation", "kok_sagyz").blueprint("kok_sagyz_farm"),
			item("sulfur", "alaindustrial:sulfur_dust").earnedBy("sulfur").where()
					.guide("world_automation", "sulfur_ore").blueprint("rubber_materials"),
			item("vulcanizer", "alaindustrial:vulcanizer").earnedBy("rubber_production")
					.guide("processing", "vulcanizer").blueprint("rubber_line"),
			item("insulated_cable", "alaindustrial:insulated_copper_cable").milestone().earnedBy("cable_insulation")
					.guide("energy", "insulated_copper_cable").blueprint("cable_grades"));

	/** Chapter 4: medium voltage. */
	public static final JournalChapter MV = chapter("mv", "alaindustrial:cesu",
			new JournalReward(null, 0, 3, "journal.alaindustrial.mv.rank"),
			item("advanced_circuit", "alaindustrial:advanced_circuit").milestone().earnedBy("advanced_circuit")
					.guide("items", "advanced_circuit").blueprint("circuits"),
			item("advanced_casing", "alaindustrial:advanced_machine_casing").earnedBy("advanced_casing").where()
					.guide("items", "advanced_machine_casing").blueprint("circuits"),
			item("gold_cable", "alaindustrial:gold_cable").earnedBy("gold_cable")
					.guide("energy", "gold_cable").blueprint("cable_grades"),
			item("cesu", "alaindustrial:cesu").milestone().earnedBy("mv_storage")
					.guide("energy", "cesu").blueprint("mv_storage"),
			item("assembler", "alaindustrial:assembler").earnedBy("assembler_work").where()
					.guide("processing", "assembler").blueprint("automation"),
			item("mv_goal", "alaindustrial:jetpack_mk2").optional().earnedBy("mv_goal").where()
					.guide("items", "jetpack_mk2").blueprint("jetpack"));

	/** The chapters in the order they open. */
	public static final List<JournalChapter> CHAPTERS = List.of(RECORD, FIRST_CURRENT, CIRCUIT, RUBBER, MV);

	/** The ids of {@link #CHAPTERS}. */
	public static final Set<String> CHAPTER_IDS =
			CHAPTERS.stream().map(JournalChapter::id).collect(Collectors.toUnmodifiableSet());

	/** The ids of every item. */
	public static final Set<String> ITEM_IDS = CHAPTERS.stream().flatMap(chapter -> chapter.items().stream())
			.map(JournalItem::id).collect(Collectors.toUnmodifiableSet());

	private static final Set<String> ADVANCEMENTS = CHAPTERS.stream().flatMap(chapter -> chapter.items().stream())
			.flatMap(item -> item.advancements().stream()).collect(Collectors.toUnmodifiableSet());

	private JournalManifest() {
	}

	/** Whether some item is closed by the mod's advancement with this path. */
	public static boolean asksFor(String advancement) {
		return ADVANCEMENTS.contains(advancement);
	}

	private static JournalChapter chapter(String id, String icon, JournalReward reward, Draft... items) {
		return new JournalChapter(id, icon, Arrays.stream(items).map(draft -> draft.in(id)).toList(), reward);
	}

	private static Draft item(String id, String icon) {
		return new Draft(id, icon);
	}

	/** An item being declared above; its chapter is known only once the chapter takes it. */
	private static final class Draft {
		private final String id;
		private final String icon;
		private JournalRole role = JournalRole.STEP;
		private List<String> advancements = List.of();
		private boolean choice;
		private boolean where;
		private JournalItem.@Nullable GuideLink guide;
		private @Nullable String blueprint;

		private Draft(String id, String icon) {
			this.id = id;
			this.icon = icon;
		}

		private Draft milestone() {
			role = JournalRole.MILESTONE;
			return this;
		}

		private Draft optional() {
			role = JournalRole.OPTIONAL;
			return this;
		}

		private Draft earnedBy(String... any) {
			advancements = List.of(any);
			return this;
		}

		private Draft choice() {
			choice = true;
			return this;
		}

		private Draft where() {
			where = true;
			return this;
		}

		private Draft guide(String tab, String entry) {
			guide = new JournalItem.GuideLink(tab, entry);
			return this;
		}

		private Draft blueprint(String blueprintId) {
			blueprint = blueprintId;
			return this;
		}

		private JournalItem in(String chapter) {
			return new JournalItem(chapter, id, icon, role, advancements, choice, where, guide, blueprint);
		}
	}
}
