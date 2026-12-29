package dev.alaindustrial.client.journal;

import dev.alaindustrial.journal.JournalChapter;
import dev.alaindustrial.journal.JournalState;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Tells which chapters were closed while the player was playing (MOD-1053). There is no packet for it: the journal is a
 * synced attachment, so this compares what has arrived with what was already known. Minecraft-free, so L1 covers it.
 *
 * <p>What is already closed when a world is entered is not news. The first {@link #SETTLE_TICKS} of a connection are
 * therefore only learnt from: the attachment arrives a moment after the player does, and an old world is credited by
 * the server during the join. A known chapter is never forgotten within a connection, because a new player object
 * (death, another dimension) reads as an empty journal until its copy arrives.
 */
public final class JournalChapterWatch {

	/** How long after joining the arriving state is taken as already known. */
	static final int SETTLE_TICKS = 60;

	private final Set<String> known = new HashSet<>();
	private @Nullable Object connection;
	private int ticks;

	/**
	 * One client tick with a player in a world.
	 *
	 * @param connection the server connection; another one is another world or server
	 * @return the chapters closed since the last tick, in order
	 */
	public List<JournalChapter> tick(Object connection, List<JournalChapter> chapters, JournalState state) {
		if (this.connection != connection) {
			reset();
			this.connection = connection;
		}
		List<JournalChapter> closed = chapters.stream()
				.filter(chapter -> state.isClosed(chapter) && known.add(chapter.id())).toList();
		if (ticks < SETTLE_TICKS) {
			ticks++;
			return List.of();
		}
		return closed;
	}

	/** The player left the world. */
	public void reset() {
		connection = null;
		known.clear();
		ticks = 0;
	}
}
