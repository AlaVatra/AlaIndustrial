package dev.alaindustrial.client.playtest;

import com.mojang.blaze3d.platform.InputConstants;
import dev.alaindustrial.BuildInfo;
import java.util.List;
import net.minecraft.core.BlockPos;

/** The {@code /ala} command as a player meets it: typed in the chat, completed with Tab, allowed or refused. */
final class CommandChecks {

	private static final List<String> FOR_EVERYONE = List.of("guide", "net", "status", "version");
	private static final List<String> FOR_OPERATORS = List.of("config", "demo", "fly", "profile", "wear");

	private CommandChecks() {
	}

	/** An operator, or the owner of a world with cheats. */
	static void allowed(PlayTest t) {
		t.type("/ala ");
		List<String> all = t.suggestions();
		t.check("suggest_all", all.containsAll(FOR_EVERYONE) && all.containsAll(FOR_OPERATORS), "/ala offers " + all);
		t.shot("suggest_all");
		completion(t);
		answers(t, "/ala status", "Ala");
		answers(t, "/ala net", "");
		answers(t, "/ala config reload", "Reloaded config/alaindustrial.json");
		answers(t, "/ala profile set 500", "Set mod XP to 500");
		answers(t, "/ala profile show", "500");
		answers(t, "/ala fly 2.5", "x2.5");
		t.check("fly_reached_client", t.driver.ask(
				mc -> Math.abs(mc.player.getAbilities().getFlyingSpeed() - 0.125F) < 1e-4),
				"client flying speed " + t.driver.ask(mc -> mc.player.getAbilities().getFlyingSpeed()));
		answers(t, "/ala fly 1", "vanilla");
		int books = t.carried("alaindustrial:guide_book");
		answers(t, "/ala guide", "");
		t.check("guide_given", t.carried("alaindustrial:guide_book") == books + 1,
				books + " guide books before, " + t.carried("alaindustrial:guide_book") + " after");
		t.type("/ala profile set -1");
		t.driver.ticks(6);
		t.shot("bad_argument");
		t.escape();
		answers(t, "/ala profile set -1", "must not be less than 0");
		answers(t, "/ala demo tp nowhere", "Unknown zone 'nowhere'");
	}

	/** Tab narrows by the typed prefix, completes the word, and the completed line runs. */
	private static void completion(PlayTest t) {
		t.escape();
		t.type("/ala ver");
		List<String> narrowed = t.suggestions();
		t.check("suggest_prefix", narrowed.equals(List.of("version")), "/ala ver offers " + narrowed);
		t.press(InputConstants.KEY_TAB);
		t.check("tab_completes", t.typed().equals("/ala version"), "Tab turned the line into '" + t.typed() + "'");
		t.escape();
		answers(t, "/ala version", BuildInfo.version());
		t.type("/ala demo tp ");
		List<String> zones = t.suggestions();
		t.check("suggest_argument", zones.contains("fluids") && zones.contains("reactor"),
				"/ala demo tp offers " + zones);
		t.shot("suggest_zones");
		t.escape();
	}

	/** Builds the demo stand and jumps to one of its zones, both by typed commands. */
	static void demo(PlayTest t) {
		answers(t, "/ala demo build", "Demo stand built at");
		BlockPos before = t.driver.ask(mc -> mc.player.blockPosition());
		t.command("/ala demo tp fluids");
		t.driver.ticks(60);
		BlockPos after = t.driver.ask(mc -> mc.player.blockPosition());
		t.check("demo_tp", !after.equals(before), "from " + before.toShortString() + " to " + after.toShortString());
		t.shot("demo_fluids");
	}

	/** A player without rights: the public branches work, the operator's are neither offered nor run. */
	static void refused(PlayTest t) {
		t.type("/ala ");
		List<String> all = t.suggestions();
		t.check("suggest_public_only", all.containsAll(FOR_EVERYONE)
				&& FOR_OPERATORS.stream().noneMatch(all::contains), "/ala offers " + all);
		t.shot("suggest_public_only");
		t.escape();
		answers(t, "/ala version", BuildInfo.version());
		answers(t, "/ala status", "Ala");
		int books = t.carried("alaindustrial:guide_book");
		answers(t, "/ala guide", "");
		t.check("guide_given", t.carried("alaindustrial:guide_book") == books + 1,
				books + " guide books before, " + t.carried("alaindustrial:guide_book") + " after");
		for (String line : List.of("/ala config reload", "/ala profile set 500", "/ala demo build", "/ala fly 2")) {
			answers(t, line, "Incorrect argument for command");
		}
		t.shot("refused");
	}

	private static void answers(PlayTest t, String line, String expected) {
		List<String> said = t.command(line);
		String whole = String.join(" | ", said).replace('\n', ' ');
		t.check("run " + line, !said.isEmpty() && whole.contains(expected), "chat: " + whole);
	}
}
