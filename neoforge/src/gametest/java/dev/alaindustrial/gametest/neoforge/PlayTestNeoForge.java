package dev.alaindustrial.gametest.neoforge;

import dev.alaindustrial.client.playtest.PlayTestScript;
import dev.alaindustrial.client.playtest.ThreadHands;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/** {@link PlayTestScript} on NeoForge (MOD-1059), played by {@link ThreadHands}. */
final class PlayTestNeoForge {

	private PlayTestNeoForge() {
	}

	/** Starts the script at the title screen; does nothing without {@code -Pplaytest} or on a server. */
	static void init() {
		if (!PlayTestScript.requested() || FMLEnvironment.getDist() != Dist.CLIENT) {
			return;
		}
		ThreadHands hands = new ThreadHands();
		NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> hands.clientTick());
	}
}
