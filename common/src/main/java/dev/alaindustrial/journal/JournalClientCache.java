package dev.alaindustrial.journal;

import java.util.function.Supplier;

/**
 * Client-side seam to the local player's journal (MOD-1049), the mirror of {@code SkillClientCache}: the attachment's
 * own sync fills it, there is no packet to ask for it.
 */
public final class JournalClientCache {

	private static Supplier<JournalProgress> reader = () -> JournalProgress.EMPTY;

	private JournalClientCache() {
	}

	/** Called once during client init: supplies the local player's synced attachment. */
	public static void bind(Supplier<JournalProgress> impl) {
		reader = impl;
	}

	/** The local player's progress as last synced, never null. */
	public static JournalState current() {
		JournalProgress progress = reader.get();
		return progress == null ? JournalState.EMPTY : progress.state();
	}
}
