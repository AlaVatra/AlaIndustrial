package dev.alaindustrial.client.journal;

import dev.alaindustrial.journal.JournalChapter;
import dev.alaindustrial.journal.JournalItem;
import dev.alaindustrial.journal.JournalManifest;
import dev.alaindustrial.journal.JournalReward;
import dev.alaindustrial.journal.JournalRules;
import dev.alaindustrial.journal.JournalState;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** The sentences the profile and the journal share (MOD-1050, MOD-1053). */
public final class JournalLines {

	private static final List<JournalChapter> CHAPTERS = JournalManifest.CHAPTERS;

	private JournalLines() {
	}

	/**
	 * "Next: the nearest milestone, and where to get what it needs"; with all chapters closed, the last one's
	 * farewell.
	 */
	public static Component next(JournalState state) {
		JournalItem step = JournalRules.nextStep(CHAPTERS, state);
		if (step == null) {
			return Component.translatable(CHAPTERS.getLast().nextKey());
		}
		return Component.translatable("gui.alaindustrial.journal.next", Component.translatable(step.titleKey()),
				Component.translatable(step.hasWhere() ? step.whereKey() : step.doKey()));
	}

	/** The icon of {@link #next}. */
	public static ItemStack nextIcon(JournalState state) {
		JournalItem step = JournalRules.nextStep(CHAPTERS, state);
		return icon(step == null ? CHAPTERS.getLast().icon() : step.icon());
	}

	/** What closing a chapter gives, in words. Empty for a chapter that gives nothing. */
	public static Component reward(JournalReward reward) {
		MutableComponent text = Component.empty();
		if (reward.item() != null) {
			text.append(icon(reward.item()).getHoverName()).append(" ×" + reward.count());
		}
		if (reward.titleKey() != null) {
			text.append(Component.translatable(reward.titleKey()));
		}
		if (reward.fragments() > 0) {
			text.append(text.getSiblings().isEmpty() ? "" : ", ")
					.append(Component.translatable("gui.alaindustrial.journal.fragments", reward.fragments()));
		}
		return text;
	}

	/** The item with this full id; the empty stack when there is none. */
	public static ItemStack icon(String itemId) {
		return BuiltInRegistries.ITEM.getOptional(Identifier.parse(itemId)).map(ItemStack::new).orElse(ItemStack.EMPTY);
	}
}
