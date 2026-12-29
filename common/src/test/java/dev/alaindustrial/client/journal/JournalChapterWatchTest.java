package dev.alaindustrial.client.journal;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.alaindustrial.journal.JournalChapter;
import dev.alaindustrial.journal.JournalManifest;
import dev.alaindustrial.journal.JournalState;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** When the chapter toast is due (MOD-1053). */
class JournalChapterWatchTest {

	private static final JournalChapter FIRST = JournalManifest.CHAPTERS.get(0);
	private static final JournalChapter SECOND = JournalManifest.CHAPTERS.get(1);
	private static final Object WORLD = new Object();

	private final JournalChapterWatch watch = new JournalChapterWatch();

	private static JournalState closed(String... chapters) {
		return new JournalState(Set.of(), Set.of(chapters));
	}

	private List<JournalChapter> tick(Object connection, JournalState state) {
		return watch.tick(connection, JournalManifest.CHAPTERS, state);
	}

	private void settle(Object connection, JournalState state) {
		for (int i = 0; i < JournalChapterWatch.SETTLE_TICKS; i++) {
			assertEquals(List.of(), tick(connection, state));
		}
	}

	@Test
	void aChapterClosedInPlayIsReportedOnce() {
		settle(WORLD, JournalState.EMPTY);
		assertEquals(List.of(), tick(WORLD, JournalState.EMPTY));
		assertEquals(List.of(FIRST), tick(WORLD, closed(FIRST.id())));
		assertEquals(List.of(), tick(WORLD, closed(FIRST.id())));
	}

	@Test
	void chaptersClosedTogetherAreReportedInOrder() {
		settle(WORLD, JournalState.EMPTY);
		assertEquals(List.of(FIRST, SECOND), tick(WORLD, closed(SECOND.id(), FIRST.id())));
	}

	@Test
	void anOldWorldIsNotNewsHoweverLateItsStateArrivesInTheJoin() {
		tick(WORLD, JournalState.EMPTY);
		tick(WORLD, closed(FIRST.id()));
		settle(WORLD, closed(FIRST.id(), SECOND.id()));
		assertEquals(List.of(), tick(WORLD, closed(FIRST.id(), SECOND.id())));
	}

	@Test
	void anEmptyJournalAfterDeathOrADimensionChangeRepeatsNothing() {
		settle(WORLD, closed(FIRST.id()));
		tick(WORLD, JournalState.EMPTY);
		assertEquals(List.of(), tick(WORLD, closed(FIRST.id())));
		assertEquals(List.of(SECOND), tick(WORLD, closed(FIRST.id(), SECOND.id())));
	}

	@Test
	void anotherWorldStartsAfresh() {
		settle(WORLD, JournalState.EMPTY);
		settle(new Object(), closed(FIRST.id(), SECOND.id()));

		Object third = new Object();
		settle(third, JournalState.EMPTY);
		assertEquals(List.of(FIRST), tick(third, closed(FIRST.id())), "known in the last world, news in this one");
	}

	@Test
	void leavingAndJoiningAgainRepeatsNothing() {
		settle(WORLD, JournalState.EMPTY);
		tick(WORLD, closed(FIRST.id()));
		watch.reset();
		settle(WORLD, closed(FIRST.id()));
		assertEquals(List.of(), tick(WORLD, closed(FIRST.id())));
	}

	@Test
	void anUnknownChapterIsIgnored() {
		settle(WORLD, JournalState.EMPTY);
		assertEquals(List.of(), tick(WORLD, closed("from_a_newer_build")));
	}
}
