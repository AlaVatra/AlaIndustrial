package dev.alaindustrial.gametest;

import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.context.ContextChain;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.alaindustrial.registry.ModContent;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.permissions.PermissionSet;

/**
 * The whole {@code /ala} tree on the running server's own command box (MOD-1059): Minecraft 26.4 replaced the
 * dispatcher and the argument types, so a branch that registers can still fail to parse its argument or ask for
 * the wrong permission. {@code TownTestCommandScenarios} runs two branches on a dispatcher of its own; here every
 * branch goes the way a typed command does.
 *
 * <p>Commands that would change the shared test world for the other scenarios ({@code demo}, {@code config reload},
 * {@code town}) are only parsed, never run.
 */
public final class AlaCommandTreeScenarios {

	/** This class's world gametests for both loaders (ADR-038); nested so reading them does not initialise it. */
	public static final class Roster {
		public static final List<RosterEntry> ENTRIES = List.of(
				RosterEntry.of(AlaCommandTreeScenarios::operatorParsesEveryBranch, "ala_command_operator_parses_all"),
				RosterEntry.of(AlaCommandTreeScenarios::playerIsRefusedOperatorBranches,
						"ala_command_player_refused_operator_branches"),
				RosterEntry.of(AlaCommandTreeScenarios::commandsRunAndReportSuccess, "ala_command_branches_run"));

		private Roster() {}
	}

	private AlaCommandTreeScenarios() {}

	/** Open to every player. */
	private static final List<String> PUBLIC = List.of("ala version", "ala status", "ala net", "ala guide");

	/** For operators only; every argument type of the tree (integer, float, long, word) is here at least once. */
	private static final List<String> OPERATOR = List.of("ala config reload", "ala profile show",
			"ala profile set 100", "ala recipes conflicts", "ala demo build", "ala demo clear", "ala demo tp overview",
			"ala demo energy build", "ala demo quarry build", "ala fly", "ala fly 2.5", "ala wear 50",
			"ala worker spawn", "ala worker spawn force", "ala worker xp 1 5000000000", "ala town supplies");

	/** @implements MOD-1059-CMD01 — an operator's every {@code /ala} branch parses, arguments included */
	public static void operatorParsesEveryBranch(GameTestHelper helper) {
		CommandSourceStack operator = source(AlaGameTestHelper.survivalPlayer(helper),
				LevelBasedPermissionSet.GAMEMASTER);
		List<String> broken = new ArrayList<>();
		for (String command : PUBLIC) {
			collectIf(!parses(operator, command), command, broken);
		}
		for (String command : OPERATOR) {
			collectIf(!parses(operator, command), command, broken);
		}
		helper.assertTrue(broken.isEmpty(), "an operator cannot run: " + broken);
		// Control: the check can tell a bad argument from a good one.
		helper.assertTrue(!parses(operator, "ala wear 101") && !parses(operator, "ala profile set ten"),
				"an argument out of range or of the wrong type was accepted");
		helper.succeed();
	}

	/** @implements MOD-1059-CMD02 — without operator rights the public branches parse and the operator ones do not */
	public static void playerIsRefusedOperatorBranches(GameTestHelper helper) {
		CommandSourceStack player = source(AlaGameTestHelper.survivalPlayer(helper), PermissionSet.NO_PERMISSIONS);
		List<String> wrong = new ArrayList<>();
		for (String command : PUBLIC) {
			collectIf(!parses(player, command), command + " (refused)", wrong);
		}
		for (String command : OPERATOR) {
			collectIf(parses(player, command), command + " (allowed)", wrong);
		}
		helper.assertTrue(wrong.isEmpty(), "wrong permission for a player without operator rights: " + wrong);
		helper.succeed();
	}

	/** @implements MOD-1059-CMD03 — the branches run and report success, and the guide lands in the inventory */
	public static void commandsRunAndReportSuccess(GameTestHelper helper) {
		ServerPlayer player = AlaGameTestHelper.survivalPlayer(helper);
		player.getInventory().clearContent();
		List<String> failed = new ArrayList<>();
		for (String command : List.of("ala version", "ala status", "ala net", "ala guide", "ala profile show",
				"ala profile set 100", "ala recipes conflicts", "ala fly 2.5")) {
			collectIf(!runs(helper, player, command), command, failed);
		}
		helper.assertTrue(failed.isEmpty(), "no success reported by: " + failed);
		helper.assertTrue(player.getInventory().countItem(ModContent.GUIDE_BOOK.get()) == 1,
				"/ala guide must put one guide book into the inventory");
		float speed = player.getAbilities().getFlyingSpeed();
		helper.assertTrue(Math.abs(speed - 0.05F * 2.5F) < 1.0E-4F, "/ala fly 2.5 set the speed to " + speed);
		// Control: a command that has nothing to act on reports a failure, so success above means something.
		helper.assertTrue(!runs(helper, player, "ala demo tp no_such_zone"), "an unknown demo zone reported success");
		helper.succeed();
	}

	private static void collectIf(boolean wrong, String what, List<String> into) {
		if (wrong) {
			into.add(what);
		}
	}

	private static CommandSourceStack source(ServerPlayer player, PermissionSet permissions) {
		return player.createCommandSourceStack().withPermission(permissions).withSuppressedOutput();
	}

	private static boolean parses(CommandSourceStack source, String command) {
		ParseResults<CommandSourceStack> parsed =
				source.getServer().getCommands().getDispatcher().parse(command, source);
		try {
			Commands.validateParseResults(parsed);
			return ContextChain.tryFlatten(parsed.getContext().build(command)).isPresent();
		} catch (CommandSyntaxException refused) {
			return false;
		}
	}

	/** Runs the command as a typed one and returns whether its result callback said success. */
	private static boolean runs(GameTestHelper helper, ServerPlayer player, String command) {
		boolean[] success = {false};
		CommandSourceStack source = source(player, LevelBasedPermissionSet.GAMEMASTER)
				.withCallback((ok, result) -> success[0] = ok && result > 0);
		helper.getLevel().getServer().getCommands().performPrefixedCommand(source, command);
		return success[0];
	}
}
