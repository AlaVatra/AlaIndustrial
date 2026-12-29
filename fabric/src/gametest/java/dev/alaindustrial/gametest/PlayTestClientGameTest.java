package dev.alaindustrial.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import dev.alaindustrial.client.playtest.PlayTestScript;
import dev.alaindustrial.client.playtest.PlayerDriver;
import java.util.List;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState.SelectedGameMode;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;

/**
 * {@link PlayTestScript} on Fabric (MOD-1059): the hands are the client gametest API. Does nothing
 * without {@code -Pplaytest}.
 */
@SuppressWarnings("UnstableApiUsage")
public class PlayTestClientGameTest implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!PlayTestScript.requested()) {
			return;
		}
		context.runOnClient(mc -> mc.getWindow().setWindowed(1280, 720));
		List<String> failures = PlayTestScript.run(new ApiHands(context));
		if (!failures.isEmpty()) {
			throw new AssertionError("[PLAYTEST] " + failures.size() + " checks failed: " + failures);
		}
	}

	private static final class ApiHands implements PlayerDriver {
		private final ClientGameTestContext context;
		private TestSingleplayerContext world;
		private boolean shift;

		ApiHands(ClientGameTestContext context) {
			this.context = context;
		}

		@Override
		public void ticks(int count) {
			context.waitTicks(count);
		}

		@Override
		public <T> T ask(Function<Minecraft, T> body) {
			return context.computeOnClient(body::apply);
		}

		@Override
		public void key(int key, boolean down) {
			if (key == InputConstants.KEY_LSHIFT) {
				shift = down;
			}
			if (down) {
				context.getInput().holdKey(key);
			} else {
				context.getInput().releaseKey(key);
			}
		}

		@Override
		public void button(int button, boolean down) {
			if (shift) {
				context.runOnClient(mc -> withShift(mc, button, down));
			} else if (down) {
				context.getInput().holdMouse(button);
			} else {
				context.getInput().releaseMouse(button);
			}
		}

		/** The API's own click never carries modifiers, so a held Shift would be a plain click to a window. */
		private static void withShift(Minecraft mc, int button, boolean down) {
			try {
				var onButton = MouseHandler.class.getDeclaredMethod("onButton", long.class,
						MouseButtonInfo.class, int.class);
				onButton.setAccessible(true);
				onButton.invoke(mc.mouseHandler, mc.getWindow().handle(),
						new MouseButtonInfo(button, InputConstants.MOD_SHIFT),
						down ? InputConstants.PRESS : InputConstants.RELEASE);
			} catch (ReflectiveOperationException e) {
				throw new AssertionError("MouseHandler.onButton", e);
			}
		}

		@Override
		public void text(String characters) {
			context.getInput().typeChars(characters);
		}

		@Override
		public void cursor(double x, double y) {
			context.getInput().setCursorPos(x, y);
		}

		@Override
		public void shot(String name) {
			context.takeScreenshot(name);
		}

		@Override
		public void enterNewWorld(boolean cheats) {
			world = context.worldBuilder().setUseConsistentSettings(true).adjustSettings(settings -> {
				settings.setGameMode(cheats ? SelectedGameMode.CREATIVE : SelectedGameMode.SURVIVAL);
				settings.setAllowCommands(cheats);
			}).create();
		}

		@Override
		public void rejoin() {
			if (world == null) {
				leave();
				joinServer();
				return;
			}
			TestWorldSave save = world.getWorldSave();
			world.close();
			world = save.open();
		}

		@Override
		public void leave() {
			if (world != null) {
				world.close();
				world = null;
			}
			context.runOnClient(mc -> {
				if (mc.level != null) {
					mc.disconnectFromWorld(Component.empty());
					mc.gui.setScreen(new TitleScreen()); // a server is left for the server list
				}
			});
		}
	}
}
