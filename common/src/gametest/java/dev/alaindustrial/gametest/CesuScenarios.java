package dev.alaindustrial.gametest;

import dev.alaindustrial.Config;
import dev.alaindustrial.block.HorizontalMachineBlock;
import dev.alaindustrial.block.entity.CesuBlockEntity;
import dev.alaindustrial.item.energy.ItemEnergy;
import dev.alaindustrial.menu.CesuMenu;
import dev.alaindustrial.registry.ModContent;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Loader-neutral gametest bodies for the Reinforced Energy Storage (MOD-351).
 *
 * <p>Only the two behaviours that are genuinely new at this tier are covered here; everything else —
 * single-axis IO, storage-sink priority, the cascade, charge-through-break — is inherited unchanged
 * from the Battery Box and already has its own suites. Re-testing it would duplicate coverage without
 * adding a way to fail.
 *
 * <p><b>CESU-01 is the regression guard for a bug that actually shipped to the dev client.</b> A
 * vanilla {@code DataSlot} serialises as a signed 16-bit short, and this block's 100 000 EU buffer
 * arrived client-side as −31 072, so the GUI read "0 / −31072 EU (0%)". Since MOD-1061 the menu sends
 * every channel in two halves; bind the bare channels in {@code MachineMenu} again and this goes red.
 */
public final class CesuScenarios {

	/**
	 * This class's roster entries (nested so reading them does not initialise the class); the Fabric ids
	 * are those of the former {@code CesuGameTest} wrappers. Tick budgets differ per lane as they were wired
	 * by hand (Fabric annotation default 20, NeoForge 40) until MOD-717 batch 6 aligns them.
	 */
	public static final class Roster {
		public static final List<RosterEntry> ENTRIES = List.of(
				RosterEntry.of(CesuScenarios::cesu01SyncChannelsFitShort, "cesu_sync_channels_fit_short")
						.fabricId("CesuGameTest", "tcCesu001Fun01_syncChannelsFitShort")
						.ticks(20, 40),
				RosterEntry.of(CesuScenarios::cesu02ScaledChannelsMatchBuffer, "cesu_scaled_channels_match_buffer")
						.fabricId("CesuGameTest", "tcCesu001Fun02_scaledChannelsMatchBuffer")
						.ticks(20, 40),
				RosterEntry.of(CesuScenarios::cesu03DischargeSlotFillsBuffer, "cesu_discharge_slot_fills_buffer")
						.fabricId("CesuGameTest", "tcCesu001Fun03_dischargeSlotFillsBuffer")
						.ticks(20, 40));

		private Roster() {}
	}

	private CesuScenarios() {}

	private static final BlockPos STORE = new BlockPos(1, 2, 1);

	/** Place a store and return its block entity, or null (after failing the test) if it did not stick. */
	private static CesuBlockEntity place(GameTestHelper helper) {
		BlockState state = ModContent.CESU.get().defaultBlockState()
				.setValue(HorizontalMachineBlock.FACING, Direction.NORTH);
		helper.setBlock(STORE, state);
		// 26.2 GameTestHelper#getBlockEntity is typed and asserts presence itself; check the raw level
		// first so a missing BE fails with our message instead of an assertion from the harness.
		if (helper.getLevel().getBlockEntity(helper.absolutePos(STORE)) == null) {
			helper.fail("cesu block entity missing at " + STORE);
			return null;
		}
		return helper.getBlockEntity(STORE, CesuBlockEntity.class);
	}

	/** What the player's screen reads of {@code be}, its menu's numbers having crossed the 16-bit wire. */
	private static CesuMenu opened(GameTestHelper helper, CesuBlockEntity be) {
		Inventory inventory = AlaGameTestHelper.mockPlayerInLevel(helper).getInventory();
		CesuMenu client = new CesuMenu(1, inventory);
		MenuWire.open(be.createMenu(1, inventory, inventory.player), client);
		return client;
	}

	/**
	 * CESU-01 — the capacity survives the 16-bit wire, at an empty AND a full buffer, and so does the full
	 * charge, which is exactly the state the player saw broken.
	 *
	 * @implements TC-CESU-001-FUN01 — no sync channel overflows the 16-bit wire. Regression guard for
	 *     the shipped bug where the 100 000 EU buffer read "0 / −31072 EU (0%)" in the GUI.
	 */
	public static void cesu01SyncChannelsFitShort(GameTestHelper helper) {
		CesuBlockEntity be = place(helper);
		if (be == null) {
			return;
		}
		for (long charge : new long[] { 0L, Config.cesuBuffer }) {
			be.getEnergyStorage().setAmountUntracked(charge);
			CesuMenu menu = opened(helper, be);
			if (menu.getEnergy() != charge || menu.getCapacity() != Config.cesuBuffer) {
				helper.fail("sync-channel-overflow: the screen reads " + menu.getEnergy() + " / " + menu.getCapacity()
						+ " EU, the store holds " + charge + " / " + Config.cesuBuffer);
				return;
			}
		}
		helper.succeed();
	}

	/**
	 * CESU-02 — a part charge reads to the last EU: until MOD-1061 the screen knew it only in steps of 100.
	 *
	 * @implements TC-CESU-001-FUN02 — the channels describe the real buffer exactly, at a charge that is no
	 *     round number.
	 */
	public static void cesu02ScaledChannelsMatchBuffer(GameTestHelper helper) {
		CesuBlockEntity be = place(helper);
		if (be == null) {
			return;
		}
		long charge = Config.cesuBuffer * 3L / 4L + 37L;
		be.getEnergyStorage().setAmountUntracked(charge);
		int read = opened(helper, be).getEnergy();
		if (read != charge) {
			helper.fail("energy channel wrong: the screen reads " + read + " EU, the store holds " + charge);
			return;
		}
		helper.succeed();
	}

	/**
	 * CESU-03 — the discharge slot drains a powered item into the buffer.
	 *
	 * <p>The one piece of machinery the Battery Box does not have. Also pins the rate cap: a single tick
	 * may move at most the MV ceiling, so a full Energy Pack cannot teleport its whole charge in one go.
	 *
	 * @implements TC-CESU-001-FUN03 — the discharge slot drains a powered item into the buffer, capped
	 *     at the MV ceiling per tick, conserving EU.
	 */
	public static void cesu03DischargeSlotFillsBuffer(GameTestHelper helper) {
		CesuBlockEntity be = place(helper);
		if (be == null) {
			return;
		}
		be.getEnergyStorage().setAmountUntracked(0);

		ItemStack pack = new ItemStack(ModContent.ENERGY_PACK.get());
		long packCharge = ItemEnergy.capacity(pack);
		if (packCharge <= 0) {
			helper.fail("energy pack reports no capacity — test cannot prove anything");
			return;
		}
		ItemEnergy.set(pack, packCharge);
		be.setItem(CesuBlockEntity.DISCHARGE_SLOT, pack);

		long before = be.getEnergyStorage().getAmount();
		// One server tick of the block's own logic.
		be.serverTick(helper.getLevel(), be.getBlockPos(), be.getBlockState());
		long moved = be.getEnergyStorage().getAmount() - before;

		if (moved <= 0) {
			helper.fail("discharge slot moved no EU: buffer still " + be.getEnergyStorage().getAmount());
			return;
		}
		if (moved > dev.alaindustrial.core.energy.EnergyTier.MV.maxVoltage()) {
			helper.fail("discharge exceeded the MV ceiling in one tick: moved " + moved
					+ " > " + dev.alaindustrial.core.energy.EnergyTier.MV.maxVoltage());
			return;
		}
		long left = ItemEnergy.get(be.getItem(CesuBlockEntity.DISCHARGE_SLOT));
		if (left != packCharge - moved) {
			helper.fail("EU not conserved: item lost " + (packCharge - left) + " but buffer gained " + moved);
			return;
		}
		helper.succeed();
	}
}
