package dev.alaindustrial.client.playtest;

import com.mojang.blaze3d.platform.InputConstants;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What the checks of {@link PlayTestScript} are written in: a player who types in the chat, looks, clicks and reads
 * the screen. Every answer comes from the client's own state, so the same checks run in singleplayer and on a
 * dedicated server. A failed check is recorded and the run goes on: one run names every problem.
 */
final class PlayTest {

	private static final Logger LOG = LoggerFactory.getLogger("alaindustrial-playtest");

	final PlayerDriver driver;
	/** Prefix of the check and frame names of the current part, for example {@code sp_}. */
	String part = "";
	/** The block layer the flat world's player stands on. */
	int ground;
	private final List<String> failures = new ArrayList<>();
	private int checks;

	PlayTest(PlayerDriver driver) {
		this.driver = driver;
	}

	void check(String name, boolean passed, String seen) {
		checks++;
		LOG.info("[PLAYTEST] {} {}{}: {}", passed ? "PASS" : "FAIL", part, name, seen);
		if (!passed) {
			failures.add(part + name + ": " + seen);
		}
	}

	void note(String text) {
		LOG.info("[PLAYTEST] NOTE {}{}", part, text);
	}

	/** Runs one group of checks; an exception fails the group and leaves the next one its chance. */
	void group(String name, Runnable body) {
		LOG.info("[PLAYTEST] GROUP {}{}", part, name);
		try {
			body.run();
		} catch (RuntimeException | AssertionError e) {
			LOG.error("[PLAYTEST] group {}{} broke off", part, name, e);
			check(name, false, "broke off: " + e);
		}
		escape();
	}

	List<String> failures() {
		return failures;
	}

	int checks() {
		return checks;
	}

	void shot(String name) {
		driver.shot(part + name);
	}

	boolean await(Predicate<Minecraft> condition, int maxTicks) {
		for (int i = 0; i < maxTicks; i++) {
			if (driver.ask(condition::test)) {
				return true;
			}
			driver.ticks(1);
		}
		return driver.ask(condition::test);
	}

	void press(int key) {
		driver.key(key, true);
		driver.ticks(1);
		driver.key(key, false);
		driver.ticks(1);
	}

	void click(int button) {
		driver.button(button, true);
		driver.ticks(1);
		driver.button(button, false);
		driver.ticks(4);
	}

	/** Closes whatever screen is open with the Escape key. */
	void escape() {
		for (int i = 0; i < 3 && driver.ask(mc -> mc.gui.screen() != null); i++) {
			press(InputConstants.KEY_ESCAPE);
			driver.ticks(3);
		}
	}

	/** Opens the chat with the slash key and types {@code line}, which starts with a slash, without sending it. */
	void type(String line) {
		escape();
		press(InputConstants.KEY_SLASH);
		if (!await(mc -> mc.gui.screen() instanceof ChatScreen, 40)) {
			throw new AssertionError("the slash key did not open the chat");
		}
		driver.text(line.substring(1));
		driver.ticks(2);
	}

	/** Types {@code line} in the chat, sends it and returns what the chat then said. */
	List<String> command(String line) {
		GuiMessage last = driver.ask(mc -> messages(mc).stream().findFirst().orElse(null));
		type(line);
		press(InputConstants.KEY_RETURN);
		if (!await(mc -> !(mc.gui.screen() instanceof ChatScreen), 40)) {
			throw new AssertionError("Enter did not send: " + line);
		}
		await(mc -> messages(mc).stream().findFirst().orElse(null) != last, 20);
		driver.ticks(3);
		return driver.ask(mc -> {
			List<String> said = new ArrayList<>();
			for (GuiMessage message : messages(mc)) {
				if (message == last) {
					break;
				}
				said.addFirst(message.content().getString());
			}
			return said;
		});
	}

	/** What the open chat offers to complete, empty when no list is shown. */
	List<String> suggestions() {
		driver.ticks(6);
		return driver.ask(mc -> {
			Object list = peek(peek(mc.gui.screen(), "commandSuggestions"), "suggestions");
			List<String> texts = new ArrayList<>();
			if (list != null) {
				for (Object entry : (List<?>) peek(list, "suggestionList")) {
					texts.add(((com.mojang.brigadier.suggestion.Suggestion) entry).getText());
				}
			}
			return texts;
		});
	}

	/** The text in the open chat's field. */
	String typed() {
		return driver.ask(mc -> ((EditBox) peek(mc.gui.screen(), "input")).getValue());
	}

	/** Puts the player at an area of its own, cleared and floored, and returns the area's middle floor block. */
	BlockPos area(int index) {
		BlockPos middle = new BlockPos(100 + index * 48, ground, 100);
		stand(new Vec3(middle.getX() + 0.5, ground + 1, middle.getZ() - 8.5));
		await(mc -> !mc.level.getBlockState(middle).isAir(), 200);
		fill(middle.offset(-12, 1, -10), middle.offset(12, 14, 10), "minecraft:air");
		fill(middle.offset(-12, 0, -10), middle.offset(12, 0, 10), "minecraft:smooth_stone");
		command("/clear @s");
		return middle;
	}

	void stand(Vec3 at) {
		command("/tp @s " + number(at.x) + " " + number(at.y) + " " + number(at.z));
		driver.ticks(4);
	}

	void fill(BlockPos from, BlockPos to, String block) {
		command("/fill " + at(from) + " " + at(to) + " " + block);
	}

	void setBlock(BlockPos pos, String block) {
		command("/setblock " + at(pos) + " " + block);
	}

	static String at(BlockPos pos) {
		return pos.getX() + " " + pos.getY() + " " + pos.getZ();
	}

	private static String number(double value) {
		return String.format(java.util.Locale.ROOT, "%.3f", value);
	}

	/** Turns the player's head to {@code target}. */
	void look(Vec3 target) {
		driver.ask(mc -> {
			Vec3 way = target.subtract(mc.player.getEyePosition());
			float yaw = (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90.0F;
			mc.player.setYRot(yaw);
			mc.player.setYHeadRot(yaw);
			mc.player.setXRot((float) -(Mth.atan2(way.y, way.horizontalDistance()) * Mth.RAD_TO_DEG));
			return null;
		});
		driver.ticks(3);
	}

	void useOn(Vec3 target) {
		look(target);
		click(InputConstants.MOUSE_BUTTON_RIGHT);
	}

	BlockState block(BlockPos pos) {
		return driver.ask(mc -> mc.level.getBlockState(pos));
	}

	String blockId(BlockPos pos) {
		return BuiltInRegistries.BLOCK.getKey(block(pos).getBlock()).toString();
	}

	/** Registry id of the item in the player's hand. */
	String held() {
		return driver.ask(mc -> BuiltInRegistries.ITEM.getKey(mc.player.getMainHandItem().getItem()).toString());
	}

	/** Puts {@code item} into the hand by command; the item's previous place is not touched. */
	void hold(String item) {
		command("/item replace entity @s weapon.mainhand with " + item);
		await(mc -> item.startsWith(
				BuiltInRegistries.ITEM.getKey(mc.player.getMainHandItem().getItem()).toString()), 20);
	}

	int carried(String item) {
		Identifier id = Identifier.parse(item);
		return driver.ask(mc -> mc.player.getInventory().countItem(BuiltInRegistries.ITEM.getValue(id)));
	}

	boolean screenOpen() {
		return driver.ask(mc -> mc.gui.screen() instanceof AbstractContainerScreen<?>);
	}

	/** Right-clicks a block and waits for its window; false when none came. */
	boolean open(BlockPos pos) {
		useOn(Vec3.atCenterOf(pos));
		boolean opened = await(mc -> mc.gui.screen() instanceof AbstractContainerScreen<?>, 30);
		driver.ticks(3);
		return opened;
	}

	/** Items of the open window outside the player's inventory, as {@code id x count}. */
	List<String> machineItems() {
		return driver.ask(mc -> {
			List<String> items = new ArrayList<>();
			for (Slot slot : ((AbstractContainerScreen<?>) mc.gui.screen()).getMenu().slots) {
				if (slot.container != mc.player.getInventory() && slot.hasItem()) {
					items.add(BuiltInRegistries.ITEM.getKey(slot.getItem().getItem())
							+ " x" + slot.getItem().getCount());
				}
			}
			return items;
		});
	}

	/** Moves the cursor over the first slot that {@code wanted} accepts; false when there is none. */
	boolean hover(Predicate<Slot> wanted) {
		double[] at = driver.ask(mc -> {
			AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) mc.gui.screen();
			for (Slot slot : screen.getMenu().slots) {
				if (slot.isActive() && wanted.test(slot)) {
					double scaleX = (double) mc.getWindow().getScreenWidth() / mc.getWindow().getGuiScaledWidth();
					double scaleY = (double) mc.getWindow().getScreenHeight() / mc.getWindow().getGuiScaledHeight();
					return new double[] {((int) peek(screen, "leftPos") + slot.x + 8) * scaleX,
							((int) peek(screen, "topPos") + slot.y + 8) * scaleY};
				}
			}
			return null;
		});
		if (at == null) {
			return false;
		}
		driver.cursor(at[0], at[1]);
		driver.ticks(3);
		return true;
	}

	/** Shift-clicks the first slot that {@code wanted} accepts. */
	boolean shiftClick(Predicate<Slot> wanted) {
		if (!hover(wanted)) {
			return false;
		}
		driver.key(InputConstants.KEY_LSHIFT, true);
		click(InputConstants.MOUSE_BUTTON_LEFT);
		driver.key(InputConstants.KEY_LSHIFT, false);
		driver.ticks(4);
		return true;
	}

	@SuppressWarnings("unchecked")
	private static List<GuiMessage> messages(Minecraft mc) {
		return (List<GuiMessage>) peek(mc.gui.hud.getChat(), "allMessages");
	}

	/** A private field of a vanilla client object: the game runs unobfuscated in development on both loaders. */
	static Object peek(Object owner, String name) {
		for (Class<?> type = owner.getClass(); type != null; type = type.getSuperclass()) {
			try {
				Field field = type.getDeclaredField(name);
				field.setAccessible(true);
				return field.get(owner);
			} catch (NoSuchFieldException e) {
				continue;
			} catch (IllegalAccessException e) {
				throw new AssertionError(name, e);
			}
		}
		throw new AssertionError(owner.getClass() + " has no field " + name);
	}
}
