package dev.alaindustrial.client.playtest;

import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/**
 * The hands of an unattended player at a real client (MOD-1059): keys, mouse, waiting and screenshots.
 *
 * <p>Everything else is loader-neutral ({@link PlayTestScript}). Fabric implements it over the client gametest API,
 * NeoForge, which has no such API, over a script thread that feeds the vanilla key and mouse handlers. Key and button
 * numbers are the {@code InputConstants} values of the line.
 */
public interface PlayerDriver {

	/** Blocks the script for {@code count} client ticks. */
	void ticks(int count);

	/** Runs {@code body} on the client thread and returns its answer. */
	<T> T ask(Function<Minecraft, T> body);

	void key(int key, boolean down);

	void button(int button, boolean down);

	/** Types characters into the focused field. */
	void text(String characters);

	/** Moves the cursor, in window coordinates. */
	void cursor(double x, double y);

	void shot(String name);

	/** Creates a flat singleplayer world and enters it; {@code cheats} is the "Allow Commands" switch. */
	void enterNewWorld(boolean cheats);

	/** Joins the dedicated server named by {@link PlayTestScript#SERVER_PROPERTY}. */
	default void joinServer() {
		String address = System.getProperty(PlayTestScript.SERVER_PROPERTY);
		ask(mc -> {
			ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(address),
					new ServerData("playtest", address, ServerData.Type.OTHER), false, null);
			return null;
		});
	}

	/** Leaves the world or the server and comes back to the same one, as a player who relogs does. */
	void rejoin();

	/** Leaves the world or the server for the title screen. */
	void leave();
}
