package dev.alaindustrial.gametest;

import dev.alaindustrial.client.screen.CreativeEnergySinkScreen;
import dev.alaindustrial.gametest.visual.ShotRecorder;
import dev.alaindustrial.menu.CreativeEnergySinkMenu;
import dev.alaindustrial.registry.ModContent;
import dev.alaindustrial.visual.ShotGroup;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.network.chat.Component;

/**
 * The Creative Energy Sink's tooltips in Russian (MOD-1016): the owner met one that ran across half the screen in a
 * single line, under a title that ran out of the window. The title's own frame is in the locale sweep of
 * {@link ScreensClientGameTest}; the mouse is what these two add.
 */
final class CreativeEnergySinkGuiStand {

	private static final String LOCALE = "ru_ru";

	private CreativeEnergySinkGuiStand() {
	}

	static void shoot(ClientGameTestContext context) {
		String original = context.computeOnClient(mc -> mc.getLanguageManager().getSelected());
		ScreensClientGameTest.setLocale(context, LOCALE);
		ShotRecorder.locale(LOCALE);
		shootAt(context, "limit_tip", 26, "over the limit switch: what the limit is, one tick, not the total");
		shootAt(context, "slider_tip", 75, "over the slider: drag it, the wheel moves it by 1 EU/t");
		context.setScreen(() -> null);
		ScreensClientGameTest.setLocale(context, original);
		ShotRecorder.locale(original);
	}

	/** {@code y}: the hovered row, from the window's top; the cursor stands on the window's middle. */
	private static void shootAt(ClientGameTestContext context, String state, int y, String what) {
		context.runOnClient(mc -> MenuScreens.create(ModContent.CREATIVE_ENERGY_SINK_MENU.get(), mc, 0,
				Component.translatable("block.alaindustrial.creative_energy_sink")));
		context.waitForScreen(CreativeEnergySinkScreen.class);
		double[] cursor = context.computeOnClient(mc -> {
			double scale = mc.getWindow().getGuiScale();
			int top = (mc.getWindow().getGuiScaledHeight()
					- CreativeEnergySinkMenu.IMAGE_HEIGHT) / 2;
			return new double[] {mc.getWindow().getGuiScaledWidth() / 2 * scale, (top + y) * scale};
		});
		context.getInput().setCursorPos(cursor[0], cursor[1]);
		context.waitTicks(2);
		ShotRecorder.capture("locale_" + LOCALE + "_creative_energy_sink_" + state, ShotGroup.LOCALE,
				"creative_energy_sink", ShotRecorder.rules("R-GUI-01"),
				"Creative Energy Sink with the cursor " + what + ". The tooltip is broken into lines no "
						+ "wider than the window, and the title stays inside the frame");
	}
}
