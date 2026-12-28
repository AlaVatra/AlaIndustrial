package dev.alaindustrial.gametest;

import static dev.alaindustrial.gametest.VisualStandSupport.differingPixels;
import static dev.alaindustrial.gametest.VisualStandSupport.differingPixelsInBand;
import static dev.alaindustrial.gametest.VisualStandSupport.explainWithDiff;

import dev.alaindustrial.compat.L3Chunks;
import dev.alaindustrial.gametest.visual.ShotRecorder;
import java.nio.file.Path;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Water behind the glass of an elevator item drawn with the world (MOD-1037).
 *
 * <p>An item in a hand seen from outside, in an item frame or on the ground is drawn before the translucent terrain,
 * and vanilla's translucent item pipeline writes depth: behind the station's tinted panes the lake had no water.
 * The player's own first-person hand is drawn after the world, so it never shows this, unless a mod draws the
 * player's body in first person.
 *
 * <p>The gate looks at a pool through the station's side panes and compares the middle of the frame, all of it glass,
 * with the same view of the drained pool. The item is an {@code item_display}: it holds still, and it takes the same
 * item model and the same render types as a hand does. The basin is black concrete, so that the light the water takes
 * from its floor cannot pass for the water (see {@link TeleporterCapsuleStand}).
 *
 * <p><b>Its own negative control.</b> The first-person look of the item keeps the tinted glass, so an
 * {@code item_display} in that context is the item as it was before the fix. With Improved Transparency off the stand
 * demands that it hides the water: if it does not, the gate has stopped measuring what it claims to.
 */
final class HeldElevatorStand {

	private static final Logger LOG = LoggerFactory.getLogger("alaindustrial-gametest");

	private static final int MIN_X = 96;
	private static final int MIN_Z = 20;
	private static final int MAX_X = 110;
	private static final int MAX_Z = 32;
	private static final int EYE_Z = 26;
	/** The camera looks east and down over the item at the pool. */
	private static final double EYE_X = MIN_X + 1.5;
	private static final double EYE_Y = StandPad.BLOCK_Y + 4;
	private static final double EYE_HEIGHT = 1.62;
	private static final int PITCH = 40;
	/** The item's middle lies on the line of sight, 1.5 blocks ahead of the eye. */
	private static final String ITEM_POS = (EYE_X + 1.5) + " " + (EYE_Y - 1.26) + " " + (EYE_Z + 0.5);
	private static final String POOL = " " + (MIN_X + 3) + " " + StandPad.FLOOR_Y + " " + (MIN_Z + 2) + " "
			+ (MAX_X - 1) + " " + StandPad.FLOOR_Y + " " + (MAX_Z - 2) + " ";
	/** Half the gated square, as a part of the frame's height: a cone the two side panes cover whole. */
	private static final double HALF_GATE = 0.1;

	/** The item as it is drawn with the world; 1.8 blocks a cell. */
	private static final String WORLD_LOOK = "item_display:\"fixed\",transformation:{left_rotation:[0f,0f,0f,1f],"
			+ "right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:[4f,4f,4f]}";
	/** The same size and turn from the first-person look: its own 45 degrees taken back, its scale made up for. */
	private static final String TINTED_LOOK = "item_display:\"firstperson_righthand\",transformation:{"
			+ "left_rotation:[0f,-0.38268343f,0f,0.9238795f],right_rotation:[0f,0f,0f,1f],translation:[0f,-0.25f,0f],"
			+ "scale:[6f,6f,6f]}";

	private HeldElevatorStand() {
	}

	static void shoot(ClientGameTestContext context, TestSingleplayerContext singleplayer) {
		TestServerContext server = singleplayer.getServer();
		StandPad.lay(singleplayer, MIN_X, MIN_Z, MAX_X, MAX_Z);
		server.runCommand("fill " + MIN_X + " " + (StandPad.FLOOR_Y - 1) + " " + MIN_Z + " " + MAX_X + " "
				+ StandPad.FLOOR_Y + " " + MAX_Z + " minecraft:black_concrete");
		server.runCommand("clear @p");
		boolean before = context.computeOnClient(mc -> mc.options.improvedTransparency().get());
		for (boolean improved : new boolean[] {false, true}) {
			context.runOnClient(mc -> mc.options.improvedTransparency().set(improved));
			String mode = improved ? "improved" : "classic";
			int seen = waterThrough(context, singleplayer, WORLD_LOOK, mode + "_world");
			if (seen < required(context)) {
				throw new AssertionError("[HELD ELEVATOR] " + mode + ": through the station item's glass a pool with "
						+ "water and the same pool drained differ in only " + seen + " px (required "
						+ required(context) + ") - the glass hides the water behind it. An item drawn with the world "
						+ "must not wear translucent glass: check the model items/elevator_station.json picks");
			}
			int tinted = waterThrough(context, singleplayer, TINTED_LOOK, mode + "_tinted");
			LOG.info("[HELD ELEVATOR] {}: water seen through the item: world look {} px, tinted look {} px, "
					+ "required {}", mode, seen, tinted, required(context));
			if (!improved && tinted >= required(context)) {
				throw new AssertionError("[HELD ELEVATOR] the control failed: the tinted glass no longer hides the "
						+ "water (" + tinted + " px differ), so this gate would pass on the defect it guards");
			}
			shootThirdPerson(context, singleplayer, mode);
		}
		context.runOnClient(mc -> mc.options.improvedTransparency().set(before));
		server.runCommand("fill" + POOL + "minecraft:air");
		server.runCommand("gamemode creative @p");
		context.waitTicks(3);
	}

	/** The pixels of the gated square the pool's water changes, seen through the item in this look. */
	private static int waterThrough(ClientGameTestContext context, TestSingleplayerContext singleplayer, String look,
			String shot) {
		TestServerContext server = singleplayer.getServer();
		String name = "held_elevator_station_" + shot;
		server.runCommand("gamemode spectator @p");
		server.runCommand("tp @p " + EYE_X + " " + (EYE_Y - EYE_HEIGHT) + " " + (EYE_Z + 0.5) + " -90 " + PITCH);
		server.runCommand("fill" + POOL + "minecraft:water");
		Path bare = capture(context, singleplayer, name + "_none");
		server.runCommand("summon minecraft:item_display " + ITEM_POS
				+ " {item:{id:\"alaindustrial:elevator_station\"}," + look + "}");
		Path water = capture(context, singleplayer, name + "_water");
		server.runCommand("fill" + POOL + "minecraft:air");
		Path drained = capture(context, singleplayer, name + "_drained");
		server.runCommand("kill @e[type=minecraft:item_display]");
		// Without the item in view the square would show the bare pool and pass on nothing.
		int drawn = differingPixels(bare, water);
		if (drawn < 2000) {
			throw new AssertionError("[HELD ELEVATOR] " + name + ": the item changes only " + drawn
					+ " px of the frame, it is not being drawn. " + explainWithDiff(bare, water));
		}
		int[] window = context.computeOnClient(mc -> new int[] {mc.getWindow().getGuiScaledWidth(),
				mc.getWindow().getGuiScaledHeight()});
		int half = (int) (window[1] * HALF_GATE);
		return differingPixelsInBand(water, drained, new int[] {0, 0, window[0], window[0]},
				window[0] / 2 - half, window[0] / 2 + half, window[1] / 2 - half, 2 * half);
	}

	/** Half of the gated square, in screen pixels. */
	private static int required(ClientGameTestContext context) {
		return context.computeOnClient(mc -> {
			int half = (int) (mc.getWindow().getGuiScaledHeight() * HALF_GATE * mc.getWindow().getGuiScale());
			return 2 * half * half;
		});
	}

	/** A picture for review: the station in the player's own hand, seen from behind over the pool. */
	private static void shootThirdPerson(ClientGameTestContext context, TestSingleplayerContext singleplayer,
			String mode) {
		TestServerContext server = singleplayer.getServer();
		server.runCommand("fill" + POOL + "minecraft:water");
		server.runCommand("gamemode creative @p");
		server.runCommand("item replace entity @p weapon.mainhand with alaindustrial:elevator_station");
		server.runCommand("tp @p " + (MIN_X + 2.5) + " " + StandPad.BLOCK_Y + " " + (EYE_Z + 0.5) + " -90 35");
		context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
		capture(context, singleplayer, "held_elevator_station_" + mode + "_third_person");
		context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
		capture(context, singleplayer, "held_elevator_station_" + mode + "_first_person");
		server.runCommand("clear @p");
	}

	private static Path capture(ClientGameTestContext context, TestSingleplayerContext singleplayer, String name) {
		context.waitTicks(5);
		L3Chunks.waitRender(singleplayer);
		context.waitTicks(10);
		return ShotRecorder.capture(name);
	}
}
