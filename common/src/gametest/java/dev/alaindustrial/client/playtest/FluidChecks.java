package dev.alaindustrial.client.playtest;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** The mod's fluids in a survival player's hands: poured, spread, scooped, swum in and breathed in. */
final class FluidChecks {

	private static final List<String> BUCKETS =
			List.of("oil", "diesel", "fuel_oil", "biofuel", "nutrient_solution", "honey");
	private static final int WALL = 5;

	private FluidChecks() {
	}

	/** Each fluid poured from its bucket onto a floor, left to spread, and taken back from its source. */
	static void buckets(PlayTest t) {
		BlockPos cell = t.area(0).above();
		t.command("/gamemode survival");
		for (String fluid : BUCKETS) {
			String block = "alaindustrial:" + fluid;
			t.fill(cell.offset(-WALL, 0, -WALL), cell.offset(WALL, 0, WALL), "minecraft:stone");
			t.fill(cell.offset(1 - WALL, 0, 1 - WALL), cell.offset(WALL - 1, 0, WALL - 1), "minecraft:air");
			t.setBlock(cell.north(2), "minecraft:stone");
			t.stand(new Vec3(cell.getX() + 0.5, cell.getY() + 1, cell.getZ() - 1.5));
			t.command("/clear @s");
			t.hold(block + "_bucket");
			t.useOn(Vec3.atBottomCenterOf(cell));
			t.check("pour_" + fluid, t.blockId(cell).equals(block) && t.held().equals("minecraft:bucket"),
					"the cell holds " + t.blockId(cell) + ", the hand " + t.held());
			t.driver.ticks(140);
			int wet = wet(t, cell, block);
			t.check("flow_" + fluid, wet > 1, "wet cells after 7 s: " + wet);
			t.look(Vec3.atCenterOf(cell));
			t.shot("flow_" + fluid);
			t.useOn(Vec3.atCenterOf(cell));
			t.check("scoop_" + fluid, t.held().equals(block + "_bucket"), "the hand holds " + t.held());
			boolean dry = t.await(mc -> !mc.level.getFluidState(cell).isSource(), 20);
			t.driver.ticks(200);
			t.check("drains_" + fluid, dry && wet(t, cell, block) == 0,
					"wet cells 10 s after scooping: " + wet(t, cell, block));
		}
		t.command("/gamemode creative");
	}

	private static int wet(PlayTest t, BlockPos cell, String block) {
		int wet = 0;
		for (BlockPos pos : BlockPos.betweenClosed(cell.offset(-WALL, 0, -WALL), cell.offset(WALL, 0, WALL))) {
			if (t.blockId(pos).equals(block)) {
				wet++;
			}
		}
		return wet;
	}

	/** A dive to the bottom of a pool of each fluid: the view, the swim forward and up, the breath. */
	static void dive(PlayTest t) {
		for (String fluid : List.of("minecraft:water", "alaindustrial:oil", "alaindustrial:diesel",
				"alaindustrial:honey", "alaindustrial:nutrient_solution")) {
			String name = fluid.substring(fluid.indexOf(':') + 1);
			BlockPos floor = pool(t, fluid);
			t.command("/gamemode survival");
			t.command("/effect give @s minecraft:instant_health");
			Vec3 bottom = new Vec3(floor.getX() + 0.5, floor.getY() + 1, floor.getZ() - 5.5);
			t.stand(bottom);
			t.look(bottom.add(0, 1.62, 6));
			t.driver.ticks(20);
			t.shot("dive_" + name);
			t.driver.ticks(60);
			int air = t.driver.ask(mc -> mc.player.getAirSupply());
			int full = t.driver.ask(mc -> mc.player.getMaxAirSupply());
			boolean drowns = name.equals("water") || name.equals("oil");
			t.check("breath_" + name, drowns ? air < full : air == full, "air " + air + " of " + full + " after 4 s");
			Vec3 before = position(t);
			hold(t, InputConstants.KEY_W, 20);
			Vec3 forward = position(t);
			t.check("swim_forward_" + name, forward.z - before.z > 0.1, metres(forward.z - before.z) + " in 1 s");
			t.stand(bottom);
			hold(t, InputConstants.KEY_SPACE, 40);
			Vec3 up = position(t);
			t.check("swim_up_" + name, up.y - bottom.y > 0.3, metres(up.y - bottom.y) + " in 2 s");
			if (name.equals("oil")) {
				drown(t, bottom);
			}
			t.command("/gamemode creative");
		}
		pool(t, "minecraft:lava");
		t.driver.ticks(20);
		t.shot("dive_lava");
		t.stand(Vec3.atBottomCenterOf(t.area(1).above()));
	}

	/** Staying under oil until the air is gone costs health. */
	private static void drown(PlayTest t, Vec3 bottom) {
		t.stand(bottom);
		boolean hurt = t.await(mc -> mc.player.getHealth() < mc.player.getMaxHealth(), 500);
		t.check("drowns_in_oil", hurt, "health " + t.driver.ask(mc -> mc.player.getHealth()) + ", air "
				+ t.driver.ask(mc -> mc.player.getAirSupply()));
	}

	/** Creative player at the bottom of a roofless pool 5 wide, 14 long and 4 deep; returns the floor's middle. */
	private static BlockPos pool(PlayTest t, String fluid) {
		BlockPos floor = t.area(1);
		t.fill(floor.offset(-3, 1, -7), floor.offset(3, 4, 8), "minecraft:white_concrete");
		t.fill(floor.offset(-2, 1, -6), floor.offset(2, 4, 7), fluid);
		t.setBlock(floor.offset(1, 1, -2), "minecraft:glowstone");
		t.setBlock(floor.offset(-1, 2, 7), "minecraft:glowstone");
		t.stand(new Vec3(floor.getX() + 0.5, floor.getY() + 1, floor.getZ() - 5.5));
		t.look(new Vec3(floor.getX() + 0.5, floor.getY() + 2.62, floor.getZ() + 2));
		return floor;
	}

	private static void hold(PlayTest t, int key, int ticks) {
		t.driver.key(key, true);
		t.driver.ticks(ticks);
		t.driver.key(key, false);
	}

	private static Vec3 position(PlayTest t) {
		return t.driver.ask(mc -> mc.player.position());
	}

	private static String metres(double value) {
		return String.format(Locale.ROOT, "%.2f blocks", value);
	}
}
