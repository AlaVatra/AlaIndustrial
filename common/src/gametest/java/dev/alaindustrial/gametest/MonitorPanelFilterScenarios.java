package dev.alaindustrial.gametest;

import dev.alaindustrial.block.entity.MonitorPanelBlockEntity;
import dev.alaindustrial.registry.ModContent;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The monitor panel's watched item is a sample, never a stored item (MOD-1062). Setting it used to leave the item in
 * the hand while clearing the panel or breaking it handed out a copy, so every round made one more. Both ways out are
 * walked here through the real click path, with a survival player.
 */
public final class MonitorPanelFilterScenarios {

	/** This class's world gametests for every loader (ADR-038); nested so reading them does not initialise it. */
	public static final class Roster {
		public static final List<RosterEntry> ENTRIES = List.of(
				RosterEntry.of(MonitorPanelFilterScenarios::settingAndClearingMakesNoItem,
						"mod1062_monitor_panel_set_and_clear_makes_no_item"),
				RosterEntry.of(MonitorPanelFilterScenarios::breakingAFilledPanelDropsOnlyThePanel,
						"mod1062_monitor_panel_break_drops_only_the_panel"));

		private Roster() {}
	}

	private static final BlockPos PANEL = new BlockPos(2, 2, 2);

	private MonitorPanelFilterScenarios() {
	}

	/** Right-click the panel with whatever the player's main hand holds, as the game routes it. */
	private static void click(GameTestHelper helper, ServerPlayer player) {
		BlockPos at = helper.absolutePos(PANEL);
		player.gameMode.useItemOn(player, helper.getLevel(), player.getItemInHand(InteractionHand.MAIN_HAND),
				InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), Direction.NORTH, at, false));
	}

	private static ItemStack filter(GameTestHelper helper) {
		return helper.getBlockEntity(PANEL, MonitorPanelBlockEntity.class).getFilter();
	}

	/** A panel set to one diamond by a survival player who holds exactly one; null when that already failed. */
	private static ServerPlayer playerWhoSetTheDiamond(GameTestHelper helper) {
		helper.setBlock(PANEL, ModContent.MONITOR_PANEL.get());
		ServerPlayer player = AlaGameTestHelper.survivalPlayer(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND));
		click(helper, player);
		if (!filter(helper).is(Items.DIAMOND) || player.getInventory().countItem(Items.DIAMOND) != 1) {
			helper.fail("setting the panel must copy the item and leave it in the hand: panel " + filter(helper)
					+ ", player has " + player.getInventory().countItem(Items.DIAMOND));
			return null;
		}
		return player;
	}

	/**
	 * Setting and clearing a panel, with the item still in hand and with an empty hand, leaves the player with the one
	 * diamond they came with.
	 *
	 * @implements MOD-1062-MP01 — setting and clearing a panel makes no item
	 */
	public static void settingAndClearingMakesNoItem(GameTestHelper helper) {
		ServerPlayer player = playerWhoSetTheDiamond(helper);
		if (player == null) {
			return;
		}
		click(helper, player);
		if (!filter(helper).isEmpty() || player.getInventory().countItem(Items.DIAMOND) != 1) {
			helper.fail("cleared with the item in hand: panel " + filter(helper) + ", player has "
					+ player.getInventory().countItem(Items.DIAMOND) + " diamonds, expected 1");
			return;
		}
		click(helper, player);
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		click(helper, player);
		if (!filter(helper).isEmpty() || player.getInventory().countItem(Items.DIAMOND) != 0) {
			helper.fail("cleared with an empty hand: panel " + filter(helper) + ", player has "
					+ player.getInventory().countItem(Items.DIAMOND) + " diamonds, expected 0");
			return;
		}
		helper.assertItemEntityNotPresent(Items.DIAMOND, PANEL, 3.0);
		helper.succeed();
	}

	/**
	 * Breaking a filled panel drops the panel and nothing else.
	 *
	 * @implements MOD-1062-MP02 — breaking a filled panel drops only the panel
	 */
	public static void breakingAFilledPanelDropsOnlyThePanel(GameTestHelper helper) {
		if (playerWhoSetTheDiamond(helper) == null) {
			return;
		}
		helper.getLevel().destroyBlock(helper.absolutePos(PANEL), true);
		helper.assertItemEntityPresent(ModContent.MONITOR_PANEL.get().asItem(), PANEL, 2.0);
		helper.assertItemEntityNotPresent(Items.DIAMOND, PANEL, 3.0);
		helper.succeed();
	}
}
