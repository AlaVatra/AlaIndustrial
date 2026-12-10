package dev.alaindustrial.client;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import dev.alaindustrial.client.render.NetworkOverlayRenderer;

/**
 * Fabric adapter for the loader-neutral Network Analyzer highlight (MOD-016, MOD-033): registers the
 * world-render hook and delegates everything — topology, geometry, animation — to the common
 * {@link NetworkOverlayRenderer}.
 *
 * <p>The seam is genuinely Fabric-only: {@link LevelRenderEvents#COLLECT_SUBMITS} for the render-time
 * {@code SubmitNodeCollector} (NeoForge exposes the same collector through {@code SubmitCustomGeometryEvent}).
 * Fabric API for 26.4 split the old after-translucent-features context: that event now hands over the live render
 * pass, and the collector moved to this one, fired while the level's features are submitted. The payloads that feed the overlays arrive through the
 * shared {@code ClientPayloadManifest}, replayed by {@code IndustrializationClient} (MOD-706).
 */
public final class NetworkVisualizationClient {
	private NetworkVisualizationClient() {
	}

	public static void init() {
		LevelRenderEvents.COLLECT_SUBMITS.register(NetworkVisualizationClient::render);
	}

	private static void render(LevelSubmitContext context) {
		for (ClientContentManifest.WorldOverlay overlay : ClientContentManifest.WORLD_OVERLAYS) {
			overlay.submitFrame(context.submitNodeCollector(),
					context.levelState().cameraRenderState);
		}
	}
}
