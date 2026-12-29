package dev.alaindustrial.client.journal;

import dev.alaindustrial.client.AlaClientConfig;
import dev.alaindustrial.journal.JournalChapter;
import dev.alaindustrial.journal.JournalClientCache;
import dev.alaindustrial.journal.JournalManifest;
import dev.alaindustrial.journal.JournalState;
import net.minecraft.client.Minecraft;

/** Shows the chapter toast when {@link JournalChapterWatch} reports a chapter (MOD-1053). */
public final class JournalToasts {

	private static final JournalChapterWatch WATCH = new JournalChapterWatch();

	private JournalToasts() {
	}

	/** Every client tick, with the journal switched off too: what closes meanwhile is not news once it is back on. */
	public static void tick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.getConnection() == null) {
			return;
		}
		JournalState state = JournalClientCache.current();
		for (JournalChapter chapter : WATCH.tick(mc.getConnection(), JournalManifest.CHAPTERS, state)) {
			if (AlaClientConfig.showJournal) {
				mc.gui.toastManager().addToast(new JournalToast(chapter));
			}
		}
	}

	/** The player left the world. */
	public static void reset() {
		WATCH.reset();
	}
}
