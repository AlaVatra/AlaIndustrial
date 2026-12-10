package dev.alaindustrial.compat;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.FloatArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.LongArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.permissions.PermissionProviderCheck;

/**
 * Argument types, permission checks and suggestions of the mod's commands (MOD-1059, ADR-036). Every line has a
 * twin of this class with the same signatures; only the bodies differ. A command tree names no Brigadier argument
 * type, no permission constant and no suggestion helper of its own: it asks this class.
 *
 * <p><b>This twin: Minecraft 26.4</b>, where the command tree is serialised to the client through Minecraft's own
 * wrappers. A raw Brigadier type ({@code IntegerArgumentType}, {@code StringArgumentType}, ...), a plain
 * {@code requires} predicate or a plain {@code suggests} lambda still compiles, but {@code CommandBox},
 * {@code SuggestionBox} and the commands packet throw {@code UnsupportedOperationException} on it once a world
 * loads. So the argument types come from {@code IntegerArgument},
 * {@code FloatArgument}, {@code LongArgument} and {@code StringArgument}; a permission is a
 * {@code PermissionProviderCheck} over {@code CommandPermissionLevels}; a suggestion is a server-only custom
 * suggestion ({@code SuggestionProviders.serverOnly}), which the client answers by asking the server — as the
 * lambda suggestions of the older lines did. The getters read the same parsed values the Brigadier getters read.
 */
public final class CommandArgs {

	private CommandArgs() {
	}

	/** The values a server-side suggestion offers, computed from the server and the arguments typed so far. */
	@FunctionalInterface
	public interface ServerSuggestions {
		Iterable<String> values(MinecraftServer server, CommandContext<?> ctx);
	}

	/** A node every player may run. */
	public static PermissionProviderCheck<CommandSourceStack> everyone() {
		return Commands.hasPermission(CommandPermissionLevels.LEVEL_ALL);
	}

	/** A node for operators of level 2 (game masters) and up. */
	public static PermissionProviderCheck<CommandSourceStack> gamemasters() {
		return Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS);
	}

	/** An integer argument of at least {@code min}. */
	public static ArgumentType<Integer> integer(int min) {
		return IntegerArgument.integer(min);
	}

	/** An integer argument in {@code [min, max]}. */
	public static ArgumentType<Integer> integer(int min, int max) {
		return IntegerArgument.integer(min, max);
	}

	/** A float argument in {@code [min, max]}. */
	public static ArgumentType<Float> floatArg(float min, float max) {
		return FloatArgument.floatArg(min, max);
	}

	/** A long argument of at least {@code min}. */
	public static ArgumentType<Long> longArg(long min) {
		return LongArgument.longArg(min);
	}

	/** A single word (no spaces, no quotes). */
	public static ArgumentType<String> word() {
		return StringArgument.word();
	}

	public static int getInteger(CommandContext<?> ctx, String name) {
		return IntegerArgument.getInteger(ctx, name);
	}

	public static float getFloat(CommandContext<?> ctx, String name) {
		return FloatArgument.getFloat(ctx, name);
	}

	public static long getLong(CommandContext<?> ctx, String name) {
		return LongArgument.getLong(ctx, name);
	}

	public static String getString(CommandContext<?> ctx, String name) {
		return StringArgument.getString(ctx, name);
	}

	/** Suggestions computed on the server; the client asks the server for them. */
	public static SuggestionProvider<CommandSourceStack> serverOnly(ServerSuggestions values) {
		return SuggestionProviders.serverOnly((server, ctx, builder) ->
				SuggestionContext.suggest(values.values(server, ctx), builder));
	}
}
