package dev.alaindustrial.client.playtest;

import com.mojang.blaze3d.platform.InputConstants;
import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.BackupConfirmScreen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState.SelectedGameMode;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The player's hands on a loader without a client gametest API (MOD-1059): a script thread waits on the real client's
 * ticks and hands key, character and mouse events to the vanilla handlers, the place the window library's own events
 * arrive. What it does not cover: the window library itself, and dragging, which vanilla drops while the window has no
 * focus. The game goes on running freely between two steps.
 */
public final class ThreadHands implements PlayerDriver {

	private static final Logger LOG = LoggerFactory.getLogger("alaindustrial-playtest");

	private final AtomicBoolean started = new AtomicBoolean();
	private final AtomicLong tick = new AtomicLong();
	private int modifiers;

	/** The loader calls this once at the end of every client tick; the script starts at the first title screen. */
	public void clientTick() {
		Minecraft mc = Minecraft.getInstance();
		tick.incrementAndGet();
		if (mc.gui.screen() instanceof TitleScreen && mc.gui.overlay() == null && started.compareAndSet(false, true)) {
			Thread script = new Thread(() -> {
				try {
					PlayTestScript.run(this);
				} catch (RuntimeException | AssertionError e) {
					LOG.error("[PLAYTEST] ABORTED", e);
				}
				mc.execute(mc::stop);
			}, "ala-playtest");
			script.setDaemon(true);
			script.start();
		}
	}

	@Override
	public void ticks(int count) {
		long until = tick.get() + count;
		while (tick.get() < until) {
			try {
				Thread.sleep(5);
			} catch (InterruptedException e) {
				throw new IllegalStateException(e);
			}
		}
	}

	@Override
	public <T> T ask(Function<Minecraft, T> body) {
		Minecraft mc = Minecraft.getInstance();
		CompletableFuture<T> answer = new CompletableFuture<>();
		mc.execute(() -> {
			try {
				answer.complete(body.apply(mc));
			} catch (RuntimeException | Error e) {
				answer.completeExceptionally(e);
			}
		});
		return answer.orTimeout(2, TimeUnit.MINUTES).join();
	}

	@Override
	public void key(int key, boolean down) {
		if (key == InputConstants.KEY_LSHIFT) {
			modifiers = down ? InputConstants.MOD_SHIFT : 0;
		}
		ask(mc -> {
			mc.keyboardHandler.keyPress(mc.getWindow().handle(),
					down ? InputConstants.PRESS : InputConstants.RELEASE,
					new KeyEvent(key, 0, modifiers, false));
			return null;
		});
	}

	@Override
	public void button(int button, boolean down) {
		ask(mc -> {
			mc.mouseHandler.onButton(mc.getWindow().handle(), new MouseButtonInfo(button, modifiers),
					down ? InputConstants.PRESS : InputConstants.RELEASE);
			return null;
		});
	}

	@Override
	public void text(String characters) {
		ask(mc -> {
			characters.codePoints().forEach(c ->
					mc.keyboardHandler.charTyped(mc.getWindow().handle(), new CharacterEvent(c)));
			return null;
		});
	}

	@Override
	public void cursor(double x, double y) {
		for (int i = 0; i < 2; i++) { // the first move after a grab is dropped
			ask(mc -> {
				mc.mouseHandler.onMove(mc.getWindow().handle(), x, y, 0, 0);
				return null;
			});
		}
	}

	@Override
	public void shot(String name) {
		CompletableFuture<Component> saved = new CompletableFuture<>();
		ask(mc -> {
			Screenshot.grab(mc.gameDirectory, name + ".png", mc.gameRenderer.mainRenderTarget(), 1,
					saved::complete);
			return null;
		});
		saved.orTimeout(1, TimeUnit.MINUTES).join();
	}

	@Override
	public void enterNewWorld(boolean cheats) {
		ask(mc -> {
			CreateWorldScreen.openFresh(mc, () -> mc.gui.setScreen(new TitleScreen()));
			return null;
		});
		waitFor(mc -> mc.gui.screen() instanceof CreateWorldScreen);
		ask(mc -> {
			CreateWorldScreen screen = (CreateWorldScreen) mc.gui.screen();
			WorldCreationUiState settings = screen.getUiState();
			settings.setName("playtest " + (cheats ? "cheats" : "nocheats"));
			settings.setGameMode(cheats ? SelectedGameMode.CREATIVE : SelectedGameMode.SURVIVAL);
			settings.setAllowCommands(cheats);
			settings.setWorldType(settings.getNormalPresetList().stream()
					.filter(type -> type.preset() != null && type.preset().is(WorldPresets.FLAT))
					.findFirst().orElseThrow());
			return null;
		});
		ticks(5);
		ask(mc -> {
			try {
				var create = CreateWorldScreen.class.getDeclaredMethod("onCreate");
				create.setAccessible(true);
				create.invoke(mc.gui.screen());
				if (mc.gui.screen() instanceof ConfirmScreen question) { // Forge asks about experimental settings
					var answer = ConfirmScreen.class.getDeclaredField("callback");
					answer.setAccessible(true);
					((BooleanConsumer) answer.get(question)).accept(true);
				}
			} catch (ReflectiveOperationException e) {
				throw new IllegalStateException(e);
			}
			return null;
		});
	}

	@Override
	public void rejoin() {
		String world = ask(mc -> mc.getSingleplayerServer() == null ? null : mc.getSingleplayerServer()
				.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString());
		leave();
		if (world == null) {
			joinServer();
			return;
		}
		ask(mc -> {
			mc.createWorldOpenFlows().openWorld(world, () -> mc.gui.setScreen(new TitleScreen()));
			return null;
		});
		waitFor(mc -> mc.level != null || mc.gui.screen() instanceof BackupConfirmScreen);
		ask(mc -> {
			if (mc.gui.screen() instanceof BackupConfirmScreen question) {
				joinWithoutBackup(question);
			}
			return null;
		});
	}

	/** Forge offers a backup first: the test world's extra registries count as experimental settings there. */
	private static void joinWithoutBackup(BackupConfirmScreen question) {
		try {
			var answer = BackupConfirmScreen.class.getDeclaredField("onProceed");
			answer.setAccessible(true);
			((BackupConfirmScreen.Listener) answer.get(question)).proceed(false, false);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	@Override
	public void leave() {
		ask(mc -> {
			mc.disconnectFromWorld(Component.empty());
			return null;
		});
		waitFor(mc -> mc.level == null && mc.getSingleplayerServer() == null);
		ask(mc -> {
			mc.gui.setScreen(new TitleScreen());
			return null;
		});
		ticks(20);
	}

	private void waitFor(Function<Minecraft, Boolean> condition) {
		for (int i = 0; i < 1200; i++) {
			if (ask(condition)) {
				return;
			}
			ticks(1);
		}
		throw new AssertionError("waited a minute in vain");
	}
}
