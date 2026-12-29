package dev.alaindustrial.journal;

import dev.alaindustrial.attachment.PlayerAttachmentAccessor;
import net.minecraft.server.level.ServerPlayer;

/**
 * Server-side seam to a player's {@link JournalProgress} attachment (MOD-1049), the idiom of {@code SkillStore}.
 * Reading never writes; the only writer is {@link JournalService}.
 */
public final class JournalStore {

	private static PlayerAttachmentAccessor<JournalProgress> accessor;

	private JournalStore() {
	}

	/** Called once per loader during init. */
	public static void bind(PlayerAttachmentAccessor<JournalProgress> impl) {
		accessor = impl;
	}

	/** Without a store nothing can be recorded, so nothing may be paid either. */
	static boolean isBound() {
		return accessor != null;
	}

	/** How far the player is; {@link JournalState#EMPTY} while no loader bound the store. */
	public static JournalState get(ServerPlayer player) {
		return accessor == null ? JournalState.EMPTY : accessor.get(player).state();
	}

	/** Replaces the player's progress: saved, and synced to its owner. No-op while unbound. */
	public static void set(ServerPlayer player, JournalState state) {
		if (accessor != null) {
			accessor.set(player, new JournalProgress(state));
		}
	}
}
