package dev.alaindustrial.journal;

/** What closing an item of the Engineer's Journal means for its chapter (MOD-1049). */
public enum JournalRole {
	/** A suggestion: worth doing, never required. */
	STEP,
	/** The chapter closes when every one of its milestones is closed. */
	MILESTONE,
	/** A goal for its own sake; the UI marks it as optional. */
	OPTIONAL
}
