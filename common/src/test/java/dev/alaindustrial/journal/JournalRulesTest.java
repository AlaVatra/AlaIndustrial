package dev.alaindustrial.journal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.alaindustrial.journal.JournalRules.Visibility;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Crediting items and closing chapters (MOD-1049), on three small chapters of its own. */
class JournalRulesTest {

	private static final JournalChapter A = chapter("a",
			item("a", "a_step", JournalRole.STEP, "step"), item("a", "a_goal", JournalRole.MILESTONE, "a1", "a2"));
	private static final JournalChapter B = chapter("b",
			item("b", "b_one", JournalRole.MILESTONE, "b1"), item("b", "b_two", JournalRole.MILESTONE, "b2"),
			item("b", "b_extra", JournalRole.OPTIONAL, "extra"));
	private static final JournalChapter C = chapter("c", item("c", "c_goal", JournalRole.MILESTONE, "c1"));
	private static final List<JournalChapter> CHAPTERS = List.of(A, B, C);

	private static JournalChapter chapter(String id, JournalItem... items) {
		return new JournalChapter(id, "minecraft:stone", List.of(items), JournalReward.NONE);
	}

	private static JournalItem item(String chapter, String id, JournalRole role, String... advancements) {
		return new JournalItem(chapter, id, "minecraft:stone", role, List.of(advancements), advancements.length > 1,
				false, new JournalItem.GuideLink("tab", "entry"), null);
	}

	private static JournalRules.Advance advance(JournalState state, String... earned) {
		return JournalRules.advance(CHAPTERS, state, Set.of(earned)::contains);
	}

	@Test
	void anyOfItsAdvancementsClosesAnItem() {
		assertEquals(Set.of("a_goal"), advance(JournalState.EMPTY, "a1").state().items());
		assertEquals(Set.of("a_goal"), advance(JournalState.EMPTY, "a2").state().items());
	}

	@Test
	void theMilestonesAloneCloseAChapter() {
		assertEquals(List.of(), advance(JournalState.EMPTY, "step").closed());
		assertEquals(List.of(A), advance(JournalState.EMPTY, "a1").closed());
		assertEquals(List.of(A), advance(JournalState.EMPTY, "a1", "b1", "extra").closed(), "b lacks its second");
	}

	@Test
	void anItemOfAChapterNotYetOpenIsCreditedAndClosesNothing() {
		JournalRules.Advance early = advance(JournalState.EMPTY, "b1", "b2");
		assertEquals(Set.of("b_one", "b_two"), early.state().items());
		assertEquals(List.of(), early.closed());

		JournalRules.Advance opened = advance(early.state(), "b1", "b2", "a1");
		assertEquals(List.of(A, B), opened.closed(), "the work done ahead closes the next chapter at once");
		assertEquals(Set.of("a", "b"), opened.state().chapters());
	}

	@Test
	void aClosedChapterIsNeverReportedAgain() {
		JournalState closed = advance(JournalState.EMPTY, "a1").state();
		JournalRules.Advance again = advance(closed, "a1", "a2", "step");
		assertEquals(List.of(), again.closed());
		assertEquals(Set.of("a"), again.state().chapters());
	}

	@Test
	void nothingEarnedChangesNothing() {
		JournalState state = advance(JournalState.EMPTY, "a1", "extra").state();
		assertEquals(state, advance(state, "a1", "extra").state());
		assertEquals(state, advance(state).state(), "an advancement taken away does not reopen an item");
	}

	/** A chapter that lost an item or grew a milestone in an update stays closed, and the one after it goes on. */
	@Test
	void aChapterClosedInThePastStaysClosed() {
		JournalState old = new JournalState(Set.of(), Set.of("a"));
		assertEquals(List.of(B), advance(old, "b1", "b2").closed());
	}

	@Test
	void idsOfANewerBuildAreKept() {
		JournalState newer = new JournalState(Set.of("from_the_future"), Set.of("chapter_nine"));
		JournalState after = advance(newer, "a1").state();
		assertEquals(Set.of("from_the_future", "a_goal"), after.items());
		assertEquals(Set.of("chapter_nine", "a"), after.chapters());
		assertEquals(0, newer.fragments());
	}

	@Test
	void theJournalShowsTheOpenChapterAndTheNextOne() {
		assertEquals(Visibility.OPEN, JournalRules.visibility(CHAPTERS, JournalState.EMPTY, A));
		assertEquals(Visibility.NEXT, JournalRules.visibility(CHAPTERS, JournalState.EMPTY, B));
		assertEquals(Visibility.HIDDEN, JournalRules.visibility(CHAPTERS, JournalState.EMPTY, C));

		JournalState second = new JournalState(Set.of(), Set.of("a"));
		assertEquals(Visibility.OPEN, JournalRules.visibility(CHAPTERS, second, A));
		assertEquals(Visibility.OPEN, JournalRules.visibility(CHAPTERS, second, B));
		assertEquals(Visibility.NEXT, JournalRules.visibility(CHAPTERS, second, C));
	}

	@Test
	void fragmentsComeOnlyFromClosedChapters() {
		assertEquals(0, new JournalState(JournalManifest.ITEM_IDS, Set.of()).fragments());
		assertEquals(0, new JournalState(Set.of(), Set.of("rubber")).fragments());
		assertEquals(3, new JournalState(Set.of(), JournalManifest.CHAPTER_IDS).fragments());
	}

	@Test
	void theStateCannotBeChangedFromOutside() {
		assertThrows(UnsupportedOperationException.class, () -> JournalState.EMPTY.items().add("x"));
		assertThrows(IllegalArgumentException.class, () -> item("a", "no_way_to_close", JournalRole.STEP));
	}

	@Test
	void keysFollowOneScheme() {
		JournalItem mill = JournalManifest.FIRST_CURRENT.items().getFirst();
		assertEquals("journal.alaindustrial.first_current.free_power.title", mill.titleKey());
		assertEquals("journal.alaindustrial.first_current.free_power.do", mill.doKey());
		assertEquals("journal.alaindustrial.first_current.free_power.why", mill.whyKey());
		assertEquals("journal.alaindustrial.first_current.free_power.where", mill.whereKey());
		assertEquals("journal.alaindustrial.mv.title", JournalManifest.MV.titleKey());
		assertEquals("journal.alaindustrial.mv.goal", JournalManifest.MV.goalKey());
		assertEquals("journal.alaindustrial.mv.next", JournalManifest.MV.nextKey());
	}

	@Test
	void theJournalAsksOnlyForAdvancementsItNames() {
		assertTrue(JournalManifest.asksFor("cable_power"));
		assertFalse(JournalManifest.asksFor("first_reactor"));
		assertTrue(JournalReward.NONE.isEmpty());
		assertFalse(JournalReward.item("minecraft:stone", 1).isEmpty());
		assertFalse(JournalManifest.MV.reward().isEmpty());
	}

	@Test
	void theNextStepIsTheFirstOpenMilestoneOfTheOpenChapter() {
		assertEquals("a_goal", JournalRules.nextStep(CHAPTERS, JournalState.EMPTY).id(), "not the step before");
		assertEquals("a_goal", JournalRules.nextStep(CHAPTERS, advance(JournalState.EMPTY, "b1").state()).id());
		assertEquals("b_two", JournalRules.nextStep(CHAPTERS, advance(JournalState.EMPTY, "a1", "b1").state()).id());
	}

	@Test
	void withEveryChapterClosedThereIsNoNextStep() {
		JournalState all = advance(JournalState.EMPTY, "a1", "b1", "b2", "c1").state();
		assertNull(JournalRules.openChapter(CHAPTERS, all));
		assertNull(JournalRules.nextStep(CHAPTERS, all));
	}

	@Test
	void idsOfANewerBuildCountForNothing() {
		JournalState state = new JournalState(Set.of("a_step", "newer_item"), Set.of("newer_chapter"));
		assertEquals(1, state.closedItems(A));
		assertEquals(A, JournalRules.openChapter(CHAPTERS, state));
		assertEquals(Visibility.OPEN, JournalRules.visibility(CHAPTERS, state, A));
	}
}
