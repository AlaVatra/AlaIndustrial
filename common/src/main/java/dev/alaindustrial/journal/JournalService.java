package dev.alaindustrial.journal;

import dev.alaindustrial.Industrialization;
import dev.alaindustrial.attachment.PlayerDataCarryOver;
import dev.alaindustrial.compat.ServerDrops;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.ServerAdvancementManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Keeps a player's journal in step with their advancements and pays the chapters' rewards (MOD-1049, MOD-1052). Runs
 * when an advancement the journal asks for is earned, and on every join, which is how an old world gets credit for what
 * was done before the journal existed.
 */
public final class JournalService {

	private JournalService() {
	}

	/** The player just completed the advancement {@code id}. */
	public static void onAdvancementEarned(ServerPlayer player, Identifier id) {
		if (id.getNamespace().equals(Industrialization.MOD_ID) && JournalManifest.asksFor(id.getPath())) {
			refresh(player);
		}
	}

	/**
	 * Credits everything the player has earned and pays the chapters that closed. Writes nothing when nothing changed.
	 *
	 * <p>The chapter is recorded before its reward is handed out, so no path can pay it twice. Before the join has put
	 * the saved progress in place there is nothing to compare with: a chapter closed then would be paid, forgotten when
	 * the saved value lands, and paid again. The join itself calls this once the value is there.
	 */
	public static void refresh(ServerPlayer player) {
		if (!JournalStore.isBound() || PlayerDataCarryOver.isPending(player)) {
			return;
		}
		JournalState before = JournalStore.get(player);
		JournalRules.Advance advance = JournalRules.advance(JournalManifest.CHAPTERS, before,
				path -> hasEarned(player, path));
		if (advance.state().equals(before)) {
			return;
		}
		JournalStore.set(player, advance.state());
		for (JournalChapter chapter : advance.closed()) {
			pay(player, chapter.reward());
		}
	}

	private static boolean hasEarned(ServerPlayer player, String path) {
		ServerAdvancementManager advancements = player.level().getServer().getAdvancements();
		AdvancementHolder holder = advancements.get(Industrialization.id(path));
		return holder != null && player.getAdvancements().getOrStartProgress(holder).isDone();
	}

	/** Fragments and the title need no payment: both are read from the closed chapters. */
	private static void pay(ServerPlayer player, JournalReward reward) {
		if (reward.item() == null) {
			return;
		}
		ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(reward.item())),
				reward.count());
		Inventory inventory = player.getInventory();
		// A creative player's full inventory swallows whatever is added to it, and a dead player's is about to go.
		if (player.isAlive() && (inventory.getFreeSlot() >= 0 || !player.hasInfiniteMaterials())) {
			player.addItem(stack);
		}
		if (!stack.isEmpty()) {
			ServerDrops.drop(player, stack);
		}
	}
}
