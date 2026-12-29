package dev.alaindustrial.client.playtest;

import dev.alaindustrial.Industrialization;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.phys.Vec3;

/** Pipes set with the wrench, a cable feeding a machine, and the window of every machine, all by right click. */
final class MachineChecks {

	/** The width of an item pipe line between two chests, in pipes. */
	private static final int PIPES = 4;

	private MachineChecks() {
	}

	static void itemPipe(PlayTest t) {
		BlockPos from = t.area(2).offset(-3, 1, 0);
		BlockPos to = line(t, from, "alaindustrial:iron_chest", "alaindustrial:item_pipe");
		t.command("/item replace block " + PlayTest.at(from) + " container.0 with minecraft:iron_ingot 16");
		wrench(t, from, to);
		t.shot("item_pipe");
		t.driver.ticks(240);
		t.command("/clear @s");
		boolean opened = t.open(to);
		List<String> arrived = opened ? t.machineItems() : List.of();
		t.check("item_pipe_moves", arrived.equals(List.of("minecraft:iron_ingot x16")),
				"the far chest shows " + arrived);
		t.shot("item_pipe_far_chest");
		t.escape();
	}

	/** Three buckets of oil poured into one tank by hand, one bucket drawn from the tank at the other end. */
	static void fluidPipe(PlayTest t) {
		BlockPos from = t.area(2).offset(-3, 1, 0);
		BlockPos to = line(t, from, "alaindustrial:fluid_tank", "alaindustrial:fluid_pipe");
		t.command("/gamemode survival");
		stepTo(t, from);
		for (int i = 0; i < 3; i++) {
			t.hold("alaindustrial:oil_bucket");
			t.useOn(Vec3.atCenterOf(from));
			t.check("tank_takes_bucket_" + (i + 1), t.held().equals("minecraft:bucket"), "the hand holds " + t.held());
		}
		wrench(t, from, to);
		t.driver.ticks(200);
		t.shot("fluid_pipe");
		stepTo(t, to);
		t.hold("minecraft:bucket");
		t.useOn(Vec3.atCenterOf(to));
		t.check("fluid_pipe_moves", t.held().equals("alaindustrial:oil_bucket"),
				"drawn from the far tank: " + t.held());
		t.command("/gamemode creative");
	}

	/** Creative source, four copper cables, macerator: fed by shift-click, it grinds and gives the dust back. */
	static void cable(PlayTest t) {
		BlockPos source = t.area(2).offset(-3, 1, 0);
		BlockPos machine = line(t, source, "alaindustrial:creative_energy_source", "alaindustrial:copper_cable");
		t.setBlock(machine, "alaindustrial:macerator");
		t.command("/gamemode survival");
		t.command("/give @s minecraft:raw_iron 3");
		stepTo(t, machine);
		t.check("macerator_opens", t.open(machine), "window open: " + t.screenOpen());
		boolean fed = t.shiftClick(slot -> slot.getItem().is(Items.RAW_IRON));
		t.check("shift_click_in", fed && t.carried("minecraft:raw_iron") == 0
				&& t.machineItems().stream().anyMatch(item -> item.startsWith("minecraft:raw_iron")),
				"raw iron left in the inventory: " + t.carried("minecraft:raw_iron") + ", machine " + t.machineItems());
		t.driver.ticks(60);
		t.shot("macerator_working");
		List<String> products = t.machineItems();
		for (int i = 0; i < 60 && products.stream().anyMatch(item -> item.startsWith("minecraft:raw_iron")); i++) {
			t.driver.ticks(20);
			products = t.machineItems();
		}
		boolean done = !products.isEmpty()
				&& products.stream().noneMatch(item -> item.startsWith("minecraft:raw_iron"));
		t.check("cable_runs_machine", done, "after the run the machine holds " + products);
		t.hover(slot -> slot.hasItem() && ofMachine(slot));
		t.shot("macerator_done");
		t.shiftClick(slot -> slot.hasItem() && ofMachine(slot));
		t.check("shift_click_out", t.machineItems().size() < products.size(),
				"left in the machine: " + t.machineItems());
		t.escape();
		t.command("/gamemode creative");
	}

	/** Every block of the mod whose block entity has a window: placed, right-clicked, photographed, closed. */
	static void everyWindow(PlayTest t) {
		BlockPos pos = t.area(3).above();
		List<String> windows = t.driver.ask(mc -> {
			List<String> ids = new ArrayList<>();
			for (Block block : BuiltInRegistries.BLOCK) {
				var id = BuiltInRegistries.BLOCK.getKey(block);
				if (id.getNamespace().equals(Industrialization.MOD_ID) && block instanceof EntityBlock holder
						&& holder.newBlockEntity(pos, block.defaultBlockState()) instanceof MenuProvider) {
					ids.add(id.toString());
				}
			}
			return ids;
		});
		t.stand(new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() - 1.5));
		List<String> closed = new ArrayList<>();
		for (String id : windows) {
			t.setBlock(pos, "minecraft:air");
			t.setBlock(pos, id);
			if (t.open(pos)) {
				t.hover(MachineChecks::ofMachine);
				t.shot("window_" + id.substring(id.indexOf(':') + 1));
			} else {
				closed.add(id);
			}
			t.escape();
		}
		t.setBlock(pos, "minecraft:air");
		t.note("blocks without a window when they stand alone: " + closed);
		t.check("windows_open", windows.size() - closed.size() >= 60,
				(windows.size() - closed.size()) + " of " + windows.size() + " opened");
	}

	private static boolean ofMachine(Slot slot) {
		return !(slot.container instanceof Inventory);
	}

	/** Lays {@code end}, {@link #PIPES} of {@code pipe} and another {@code end} eastwards; returns the far end. */
	private static BlockPos line(PlayTest t, BlockPos from, String end, String pipe) {
		BlockPos to = from.east(PIPES + 1);
		t.setBlock(from, end);
		t.setBlock(to, end);
		for (int i = 1; i <= PIPES; i++) {
			t.setBlock(from.east(i), pipe);
		}
		return to;
	}

	/** One wrench click makes the first pipe take, two make the last one give. */
	private static void wrench(PlayTest t, BlockPos from, BlockPos to) {
		stepTo(t, from.east());
		t.hold("alaindustrial:wrench");
		t.useOn(Vec3.atCenterOf(from.east()).add(-0.3, 0, 0));
		stepTo(t, to.west());
		t.useOn(Vec3.atCenterOf(to.west()).add(0.3, 0, 0));
		t.useOn(Vec3.atCenterOf(to.west()).add(0.3, 0, 0));
	}

	private static void stepTo(PlayTest t, BlockPos pos) {
		t.stand(new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() - 1.5));
	}
}
