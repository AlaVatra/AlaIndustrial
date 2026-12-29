package dev.alaindustrial.client.guide;

import java.util.List;

/**
 * Where the guide book opens (MOD-1051): the tab's index and the entry's, {@code -1} for the tab's list of entries.
 * Minecraft-free.
 */
record GuidePlace(int tab, int entry) {

	/**
	 * The place of an entry named by ids. An entry the book does not have opens the list of its tab, and a tab it does
	 * not have the book's first page, beside the column of all tabs: a link is never a dead end.
	 */
	static GuidePlace of(List<GuideContent.Tab> tabs, String tabId, String entryId) {
		for (int tab = 0; tab < tabs.size(); tab++) {
			if (!tabs.get(tab).id.equals(tabId)) {
				continue;
			}
			List<GuideContent.Entry> entries = tabs.get(tab).entries;
			for (int entry = 0; entry < entries.size(); entry++) {
				if (entries.get(entry).id.equals(entryId)) {
					return new GuidePlace(tab, entry);
				}
			}
			return start(tabs, tab);
		}
		return start(tabs, 0);
	}

	/** What a tab shows when it is picked: its only entry (the intro tabs), or its list. */
	static GuidePlace start(List<GuideContent.Tab> tabs, int tab) {
		return new GuidePlace(tab, tab < tabs.size() && tabs.get(tab).entries.size() == 1 ? 0 : -1);
	}
}
