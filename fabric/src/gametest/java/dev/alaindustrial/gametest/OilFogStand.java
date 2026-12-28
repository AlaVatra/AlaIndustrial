package dev.alaindustrial.gametest;

import dev.alaindustrial.gametest.visual.ShotRecorder;
import dev.alaindustrial.gametest.visual.VisualWorld;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;

/**
 * The view from under the surface of crude oil, and of water beside it (MOD-1059): two open pools of the same
 * shape with lamps two and twelve blocks from the camera. The mod adds its fog to the vanilla list, which
 * Minecraft 26.4 made immutable, and a failure there costs only the fog and one log line.
 */
final class OilFogStand {

	private static final int MIN_X = 116;
	private static final int MIN_Z = 20;
	private static final int LENGTH = 15;
	private static final int TOP_Y = StandPad.BLOCK_Y + 2;

	private OilFogStand() {
	}

	static void shoot(ClientGameTestContext context, TestSingleplayerContext singleplayer) {
		TestServerContext server = singleplayer.getServer();
		StandPad.lay(singleplayer, MIN_X, MIN_Z, MIN_X + 12, MIN_Z + LENGTH + 1);
		server.runCommand("clear @p");
		pool(context, server, MIN_X, "alaindustrial:oil");
		pool(context, server, MIN_X + 6, "minecraft:water");
		look(context, server, MIN_X);
		ShotRecorder.capture("world_fog_oil");
		look(context, server, MIN_X + 6);
		ShotRecorder.capture("world_fog_water");
	}

	/** A pool three wide and three deep along z, walled with stone, a lamp near its start and one at its far end. */
	private static void pool(ClientGameTestContext context, TestServerContext server, int x, String fluid) {
		server.runCommand("fill " + x + " " + StandPad.BLOCK_Y + " " + MIN_Z + " " + (x + 4) + " " + TOP_Y + " "
				+ (MIN_Z + LENGTH) + " minecraft:white_concrete");
		server.runCommand("fill " + (x + 1) + " " + StandPad.BLOCK_Y + " " + (MIN_Z + 1) + " " + (x + 3) + " " + TOP_Y
				+ " " + (MIN_Z + LENGTH - 1) + " " + fluid);
		server.runCommand("setblock " + (x + 3) + " " + StandPad.BLOCK_Y + " " + (MIN_Z + 4) + " minecraft:glowstone");
		server.runCommand("setblock " + (x + 1) + " " + (StandPad.BLOCK_Y + 1) + " " + (MIN_Z + LENGTH - 1)
				+ " minecraft:glowstone");
		VisualWorld.awaitBlockOnClient(context, new BlockPos(x + 2, StandPad.BLOCK_Y, MIN_Z + 2), fluid);
	}

	private static void look(ClientGameTestContext context, TestServerContext server, int x) {
		server.runCommand("tp @p " + (x + 2.5) + " " + StandPad.BLOCK_Y + " " + (MIN_Z + 2.0) + " 0 0");
		context.waitTicks(20);
	}
}
