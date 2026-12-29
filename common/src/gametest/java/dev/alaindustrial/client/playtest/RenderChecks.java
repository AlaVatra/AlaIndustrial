package dev.alaindustrial.client.playtest;

import com.mojang.blaze3d.platform.InputConstants;
import dev.alaindustrial.block.ReactorDoorBlock;
import dev.alaindustrial.block.TeleporterBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** The pictures of MOD-1037, each with Improved Transparency off and on. The frames are judged by eye. */
final class RenderChecks {

	private RenderChecks() {
	}

	static void bothModes(PlayTest t, java.util.function.BiConsumer<PlayTest, String> frames) {
		boolean before = t.driver.ask(mc -> mc.options.improvedTransparency().get());
		for (boolean improved : new boolean[] {false, true}) {
			t.driver.ask(mc -> {
				mc.options.improvedTransparency().set(improved);
				return null;
			});
			t.driver.ticks(20);
			frames.accept(t, improved ? "_improved" : "_classic");
		}
		t.driver.ask(mc -> {
			mc.options.improvedTransparency().set(before);
			return null;
		});
	}

	/** Two bands of three sections, one with a wall on its north side, one on its south; lime behind each wall. */
	static void escalator(PlayTest t) {
		BlockPos floor = t.area(4);
		band(t, floor.offset(-3, 0, -4), -1);
		band(t, floor.offset(-3, 0, 4), 1);
		t.command("/gamemode spectator");
		bothModes(t, (test, mode) -> {
			view(test, "escalator_wall_north" + mode, floor.offset(0, 2, 0), floor.offset(0, 3, -5));
			view(test, "escalator_wall_south" + mode, floor.offset(0, 2, 0), floor.offset(0, 3, 5));
			view(test, "escalator_wall_above" + mode, floor.offset(-3, 6, -3), floor.offset(1, 2, -5));
		});
		t.command("/gamemode creative");
	}

	private static void band(PlayTest t, BlockPos drive, int wallSide) {
		t.fill(drive.offset(-1, 1, 2 * wallSide), drive.offset(6, 6, 2 * wallSide), "minecraft:lime_concrete");
		t.fill(drive.offset(-1, 1, wallSide), drive.offset(6, 6, wallSide), "minecraft:bricks");
		t.command("/setblock " + PlayTest.at(drive) + " alaindustrial:escalator_drive[facing=east]");
		for (int i = 1; i <= 3; i++) {
			BlockPos step = drive.offset(i, i, 0);
			t.command("/setblock " + PlayTest.at(step.above())
					+ " alaindustrial:escalator_section[facing=east,half=upper] strict");
			t.setBlock(step, "alaindustrial:escalator_section[facing=east,half=lower]");
		}
		t.setBlock(drive.offset(4, 3, 0), "alaindustrial:escalator_landing[facing=east]");
		t.check("escalator_stands", t.blockId(drive.offset(3, 4, 0)).equals("alaindustrial:escalator_section"),
				"the last balustrade cell holds " + t.blockId(drive.offset(3, 4, 0)));
	}

	/** Elevator items in the player's own hand over a pool, seen with F5 from behind and from the front. */
	static void heldElevator(PlayTest t) {
		BlockPos floor = t.area(5);
		t.fill(floor.offset(-11, 0, -7), floor.offset(11, 0, 9), "minecraft:water");
		t.setBlock(floor, "minecraft:black_concrete");
		t.stand(Vec3.atBottomCenterOf(floor.above()));
		Vec3 down = Vec3.atCenterOf(floor.offset(3, 0, 1));
		Vec3 up = Vec3.atCenterOf(floor.offset(4, 5, 1));
		bothModes(t, (test, mode) -> {
			for (String item : new String[] {"elevator_station", "elevator_shaft", "elevator_winch"}) {
				test.look(down);
				test.hold("alaindustrial:" + item);
				test.driver.ticks(15);
				test.shot("held_" + item + "_first" + mode);
				test.press(InputConstants.KEY_F5);
				test.driver.ticks(10);
				test.shot("held_" + item + "_behind" + mode);
				test.press(InputConstants.KEY_F5);
				test.look(up); // the camera is in front of the face and looks back down at the water
				test.driver.ticks(15);
				test.shot("held_" + item + "_front" + mode);
				test.press(InputConstants.KEY_F5);
				test.driver.ticks(5);
			}
		});
		t.command("/clear @s");
	}

	/** The door in a casing wall with a pool behind it, opened by its button: shut, sliding, open, shut again. */
	static void reactorDoor(PlayTest t) {
		BlockPos lower = t.area(6).above();
		t.fill(lower.offset(-3, 0, 0), lower.offset(3, 3, 0), "alaindustrial:reactor_casing");
		waterWall(t, lower, 3);
		String door = "alaindustrial:reactor_door[facing=south,half=";
		t.command("/setblock " + PlayTest.at(lower.above()) + " " + door + "upper] strict");
		t.setBlock(lower, door + "lower]");
		BlockPos button = lower.offset(1, 0, -1);
		t.setBlock(button, "alaindustrial:reactor_button[face=wall,facing=north]");
		t.stand(new Vec3(lower.getX() + 0.5, lower.getY(), lower.getZ() - 2.5));
		bothModes(t, (test, mode) -> {
			Vec3 middle = Vec3.atBottomCenterOf(lower.above());
			test.look(middle);
			test.driver.ticks(10);
			test.shot("door_shut" + mode);
			test.look(Vec3.atCenterOf(button).add(0, 0, 0.45));
			test.driver.button(InputConstants.MOUSE_BUTTON_RIGHT, true);
			test.driver.ticks(1);
			test.driver.button(InputConstants.MOUSE_BUTTON_RIGHT, false);
			boolean open = test.await(mc -> mc.level.getBlockState(lower).getOptionalValue(ReactorDoorBlock.OPEN)
					.orElse(false), 20);
			test.look(middle); // three ticks of the slide's eight
			test.shot("door_sliding" + mode);
			test.driver.ticks(10);
			test.shot("door_open" + mode);
			test.check("door_opens" + mode, open, "the button " + (open ? "opened" : "did not open") + " the door");
			test.check("door_shuts" + mode, test.await(mc -> !mc.level.getBlockState(lower)
					.getOptionalValue(ReactorDoorBlock.OPEN).orElse(true), 80), "the state is " + test.block(lower));
			test.driver.ticks(15);
			test.shot("door_shut_again" + mode);
		});
	}

	/** The blocks whose glass a renderer draws, in a row before a wall of water. */
	static void glass(PlayTest t) {
		BlockPos middle = t.area(8).above();
		waterWall(t, middle, 8);
		BlockPos tank = middle.offset(-6, 0, 0);
		t.setBlock(tank, "alaindustrial:fluid_tank");
		t.stand(Vec3.atBottomCenterOf(tank.north(2)));
		t.hold("alaindustrial:diesel_bucket");
		t.useOn(Vec3.atCenterOf(tank));
		t.command("/clear @s");
		t.setBlock(middle.offset(-4, 0, 0), "alaindustrial:fluid_tank");
		t.setBlock(middle.offset(-1, 0, 0), "alaindustrial:incubator");
		t.setBlock(middle.offset(-1, 1, 0), "alaindustrial:incubator_dome");
		t.setBlock(middle.offset(2, 0, 0), "alaindustrial:energy_condenser");
		BlockPos station = middle.offset(5, 0, 0);
		t.setBlock(station, "alaindustrial:teleporter");
		t.setBlock(station.above(), "minecraft:glass");
		t.setBlock(station.above(2), "minecraft:glass");
		boolean capsule = t.await(mc -> mc.level.getBlockState(station).getOptionalValue(TeleporterBlock.FORMED)
				.orElse(false), 100);
		t.check("teleporter_capsule", capsule, "two glass blocks became the capsule: " + capsule);
		t.command("/gamemode spectator");
		bothModes(t, (test, mode) -> {
			view(test, "glass_row" + mode, middle.offset(0, 1, -7), middle.offset(0, 1, 0));
			view(test, "glass_tanks" + mode, middle.offset(-5, 0, -2), middle.offset(-5, 0, 0));
			view(test, "glass_incubator" + mode, middle.offset(-1, 0, -2), middle.offset(-1, 1, 0));
			view(test, "glass_condenser" + mode, middle.offset(2, 0, -2), middle.offset(2, 0, 0));
			view(test, "glass_teleporter" + mode, station.offset(0, 0, -3), station.above());
		});
		t.command("/gamemode creative");
	}

	/** Four blocks high, three behind {@code front}: water between invisible barriers, lime concrete behind it. */
	private static void waterWall(PlayTest t, BlockPos front, int half) {
		t.fill(front.offset(-half - 1, 0, 2), front.offset(half + 1, 3, 4), "minecraft:barrier");
		t.fill(front.offset(-half, 0, 5), front.offset(half, 3, 5), "minecraft:lime_concrete");
		t.fill(front.offset(-half, 0, 3), front.offset(half, 3, 3), "minecraft:water");
	}

	private static void view(PlayTest t, String name, BlockPos eye, BlockPos target) {
		t.stand(Vec3.atBottomCenterOf(eye));
		t.look(Vec3.atCenterOf(target));
		t.driver.ticks(10);
		t.shot(name);
	}
}
