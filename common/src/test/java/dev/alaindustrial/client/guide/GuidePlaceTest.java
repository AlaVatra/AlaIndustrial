package dev.alaindustrial.client.guide;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Where a link into the guide book lands (MOD-1051). */
class GuidePlaceTest {

	private static final List<GuideContent.Tab> BOOK = List.of(tab("intro", "welcome"), tab("energy", "cable", "mill"));

	private static GuideContent.Tab tab(String id, String... entries) {
		GuideContent.Tab tab = new GuideContent.Tab();
		tab.id = id;
		tab.entries = Arrays.stream(entries).map(entryId -> {
			GuideContent.Entry entry = new GuideContent.Entry();
			entry.id = entryId;
			return entry;
		}).toList();
		return tab;
	}

	@Test
	void aKnownEntryIsFoundInItsOwnTab() {
		assertEquals(new GuidePlace(1, 1), GuidePlace.of(BOOK, "energy", "mill"));
		assertEquals(new GuidePlace(0, 0), GuidePlace.of(BOOK, "intro", "welcome"));
	}

	@Test
	void anUnknownEntryOpensTheListOfItsTab() {
		assertEquals(new GuidePlace(1, -1), GuidePlace.of(BOOK, "energy", "welcome"));
	}

	@Test
	void anUnknownTabOpensTheFirstPage() {
		assertEquals(new GuidePlace(0, 0), GuidePlace.of(BOOK, "nowhere", "mill"));
	}

	@Test
	void anEmptyBookIsNotAnError() {
		assertEquals(new GuidePlace(0, -1), GuidePlace.of(List.of(), "energy", "mill"));
	}
}
