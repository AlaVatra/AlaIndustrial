package dev.alaindustrial.lifecycle;

import java.util.List;

/**
 * The one-off common setup calls every loader makes once (MOD-962, step 2e): each is one {@link Step} of
 * {@link #STEPS}, and each loader replays the list in a single loop instead of naming the calls by hand.
 *
 * <p><b>Contract.</b> The steps run once, in list order, on the main thread, after every registry is
 * populated and {@code ModContent.verifyAllBound()} passed, before the first level loads — Fabric: at the
 * end of {@code onInitialize}; NeoForge/Forge: inside {@code FMLCommonSetupEvent.enqueueWork}. The
 * thread matters: a step that writes a plain, unsynchronised map must not race NeoForge's parallel mod
 * setup, which is why the work is enqueued there.
 *
 * <p>Only direct calls belong here. A call bound to a loader event (a tick, a command registration, a
 * player joining) is a {@link ServerHookRoster} entry instead.
 */
public final class CommonSetup {

	/** One setup call; {@code name} is the class and method it calls, for the parity gate and the logs. */
	public record Step(String name, Runnable run) {}

	/**
	 * Empty on Minecraft 26.4: the two dispenser registrations it held (the oil bucket, MOD-238; the shielding suit,
	 * MOD-535) are data now — an item names its dispense list through {@code Item.Properties.dispensed}, and the
	 * suit's behaviour type is one entry of {@code ModDispenseBehaviors.TYPES}, replayed by every loader.
	 */
	public static final List<Step> STEPS = List.of();

	private CommonSetup() {}
}
