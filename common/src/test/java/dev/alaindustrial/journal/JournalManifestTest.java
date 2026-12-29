package dev.alaindustrial.journal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.alaindustrial.client.blueprint.BlueprintCatalog;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * The journal's graph has no dead end (MOD-1049): every id it names exists, and every item of a chapter can be made
 * before the milestones of the chapters after it. {@link JournalWorld} reads the shipped data files, so a recipe
 * changed later is checked too.
 */
class JournalManifestTest {

	private static final JournalWorld WORLD = JournalWorld.shipped();

	@Test
	void theShippedJournalHasNoProblems() {
		assertEquals(List.of(), problems(JournalManifest.CHAPTERS));
	}

	@Test
	void theRewardsAreItemsOfTheMod() {
		for (JournalChapter chapter : JournalManifest.CHAPTERS) {
			String item = chapter.reward().item();
			assertTrue(item == null || WORLD.itemExists(item), chapter.id() + ": no item " + item);
			assertTrue(item == null || chapter.reward().count() > 0, chapter.id() + " gives nothing");
		}
	}

	/** Owner decision 2026-12-07: the first cable, and the first machine on it, need no circuit. */
	@Test
	void theFirstTwoChaptersNeedNoCircuit() {
		Set<String> reachable = WORLD.reachable(Set.of("alaindustrial:electronic_circuit"));
		for (JournalChapter chapter : List.of(JournalManifest.RECORD, JournalManifest.FIRST_CURRENT)) {
			for (JournalItem item : chapter.items()) {
				assertTrue(WORLD.canEarn(item, reachable), item.id() + " needs a circuit");
			}
		}
	}

	@Test
	void aPlantedMistakeIsNamed() {
		assertProblem("no advancement nothing_like_it", planted(JournalRole.MILESTONE, "alaindustrial:cesu",
				"nothing_like_it", "energy", "cesu", null));
		assertProblem("no guide page energy/nothing", planted(JournalRole.MILESTONE, "alaindustrial:cesu",
				"mv_storage", "energy", "nothing", null));
		assertProblem("no blueprint nothing", planted(JournalRole.MILESTONE, "alaindustrial:cesu",
				"mv_storage", "energy", "cesu", "nothing"));
		assertProblem("no item alaindustrial:nothing", planted(JournalRole.MILESTONE, "alaindustrial:nothing",
				"mv_storage", "energy", "cesu", null));
		assertProblem("has no milestone", planted(JournalRole.STEP, "alaindustrial:cesu",
				"mv_storage", "energy", "cesu", null));
	}

	/** The circuit asked for in chapter 0, whose next milestone is that very circuit: the dead end this looks for. */
	@Test
	void anItemThatNeedsALaterMilestoneIsNamed() {
		JournalChapter early = chapter("early", new JournalItem("early", "macerator_first", "alaindustrial:macerator",
				JournalRole.MILESTONE, List.of("dust_to_dust"), false, false,
				new JournalItem.GuideLink("processing", "macerator"), null));
		assertTrue(problems(List.of(early, JournalManifest.CIRCUIT)).stream()
				.anyMatch(problem -> problem.contains("macerator_first cannot be done")));
	}

	@Test
	void aRepeatedIdIsNamed() {
		assertTrue(problems(List.of(JournalManifest.RECORD, JournalManifest.RECORD)).stream()
				.anyMatch(problem -> problem.contains("twice")));
	}

	private static void assertProblem(String expected, JournalChapter chapter) {
		List<String> problems = problems(List.of(chapter));
		assertTrue(problems.stream().anyMatch(problem -> problem.contains(expected)), expected + " not in " + problems);
	}

	private static JournalChapter planted(JournalRole role, String icon, String advancement, String tab, String entry,
			String blueprint) {
		return chapter("planted", new JournalItem("planted", "planted_item", icon, role, List.of(advancement), false,
				false, new JournalItem.GuideLink(tab, entry), blueprint));
	}

	private static JournalChapter chapter(String id, JournalItem item) {
		return new JournalChapter(id, "minecraft:stone", List.of(item), JournalReward.NONE);
	}

	private static List<String> problems(List<JournalChapter> chapters) {
		List<String> problems = new ArrayList<>();
		Set<String> chapterIds = new HashSet<>();
		Set<String> itemIds = new HashSet<>();
		for (JournalChapter chapter : chapters) {
			if (!chapterIds.add(chapter.id())) {
				problems.add(chapter.id() + " is declared twice");
			}
			if (chapter.milestones().isEmpty()) {
				problems.add(chapter.id() + " has no milestone, so it closes by itself");
			}
			if (!WORLD.itemExists(chapter.icon())) {
				problems.add(chapter.id() + ": no item " + chapter.icon());
			}
			Set<String> reachable = WORLD.reachable(laterMilestones(chapters, chapter));
			for (JournalItem item : chapter.items()) {
				if (!itemIds.add(item.id())) {
					problems.add(item.id() + " is declared twice");
				}
				if (!item.chapter().equals(chapter.id())) {
					problems.add(item.id() + " stands in " + chapter.id() + " but names " + item.chapter());
				}
				List<String> unknown = unknownNames(item);
				problems.addAll(unknown);
				if (unknown.isEmpty() && !WORLD.canEarn(item, reachable)) {
					problems.add(item.id() + " cannot be done before the milestones of later chapters");
				}
			}
		}
		return problems;
	}

	private static List<String> unknownNames(JournalItem item) {
		List<String> problems = new ArrayList<>();
		if (!WORLD.itemExists(item.icon())) {
			problems.add(item.id() + ": no item " + item.icon());
		}
		for (String advancement : item.advancements()) {
			if (!WORLD.advancementExists(advancement)) {
				problems.add(item.id() + ": no advancement " + advancement);
			}
		}
		if (!WORLD.guidePageExists(item.guide())) {
			problems.add(item.id() + ": no guide page " + item.guide().tab() + "/" + item.guide().entry());
		}
		if (item.blueprint() != null && BlueprintCatalog.byId(item.blueprint()).isEmpty()) {
			problems.add(item.id() + ": no blueprint " + item.blueprint());
		}
		return problems;
	}

	/** What the milestones of the chapters after {@code chapter} are about. */
	private static Set<String> laterMilestones(List<JournalChapter> chapters, JournalChapter chapter) {
		Set<String> later = new HashSet<>();
		for (JournalChapter other : chapters.subList(chapters.indexOf(chapter) + 1, chapters.size())) {
			other.milestones().forEach(item -> later.add(item.icon()));
		}
		return later;
	}
}
