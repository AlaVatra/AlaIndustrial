package dev.alaindustrial.client.playtest;

import java.util.Set;

/**
 * The manual checks of MOD-1059 and MOD-1037, done by an unattended player at a real client.
 *
 * <p>Off unless {@code -Pplaytest=<parts>} is passed: {@code :fabric:runClientGameTest} then runs this alone, and
 * {@code :neoforge:runClient} hands the client to it and closes the game at the end. The parts are {@code cheats},
 * {@code nocheats}, {@code render}, {@code windows}, {@code owner}, {@code journal} (singleplayer), {@code server} and
 * {@code journalserver}; {@code all} runs every one but the last two. Every check is a
 * {@code [PLAYTEST] PASS|FAIL} line of the log, every frame a PNG in the run directory's {@code screenshots}. Most
 * frames prove nothing by themselves: somebody has to look.
 */
public final class PlayTestScript {

	/** The system property both loaders' run configurations set from {@code -Pplaytest}. */
	public static final String PROPERTY = "alaindustrial.playtest";

	/** The dedicated server the {@code server} part joins, {@code host:port}, from {@code -PplaytestServer}. */
	static final String SERVER_PROPERTY = "alaindustrial.playtest.server";

	private PlayTestScript() {
	}

	public static boolean requested() {
		return System.getProperty(PROPERTY) != null;
	}

	/** Runs the requested parts; the answer is what failed, one line a check. */
	public static java.util.List<String> run(PlayerDriver driver) {
		Set<String> parts = Set.of(System.getProperty(PROPERTY).split("[+]"));
		boolean all = parts.contains("all");
		PlayTest t = new PlayTest(driver);
		if (all || parts.contains("nocheats")) {
			world(t, "nocheats_", false, () -> t.group("commands", () -> CommandChecks.refused(t)));
		}
		if (all || parts.contains("cheats")) {
			world(t, "sp_", true, () -> play(t));
		}
		if (all || parts.contains("render")) {
			world(t, "render_", true, () -> {
				t.group("escalator", () -> RenderChecks.escalator(t));
				t.group("elevator", () -> RenderChecks.heldElevator(t));
				t.group("door", () -> RenderChecks.reactorDoor(t));
				t.group("glass", () -> RenderChecks.glass(t));
			});
		}
		if (all || parts.contains("windows")) {
			world(t, "gui_", true, () -> t.group("windows", () -> MachineChecks.everyWindow(t)));
		}
		if (all || parts.contains("owner")) {
			world(t, "owner_", true, () -> {
				t.group("drone", () -> OwnerListChecks.drone(t));
				t.group("quarry", () -> OwnerListChecks.quarry(t));
			});
		}
		if (all || parts.contains("journal")) {
			world(t, "journal_", true, () -> JournalChecks.play(t));
		}
		if (parts.contains("server")) {
			server(t);
		}
		if (parts.contains("journalserver")) {
			journalServer(t);
		}
		org.slf4j.LoggerFactory.getLogger("alaindustrial-playtest").info("[PLAYTEST] DONE {} checks, {} failed {}",
				t.checks(), t.failures().size(), t.failures());
		return t.failures();
	}

	/** The commands, then the fluids and the lines: what a player with rights does by hand. */
	private static void play(PlayTest t) {
		t.group("commands", () -> CommandChecks.allowed(t));
		t.group("buckets", () -> FluidChecks.buckets(t));
		t.group("dive", () -> FluidChecks.dive(t));
		t.group("item_pipe", () -> MachineChecks.itemPipe(t));
		t.group("fluid_pipe", () -> MachineChecks.fluidPipe(t));
		t.group("cable", () -> MachineChecks.cable(t));
		t.group("demo", () -> CommandChecks.demo(t));
	}

	/**
	 * Joined without rights, then made an operator in the same session: the line {@code OP-NEEDED <name>} asks
	 * whoever holds the server's console for {@code op <name>}. The server runs on its own, with a flat world.
	 */
	private static void server(PlayTest t) {
		t.driver.joinServer();
		arrive(t);
		t.part = "server_player_";
		t.group("commands", () -> CommandChecks.refused(t));
		t.note("OP-NEEDED " + t.driver.ask(mc -> mc.getUser().getName()));
		boolean operator = offered(t, "config");
		t.part = "server_op_";
		t.check("operator_rights_arrive", operator, "the chat offers /ala config: " + operator);
		calm(t);
		play(t);
		t.driver.leave();
	}

	/** The journal on a dedicated server, whose player is new to it; the rights are only for {@code /give}. */
	private static void journalServer(PlayTest t) {
		t.driver.joinServer();
		arrive(t);
		t.part = "journal_server_";
		t.note("OP-NEEDED " + t.driver.ask(mc -> mc.getUser().getName()));
		t.check("operator_rights_arrive", offered(t, "config"), "the chat offers /ala config");
		calm(t);
		JournalChecks.play(t);
		t.driver.leave();
	}

	/** Noon for good and no mobs, by typed commands: a night frame or a slime would spoil the run. */
	private static void calm(PlayTest t) {
		t.command("/gamerule advance_time false");
		t.command("/gamerule advance_weather false");
		t.command("/time set noon");
		t.command("/difficulty peaceful");
		t.command("/gamemode creative");
	}

	/** Retypes the command until the chat offers {@code branch}; gives up after about two minutes. */
	private static boolean offered(PlayTest t, String branch) {
		for (int i = 0; i < 60; i++) {
			t.type("/ala ");
			boolean there = t.suggestions().contains(branch);
			t.escape();
			if (there) {
				return true;
			}
			t.driver.ticks(30);
		}
		return false;
	}

	private static void world(PlayTest t, String part, boolean cheats, Runnable body) {
		t.driver.enterNewWorld(cheats);
		arrive(t);
		t.part = part;
		if (cheats) {
			calm(t);
		}
		body.run();
		t.driver.leave();
	}

	static void arrive(PlayTest t) {
		if (!t.await(mc -> mc.player != null && mc.level != null && mc.gui.screen() == null && mc.gui.overlay() == null
				&& mc.player.onGround(), 2400)) {
			t.shot("never_in_the_world");
			throw new AssertionError("the player never stood in the world, the game shows "
					+ t.driver.ask(mc -> String.valueOf(mc.gui.screen())));
		}
		t.driver.ticks(40);
		t.ground = t.driver.ask(mc -> mc.player.getOnPos().getY());
		t.driver.ask(mc -> {
			mc.options.pauseOnLostFocus = false;
			mc.options.guiScale().set(2);
			return null;
		});
	}
}
