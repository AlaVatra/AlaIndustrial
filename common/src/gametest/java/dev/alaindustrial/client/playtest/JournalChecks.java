package dev.alaindustrial.client.playtest;

import com.mojang.blaze3d.platform.InputConstants;
import dev.alaindustrial.client.blueprint.BlueprintScreen;
import dev.alaindustrial.client.dashboard.DashboardScreen;
import dev.alaindustrial.client.guide.GuideBookScreen;
import dev.alaindustrial.client.journal.JournalToast;
import dev.alaindustrial.journal.JournalChapter;
import dev.alaindustrial.journal.JournalClientCache;
import dev.alaindustrial.journal.JournalItem;
import dev.alaindustrial.journal.JournalManifest;
import dev.alaindustrial.journal.JournalState;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.phys.Vec3;

/**
 * The first two chapters of the Engineer's Journal played in survival (MOD-1050, MOD-1051, MOD-1053). Raw materials
 * come from {@code /give}; what the journal asks for is crafted at a table, placed and used by hand.
 */
final class JournalChecks {

	private static final JournalChapter RECORD = JournalManifest.RECORD;
	private static final JournalChapter CURRENT = JournalManifest.FIRST_CURRENT;
	/** Longer than the time after a join in which an arriving state is not news. */
	private static final int QUIET_TICKS = 200;
	private static final String REWARD = "alaindustrial:electronic_circuit";

	private JournalChecks() {
	}

	/** The whole story; the world has just been entered, or the server joined with rights. */
	static void play(PlayTest t) {
		t.command("/gamerule keep_inventory true");
		t.command("/gamemode survival");
		t.group("newcomer", () -> newcomer(t));
		t.group("chapter_0", () -> byHand(t));
		t.group("chapter_1", () -> firstCurrent(t));
		t.group("card", () -> card(t));
		t.group("quiet", () -> travelAndDeath(t));
		t.group("relog", () -> relog(t));
	}

	/** A fresh player: the book is credited by the join, nothing pops up, and the "Next" line leads to the journal. */
	private static void newcomer(PlayTest t) {
		t.check("starts_with_the_book", closed(t).equals(List.of("guide_book")), "closed items: " + closed(t));
		t.check("join_is_silent", loudest(t, QUIET_TICKS) == 0, "no toast after the join");
		profile(t);
		t.shot("newcomer_profile");
		clickNextLine(t);
		String item = dashboard(t, one -> one.onJournal() ? one.journal().item().id() : "the profile");
		t.check("next_line_opens_the_journal", item.equals("copper_cable"), "the line led to " + item);
		t.shot("newcomer_journal");
		t.escape();
	}

	/** Chapter 0: each item closes when its thing is made, not before, and the chapter pays nothing. */
	private static void byHand(PlayTest t) {
		BlockPos table = t.area(4).above();
		t.setBlock(table, "minecraft:crafting_table");
		step(t, table);
		give(t, "minecraft:stick 8", "minecraft:oak_button 1");
		makes(t, table, "wooden_gear", List.of(" S ", "SBS", " S "),
				Map.of('S', "minecraft:stick", 'B', "minecraft:oak_button"));
		give(t, "minecraft:iron_ingot 4");
		craft(t, table, List.of("III", " I ", " S "), Map.of('I', "minecraft:iron_ingot", 'S', "minecraft:stick"));
		t.check("hammer", t.carried("alaindustrial:forge_hammer") == 1, "forge hammers carried");
		give(t, "minecraft:iron_ingot 8");
		boolean before = isClosed(t, RECORD, "first_plate");
		plates(t, table);
		t.check("closes_first_plate", !before && awaitClosed(t, RECORD, "first_plate"),
				"plates carried: " + t.carried("alaindustrial:iron_plate"));
		makes(t, table, "machine_casing", List.of("PPP", "P P", "PPP"), Map.of('P', "alaindustrial:iron_plate"));
		give(t, "minecraft:copper_ingot 3");
		t.check("no_toast_before_the_milestone", toasts(t) == 0, "toasts: " + toasts(t));
		makes(t, table, "copper_cable", List.of("CCC"), Map.of('C', "minecraft:copper_ingot"));
		t.check("chapter_0_closes", chapterClosed(t, RECORD), "closed items: " + closed(t));
		t.check("chapter_0_toast", t.await(mc -> count(mc) == 1, 40), "toasts: " + toasts(t));
		t.check("chapter_0_pays_nothing", t.carried(REWARD) == 0, "circuits: " + t.carried(REWARD));
		t.shot("chapter_0_toast");
	}

	/** Chapter 1: a water mill, a cable and a block breaker made and built by hand, then a wrench. */
	private static void firstCurrent(PlayTest t) {
		t.check("first_toast_leaves", t.await(mc -> count(mc) == 0, 600), "toasts: " + toasts(t));
		BlockPos table = t.area(5).offset(6, 1, 0);
		t.setBlock(table, "minecraft:crafting_table");
		step(t, table);
		give(t, "minecraft:stick 12", "minecraft:oak_button 3", "minecraft:copper_ingot 11", "minecraft:redstone 2",
				"minecraft:oak_planks 12", "minecraft:stone_pickaxe 1", "alaindustrial:battery 2",
				"alaindustrial:water_mill_wheel 1", "alaindustrial:wrench 1", "minecraft:water_bucket 1");
		for (int i = 0; i < 3; i++) {
			craft(t, table, List.of(" S ", "SBS", " S "), Map.of('S', "minecraft:stick", 'B', "minecraft:oak_button"));
			craft(t, table, List.of("CCC"), Map.of('C', "minecraft:copper_ingot"));
		}
		String gear = "alaindustrial:wooden_gear";
		String cable = "alaindustrial:copper_cable";
		String plank = "minecraft:oak_planks";
		craft(t, table, List.of("PUP", "CGC", "PUP"),
				Map.of('P', plank, 'U', "minecraft:copper_ingot", 'C', cable, 'G', gear));
		craft(t, table, List.of("PBP", "CRC", "PBP"),
				Map.of('P', plank, 'B', "alaindustrial:battery", 'C', cable, 'R', "minecraft:redstone"));
		craft(t, table, List.of("PCP", "GKG", "PRP"), Map.of('P', plank, 'C', cable, 'G', gear,
				'K', "minecraft:stone_pickaxe", 'R', "minecraft:redstone"));
		t.check("machines_made", t.carried("alaindustrial:water_mill") == 1
				&& t.carried("alaindustrial:battery_box") == 1 && t.carried("alaindustrial:block_breaker") == 1,
				"mill, box, breaker and " + t.carried(cable) + " cables");
		build(t, table.west(6));
	}

	private static void build(PlayTest t, BlockPos mill) {
		BlockPos pit = mill.north().below();
		t.fill(pit.west(), pit.east(), "minecraft:air");
		place(t, "alaindustrial:battery_box", mill.offset(4, 0, 4), 2, 0);
		t.check("closes_battery_box", awaitClosed(t, CURRENT, "battery_box"), t.blockId(mill.offset(4, 0, 4)));
		place(t, "alaindustrial:water_mill", mill, 0, -2);
		t.check("mill_opens", t.open(mill), "window open: " + t.screenOpen());
		t.shiftClick(slot -> id(slot).equals("alaindustrial:water_mill_wheel"));
		t.escape();
		t.check("mill_alone_is_not_power", !isClosed(t, CURRENT, "free_power"), "no water yet");
		select(t, "minecraft:water_bucket");
		t.useOn(Vec3.atBottomCenterOf(pit.west()));
		t.check("closes_free_power", awaitClosed(t, CURRENT, "free_power"), "water: " + t.blockId(pit));
		t.shot("water_mill");
		place(t, "alaindustrial:block_breaker", mill.south(3), 2, 0);
		t.check("breaker_alone_is_not_enough", !isClosed(t, CURRENT, "first_machine"), "no cable yet");
		place(t, "alaindustrial:copper_cable", mill.south(1), 2, 0);
		place(t, "alaindustrial:copper_cable", mill.south(2), 2, 0);
		t.check("closes_first_machine", awaitClosed(t, CURRENT, "first_machine"), "closed items: " + closed(t));
		t.check("chapter_1_closes", chapterClosed(t, CURRENT), "closed items: " + closed(t));
		t.check("chapter_1_toast", t.await(mc -> count(mc) == 1, 40), "toasts: " + toasts(t));
		t.check("chapter_1_pays_once", t.carried(REWARD) == 1,
				"circuits: " + t.carried(REWARD));
		t.check("toast_keeps_to_its_slots", t.driver.ask(JournalChecks::inItsSlots), "no other toast is drawn over it");
		t.shot("chapter_1_toast");
		select(t, "alaindustrial:wrench");
		t.driver.key(InputConstants.KEY_LSHIFT, true);
		t.driver.ticks(10); // the eyes come down first, a cable is thin
		t.look(Vec3.atCenterOf(mill.south(2)));
		t.click(InputConstants.MOUSE_BUTTON_RIGHT);
		t.driver.key(InputConstants.KEY_LSHIFT, false);
		t.check("closes_wrench", awaitClosed(t, CURRENT, "wrench"), "left there: " + t.blockId(mill.south(2)));
		t.check("still_paid_once", t.carried(REWARD) == 1, "circuits: " + t.carried(REWARD));
	}

	/** Key K, a chapter, a card, the guide book and back, the blueprint and back. */
	private static void card(PlayTest t) {
		profile(t);
		clickNextLine(t);
		clickAt(t, dashboard(t, one -> one.journal().centreOf(CURRENT)));
		JournalItem box = item(CURRENT, "battery_box");
		clickAt(t, dashboard(t, one -> one.journal().centreOf(box)));
		t.check("card_opens", onCard(t, box), "the journal shows " + where(t));
		t.shot("card");
		link(t, "gui.alaindustrial.journal.guide", GuideBookScreen.class, "guide", box);
		link(t, "blueprint.alaindustrial.guide_button", BlueprintScreen.class, "blueprint", box);
		t.escape();
	}

	private static void link(PlayTest t, String button, Class<? extends Screen> target, String name, JournalItem from) {
		press(t, Component.translatable(button));
		boolean opened = t.await(mc -> target.isInstance(mc.gui.screen()), 40);
		t.check(name + "_opens", opened, "the button opened " + screenName(t));
		t.driver.ticks(5);
		t.shot(name);
		t.press(InputConstants.KEY_ESCAPE);
		t.driver.ticks(3);
		t.check(name + "_returns", onCard(t, from), "Esc returned to " + where(t));
	}

	/** Another dimension and a death both hand the client a new player: neither is news. */
	private static void travelAndDeath(PlayTest t) {
		t.await(mc -> count(mc) == 0, 600);
		List<String> before = closed(t);
		t.command("/execute in minecraft:the_nether run tp @s 0 128 0"); // on the bedrock roof
		t.check("nether_is_silent", loudest(t, QUIET_TICKS) == 0 && closed(t).equals(before),
				"in the Nether closed items: " + closed(t));
		t.command("/kill @s");
		boolean died = t.await(mc -> mc.gui.screen() instanceof DeathScreen, 100);
		t.driver.ticks(40);
		press(t, Component.translatable("deathScreen.respawn"));
		boolean back = t.await(mc -> mc.player != null && mc.player.isAlive() && mc.gui.screen() == null, 200);
		t.check("death_is_silent", died && back && loudest(t, QUIET_TICKS) == 0 && closed(t).equals(before),
				"died " + died + ", back " + back + ", closed items: " + closed(t));
		t.check("death_pays_nothing", t.carried(REWARD) == 1, "circuits: " + t.carried(REWARD));
	}

	private static void relog(PlayTest t) {
		List<String> before = closed(t);
		t.driver.rejoin();
		PlayTestScript.arrive(t);
		int loudest = loudest(t, QUIET_TICKS);
		t.check("relog_keeps_the_journal", closed(t).equals(before), "closed items: " + closed(t));
		t.check("relog_is_silent", loudest == 0, "toasts after the relog: " + loudest);
		t.check("relog_pays_nothing", t.carried(REWARD) == 1, "circuits: " + t.carried(REWARD));
		profile(t);
		t.shot("after_relog");
		t.escape();
	}

	// --- The journal ---------------------------------------------------------------------------------

	private static JournalItem item(JournalChapter chapter, String id) {
		return chapter.items().stream().filter(one -> one.id().equals(id)).findFirst().orElseThrow();
	}

	private static boolean isClosed(PlayTest t, JournalChapter chapter, String id) {
		return t.driver.ask(mc -> JournalClientCache.current().isClosed(item(chapter, id)));
	}

	private static boolean awaitClosed(PlayTest t, JournalChapter chapter, String id) {
		return t.await(mc -> JournalClientCache.current().isClosed(item(chapter, id)), 400);
	}

	private static boolean chapterClosed(PlayTest t, JournalChapter chapter) {
		return t.driver.ask(mc -> JournalClientCache.current().isClosed(chapter));
	}

	private static List<String> closed(PlayTest t) {
		return t.driver.ask(mc -> {
			JournalState state = JournalClientCache.current();
			List<String> ids = new ArrayList<>();
			JournalManifest.CHAPTERS.forEach(chapter -> chapter.items().stream().filter(state::isClosed)
					.forEach(one -> ids.add(one.id())));
			return ids;
		});
	}

	/** Chapter toasts on the screen or waiting for room there. */
	private static int count(Minecraft mc) {
		int shown = 0;
		for (Object instance : (Collection<?>) PlayTest.peek(mc.gui.toastManager(), "visibleToasts")) {
			shown += PlayTest.peek(instance, "toast") instanceof JournalToast ? 1 : 0;
		}
		for (Object toast : (Collection<?>) PlayTest.peek(mc.gui.toastManager(), "queued")) {
			shown += toast instanceof JournalToast ? 1 : 0;
		}
		return shown;
	}

	/** Whether every chapter toast on the screen lies within the 32-pixel slots the game reserved for it. */
	private static boolean inItsSlots(Minecraft mc) {
		for (Object instance : (Collection<?>) PlayTest.peek(mc.gui.toastManager(), "visibleToasts")) {
			if (PlayTest.peek(instance, "toast") instanceof JournalToast toast) {
				int first = (int) PlayTest.peek(instance, "firstSlotIndex");
				int top = first * Toast.SLOT_HEIGHT;
				int bottom = top + toast.occcupiedSlotCount() * Toast.SLOT_HEIGHT;
				if (toast.yPos(first) < top || toast.yPos(first) + toast.height() > bottom) {
					return false;
				}
			}
		}
		return true;
	}

	private static int toasts(PlayTest t) {
		return t.driver.ask(JournalChecks::count);
	}

	/** The most chapter toasts seen at once during {@code ticks}. */
	private static int loudest(PlayTest t, int ticks) {
		int most = 0;
		for (int i = 0; i < ticks; i += 5) {
			most = Math.max(most, toasts(t));
			t.driver.ticks(5);
		}
		return most;
	}

	private static void profile(PlayTest t) {
		t.escape();
		t.press(InputConstants.KEY_K);
		if (!t.await(mc -> mc.gui.screen() instanceof DashboardScreen, 40)) {
			throw new AssertionError("the key K did not open the profile");
		}
		t.driver.ticks(5);
	}

	/** The "Next" line lies along the lower edge of the profile. */
	private static void clickNextLine(PlayTest t) {
		clickAt(t, dashboard(t, one -> new int[] {
				(int) PlayTest.peek(one, "panelX") + (int) PlayTest.peek(one, "panelW") / 2,
				(int) PlayTest.peek(one, "panelY") + (int) PlayTest.peek(one, "panelH") - 14}));
	}

	private static <T> T dashboard(PlayTest t, Function<DashboardScreen, T> read) {
		return t.driver.ask(mc -> read.apply((DashboardScreen) mc.gui.screen()));
	}

	private static boolean onCard(PlayTest t, JournalItem wanted) {
		return t.driver.ask(mc -> mc.gui.screen() instanceof DashboardScreen one && one.onJournal()
				&& wanted.equals(one.journal().item()));
	}

	private static String where(PlayTest t) {
		return t.driver.ask(mc -> mc.gui.screen() instanceof DashboardScreen one && one.onJournal()
				&& one.journal().item() != null ? "the card " + one.journal().item().id() : screenName(t));
	}

	private static String screenName(PlayTest t) {
		return t.driver.ask(mc -> String.valueOf(mc.gui.screen()));
	}

	// --- Hands ---------------------------------------------------------------------------------------

	private static void clickAt(PlayTest t, int[] gui) {
		double[] at = t.driver.ask(mc -> new double[] {
				(gui[0] + 0.5) * mc.getWindow().getScreenWidth() / mc.getWindow().getGuiScaledWidth(),
				(gui[1] + 0.5) * mc.getWindow().getScreenHeight() / mc.getWindow().getGuiScaledHeight()});
		t.driver.cursor(at[0], at[1]);
		t.driver.ticks(2);
		t.click(InputConstants.MOUSE_BUTTON_LEFT);
	}

	private static void press(PlayTest t, Component label) {
		clickAt(t, t.driver.ask(mc -> mc.gui.screen().children().stream()
				.filter(one -> one instanceof AbstractWidget widget && widget.isVisible()
						&& widget.getMessage().getString().equals(label.getString()))
				.map(AbstractWidget.class::cast)
				.map(one -> new int[] {one.getX() + one.getWidth() / 2, one.getY() + one.getHeight() / 2})
				.findFirst().orElseThrow(() -> new AssertionError("no button " + label.getString()))));
	}

	private static void give(PlayTest t, String... items) {
		for (String item : items) {
			t.command("/give @s " + item);
		}
		t.driver.ticks(5);
	}

	private static void step(PlayTest t, BlockPos pos) {
		t.stand(new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() - 1.5));
	}

	/** Takes the item into the first hotbar slot by the inventory's own key, then into the hand. */
	private static void select(PlayTest t, String item) {
		t.escape();
		t.press(InputConstants.KEY_E);
		if (!t.await(mc -> mc.gui.screen() instanceof AbstractContainerScreen<?>, 40)
				|| !t.hover(slot -> slot.container instanceof Inventory && id(slot).equals(item))) {
			throw new AssertionError("no " + item + " in the inventory");
		}
		t.press(InputConstants.KEY_1);
		t.driver.ticks(3);
		t.escape();
		t.press(InputConstants.KEY_1);
		if (!t.held().equals(item)) {
			throw new AssertionError("wanted " + item + " in the hand, holding " + t.held());
		}
	}

	/** Places a carried block on the floor under {@code pos}, standing {@code dx}, {@code dz} blocks from it. */
	private static void place(PlayTest t, String item, BlockPos pos, int dx, int dz) {
		t.escape();
		t.stand(Vec3.atBottomCenterOf(pos).add(dx, 0, dz));
		select(t, item);
		t.useOn(Vec3.atBottomCenterOf(pos));
		if (!t.await(mc -> !mc.level.getBlockState(pos).isAir(), 20)) {
			throw new AssertionError(item + " was not placed");
		}
	}

	/** Crafts the thing an item of chapter 0 is about; it must be open before and closed after. */
	private static void makes(PlayTest t, BlockPos table, String id, List<String> pattern, Map<Character, String> key) {
		boolean before = isClosed(t, RECORD, id);
		craft(t, table, pattern, key);
		t.check("closes_" + id, !before && awaitClosed(t, RECORD, id),
				"closed before " + before + ", carried " + t.carried("alaindustrial:" + id));
	}

	/** One craft at the table: each ingredient's stack is picked up, laid out by right clicks and put back. */
	private static void craft(PlayTest t, BlockPos table, List<String> pattern, Map<Character, String> key) {
		openTable(t, table);
		for (Map.Entry<Character, String> one : key.entrySet()) {
			pickUp(t, one.getValue());
			for (int row = 0; row < pattern.size(); row++) {
				for (int column = 0; column < pattern.get(row).length(); column++) {
					if (pattern.get(row).charAt(column) == one.getKey()) {
						int cell = 1 + row * 3 + column;
						t.hover(slot -> slot.index == cell);
						t.click(InputConstants.MOUSE_BUTTON_RIGHT);
					}
				}
			}
			t.hover(slot -> slot.container instanceof Inventory && !slot.hasItem());
			t.click(InputConstants.MOUSE_BUTTON_LEFT);
		}
		takeResult(t);
	}

	/** The hammer beside a whole stack of ingots: one shift-click hammers them all. */
	private static void plates(PlayTest t, BlockPos table) {
		openTable(t, table);
		pickUp(t, "alaindustrial:forge_hammer");
		t.hover(slot -> slot.index == 1);
		t.click(InputConstants.MOUSE_BUTTON_LEFT);
		pickUp(t, "minecraft:iron_ingot");
		t.hover(slot -> slot.index == 2);
		t.click(InputConstants.MOUSE_BUTTON_LEFT);
		takeResult(t);
	}

	private static void openTable(PlayTest t, BlockPos table) {
		if (!t.open(table)) {
			throw new AssertionError("the crafting table did not open");
		}
	}

	private static void pickUp(PlayTest t, String item) {
		if (!t.hover(slot -> slot.container instanceof Inventory && id(slot).equals(item))) {
			throw new AssertionError("no " + item + " to craft with");
		}
		t.click(InputConstants.MOUSE_BUTTON_LEFT);
	}

	private static void takeResult(PlayTest t) {
		t.driver.ticks(4);
		boolean made = t.driver.ask(mc ->
				((AbstractContainerScreen<?>) mc.gui.screen()).getMenu().getSlot(0).hasItem());
		if (!made) {
			t.shot("craft_failed");
			throw new AssertionError("the table made nothing");
		}
		t.shiftClick(slot -> slot.index == 0);
		t.escape();
	}

	private static String id(Slot slot) {
		return BuiltInRegistries.ITEM.getKey(slot.getItem().getItem()).toString();
	}
}
