package dev.alaindustrial.gametest;

import dev.alaindustrial.block.entity.ElevatorWinchBlockEntity;
import dev.alaindustrial.block.entity.MonitorCoreBlockEntity;
import dev.alaindustrial.block.entity.QuarryControllerBlockEntity;
import dev.alaindustrial.menu.ElevatorPanelMenu;
import dev.alaindustrial.menu.MonitorCoreMenu;
import dev.alaindustrial.menu.QuarryControllerMenu;
import dev.alaindustrial.menu.WideContainerData;
import dev.alaindustrial.registry.ModContent;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.level.block.Blocks;

/**
 * Loader-neutral gametests of numbers above 32 767 on a screen (MOD-1061). A player on Fabric saw the quarry's
 * 40 000 EU as −25 536: the packet of a menu's data slot carries 16 bits. Every value here goes from the server
 * menu to the client menu through {@link MenuWire}, which cuts it the same way.
 */
public final class MenuWideChannelScenarios {

	/** This class's world gametests for every loader (ADR-038); nested so reading them does not initialise it. */
	public static final class Roster {
		public static final List<RosterEntry> ENTRIES = List.of(
				RosterEntry.of(MenuWideChannelScenarios::quarryScreenReadsEveryCharge,
						"mod1061_quarry_screen_reads_every_charge").ticks(20),
				RosterEntry.of(MenuWideChannelScenarios::otherPanelsReadTheirCharge,
						"mod1061_other_panels_read_their_charge").ticks(20),
				RosterEntry.of(MenuWideChannelScenarios::aChannelCrossesTheWireInAnyOrder,
						"mod1061_channel_crosses_the_wire").ticks(20));

		private Roster() {}
	}

	private MenuWideChannelScenarios() {}

	private static final BlockPos CELL = new BlockPos(1, 2, 1);

	/** Around every edge of 16 bits, signed and unsigned, and well past it. */
	private static final int[] CHARGES = {0, 1, 32_767, 32_768, 40_000, 65_535, 65_536, 98_304, 1_000_000,
			Integer.MAX_VALUE};

	/**
	 * @implements MOD-1061-FUN01 — the quarry's screen reads the stored EU and the capacity as they are, with the
	 *     default buffer and with one raised in the config far past 65 535.
	 */
	public static void quarryScreenReadsEveryCharge(GameTestHelper helper) {
		Inventory inventory = AlaGameTestHelper.mockPlayerInLevel(helper).getInventory();
		for (int capacity : new int[] {32_768, 40_000, 65_536, 1_000_000, Integer.MAX_VALUE}) {
			try (ConfigOverrides config = ConfigOverrides.sync()) {
				config.set("quarryBuffer", capacity);
				helper.setBlock(CELL, ModContent.QUARRY_CONTROLLER.get());
				QuarryControllerBlockEntity quarry = helper.getBlockEntity(CELL, QuarryControllerBlockEntity.class);
				for (int charge : CHARGES) {
					if (charge > capacity) {
						continue;
					}
					quarry.getEnergyStorage().setAmountUntracked(charge);
					QuarryControllerMenu client = new QuarryControllerMenu(1, inventory);
					MenuWire.open(quarry.createMenu(1, inventory, inventory.player), client);
					helper.assertTrue(client.getEnergy() == charge && client.getCapacity() == capacity,
							"the quarry holds " + charge + " / " + capacity + " EU, its screen reads "
									+ client.getEnergy() + " / " + client.getCapacity());
				}
				helper.setBlock(CELL, Blocks.AIR);
			}
		}
		helper.succeed();
	}

	/**
	 * The two panels with energy whose menus are not {@code MachineMenu}s: each hands its slots over itself.
	 *
	 * @implements MOD-1061-FUN02 — the elevator panel reads a winch charge above 32 767 as it is, and the monitor
	 *     core's screen its full buffer.
	 */
	public static void otherPanelsReadTheirCharge(GameTestHelper helper) {
		Inventory inventory = AlaGameTestHelper.mockPlayerInLevel(helper).getInventory();
		try (ConfigOverrides config = ConfigOverrides.sync()) {
			config.set("elevatorBuffer", 1_000_000);
			helper.setBlock(CELL, ModContent.ELEVATOR_WINCH.get());
			ElevatorWinchBlockEntity winch = helper.getBlockEntity(CELL, ElevatorWinchBlockEntity.class);
			for (int charge : CHARGES) {
				if (charge > 1_000_000) {
					continue;
				}
				winch.getEnergyStorage().setAmountUntracked(charge);
				ElevatorPanelMenu client = new ElevatorPanelMenu(1, inventory);
				MenuWire.open(new ElevatorPanelMenu(1, inventory, winch, winch.getBlockPos().getY(),
						winch.getBlockPos()), client);
				helper.assertTrue(client.energy() == charge,
						"the winch holds " + charge + " EU, its panel reads " + client.energy());
			}
		}
		helper.setBlock(CELL, ModContent.MONITOR_CORE.get());
		MonitorCoreBlockEntity core = helper.getBlockEntity(CELL, MonitorCoreBlockEntity.class);
		int full = Math.toIntExact(core.getEnergyStorage().getCapacity());
		core.getEnergyStorage().setAmountUntracked(full);
		MonitorCoreMenu client = new MonitorCoreMenu(1, inventory);
		MenuWire.open(core.createMenu(1, inventory, inventory.player), client);
		helper.assertTrue(client.getEnergy() == full && client.getCapacity() == full,
				"the monitor core holds " + full + " EU, its screen reads " + client.getEnergy() + " / "
						+ client.getCapacity());
		helper.succeed();
	}

	/**
	 * @implements MOD-1061-FUN03 — a channel holds any 32-bit number, a negative one too (the quarry sends the
	 *     coordinates of a broken frame cell), arrives over another value whichever half lands first, and leaves
	 *     its neighbours alone.
	 */
	public static void aChannelCrossesTheWireInAnyOrder(GameTestHelper helper) {
		for (int value : new int[] {0, 1, -1, 32_767, 32_768, 65_535, 65_536, -32_768, -32_769, -40_000, -65_536,
				Integer.MAX_VALUE, Integer.MIN_VALUE}) {
			for (boolean highFirst : new boolean[] {false, true}) {
				SimpleContainerData server = new SimpleContainerData(3);
				server.set(0, 12_345);
				server.set(1, value);
				SimpleContainerData client = new SimpleContainerData(3);
				client.set(1, 98_765);
				WideContainerData from = new WideContainerData(server);
				WideContainerData to = new WideContainerData(client);
				int slots = from.getCount();
				for (int i = 0; i < slots; i++) {
					int slot = highFirst ? slots - 1 - i : i;
					to.set(slot, (short) from.get(slot));
				}
				helper.assertTrue(client.get(0) == 12_345 && client.get(1) == value && client.get(2) == 0,
						"channels 12345, " + value + ", 0 arrived as " + client.get(0) + ", " + client.get(1) + ", "
								+ client.get(2) + (highFirst ? " (high halves first)" : ""));
			}
		}
		helper.succeed();
	}
}
