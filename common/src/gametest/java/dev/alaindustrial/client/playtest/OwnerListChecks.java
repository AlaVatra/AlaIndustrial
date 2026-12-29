package dev.alaindustrial.client.playtest;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** The two long points of the owner's list for this release: the garden drone and the quarry's energy. */
final class OwnerListChecks {

	private OwnerListChecks() {
	}

	/** Nine ripe potato plants bring more than nine potatoes in a minute. */
	static void drone(PlayTest t) {
		BlockPos station = t.area(7).above();
		t.fill(station.offset(-4, -1, -1), station.offset(-2, -1, 1), "minecraft:farmland[moisture=7]");
		t.fill(station.offset(-4, 0, -1), station.offset(-2, 0, 1), "minecraft:potatoes[age=7]");
		t.setBlock(station, "alaindustrial:garden_drone_station");
		t.setBlock(station.east(), "alaindustrial:creative_energy_source");
		t.command("/item replace block " + PlayTest.at(station) + " container.6 with alaindustrial:garden_drone");
		t.command("/item replace block " + PlayTest.at(station) + " container.7 with minecraft:iron_hoe");
		t.stand(new Vec3(station.getX() + 0.5, station.getY(), station.getZ() - 1.5));
		t.driver.ticks(1300);
		boolean opened = t.open(station);
		List<String> items = opened ? t.machineItems() : List.of();
		int potatoes = items.stream().filter(item -> item.startsWith("minecraft:potato x"))
				.mapToInt(item -> Integer.parseInt(item.substring(item.indexOf(" x") + 2))).sum();
		t.check("drone_harvest", potatoes > 9, potatoes + " potatoes from nine plants; the station holds " + items);
		t.shot("drone_station");
	}

	/** The quarry stand fed by a creative source in place of its cable: the controller's window after 90 seconds. */
	static void quarry(PlayTest t) {
		t.command("/ala demo quarry build");
		t.command("/ala demo quarry tp");
		t.driver.ticks(40);
		BlockPos controller = new BlockPos(-24, t.ground + 7, 4);
		t.check("quarry_stands", t.blockId(controller).equals("alaindustrial:quarry_controller"),
				"the head's corner holds " + t.blockId(controller));
		t.setBlock(new BlockPos(-25, t.ground + 1, 4), "alaindustrial:creative_energy_source");
		BlockPos ledge = controller.offset(-2, -2, 0);
		t.setBlock(ledge, "minecraft:stone");
		t.stand(Vec3.atBottomCenterOf(ledge.above()));
		t.driver.ticks(1800);
		t.check("quarry_opens", t.open(controller), "window open: " + t.screenOpen());
		t.shot("quarry_controller");
	}
}
