package dev.alaindustrial.gametest.forge;

import dev.alaindustrial.client.playtest.PlayTestScript;
import dev.alaindustrial.client.playtest.ThreadHands;
import net.minecraftforge.event.TickEvent;

/** {@link PlayTestScript} on Forge (MOD-1059), played by {@link ThreadHands}. */
final class PlayTestForge {

	private PlayTestForge() {
	}

	/** Starts the script at the title screen; does nothing without {@code -Pplaytest}. The caller is on a client. */
	static void install() {
		if (!PlayTestScript.requested()) {
			return;
		}
		ThreadHands hands = new ThreadHands();
		TickEvent.ClientTickEvent.Post.BUS.addListener(event -> hands.clientTick());
	}
}
