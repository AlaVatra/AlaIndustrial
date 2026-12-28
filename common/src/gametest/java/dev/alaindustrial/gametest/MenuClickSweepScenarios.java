package dev.alaindustrial.gametest;

import dev.alaindustrial.Industrialization;
import dev.alaindustrial.menu.MachineMenu;
import dev.alaindustrial.registry.ContentManifest;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * Clicks in every machine menu of {@link ContentManifest#MENUS} (MOD-1059): shift-click in and out, and the two
 * drag-splits, through {@code menu.clicked}, the path a real click takes. {@code MachineMenuQuickMoveScenarios}
 * pins the exact target slots of two machines; this sweep asks every menu the rules no machine may break: no item
 * appears or vanishes, and nothing lands in a slot that would refuse it.
 */
public final class MenuClickSweepScenarios {

	/** This class's world gametests for both loaders (ADR-038); nested so reading them does not initialise it. */
	public static final class Roster {
		public static final List<RosterEntry> ENTRIES = List.of(
				RosterEntry.of(MenuClickSweepScenarios::shiftClickKeepsEveryItem, "menu_sweep_shift_click").ticks(100),
				RosterEntry.of(MenuClickSweepScenarios::dragSplitsEvenly, "menu_sweep_drag_split").ticks(100));

		private Roster() {}
	}

	private MenuClickSweepScenarios() {}

	private static final BlockPos POS = new BlockPos(3, 2, 3);

	/** First main-inventory slot of {@link Inventory} (0..8 is the hotbar). */
	private static final int MAIN_SLOT = 9;

	/** Menus the sweep must reach at least; a literal, so a sweep that stops finding machines fails. */
	private static final int MIN_MENUS = 50;

	/** How many different accepted items are tried per menu. */
	private static final int ITEMS_PER_MENU = 12;

	/**
	 * For each menu, stacks its machine slots accept are shift-clicked from the inventory and back.
	 *
	 * @implements MOD-1059-GUI01 — shift-click in any machine menu loses and duplicates nothing, and fills only
	 *     slots that accept the item
	 */
	public static void shiftClickKeepsEveryItem(GameTestHelper helper) {
		List<String> problems = new ArrayList<>();
		int[] moved = {0};
		int menus = forEachMenu(helper, (id, open) -> {
			for (Item item : acceptedItems(open.menu, open.inventory)) {
				shiftClickOne(id, open, item, problems, moved);
			}
		});
		helper.assertTrue(problems.isEmpty(), problems.size() + " problem(s): " + String.join("; ", problems));
		helper.assertTrue(menus >= MIN_MENUS, "only " + menus + " menus were swept");
		helper.assertTrue(moved[0] >= MIN_MENUS, "only " + moved[0] + " stacks entered a machine by shift-click");
		helper.succeed();
	}

	private static void shiftClickOne(String id, Open open, Item item, List<String> problems, int[] moved) {
		clear(open);
		// Asked while the machine is empty: some slots take one piece only and refuse the next one.
		List<Integer> takers = machineSlots(open.menu, open.inventory).stream()
				.filter(slot -> slot.mayPlace(new ItemStack(item))).map(slot -> slot.index).toList();
		int size = Math.min(8, new ItemStack(item).getMaxStackSize());
		open.inventory.setItem(MAIN_SLOT, new ItemStack(item, size));
		int from = open.menu.findSlot(open.inventory, MAIN_SLOT).orElseThrow();
		String what = id + " / " + BuiltInRegistries.ITEM.getKey(item).getPath();
		open.menu.clicked(from, 0, ContainerInput.QUICK_MOVE, open.player);
		check(what + " in", open, item, size, takers, problems);
		for (Slot slot : machineSlots(open.menu, open.inventory)) {
			if (slot.getItem().is(item)) {
				moved[0]++;
				open.menu.clicked(slot.index, 0, ContainerInput.QUICK_MOVE, open.player);
				check(what + " out", open, item, size, takers, problems);
			}
		}
	}

	private static void check(String what, Open open, Item item, int size, List<Integer> takers,
			List<String> problems) {
		int total = open.inventory.countItem(item);
		for (Slot slot : machineSlots(open.menu, open.inventory)) {
			ItemStack held = slot.getItem();
			if (held.is(item)) {
				total += held.getCount();
				if (!takers.contains(slot.index)) {
					problems.add(what + ": slot " + slot.index + " refuses the item yet holds it");
				}
			}
		}
		if (total != size) {
			problems.add(what + ": " + size + " before, " + total + " after");
		}
	}

	/**
	 * Sixteen ingots dragged over four free inventory slots with the left button give four each; with the right
	 * button one each, twelve staying on the cursor.
	 *
	 * @implements MOD-1059-GUI02 — both drag-splits divide the carried stack evenly in every machine menu
	 */
	public static void dragSplitsEvenly(GameTestHelper helper) {
		List<String> problems = new ArrayList<>();
		int menus = forEachMenu(helper, (id, open) -> {
			drag(id + " left", open, 0, 4, 0, problems);
			drag(id + " right", open, 1, 1, 12, problems);
		});
		helper.assertTrue(problems.isEmpty(), problems.size() + " problem(s): " + String.join("; ", problems));
		helper.assertTrue(menus >= MIN_MENUS, "only " + menus + " menus were swept");
		helper.succeed();
	}

	private static void drag(String what, Open open, int button, int each, int left, List<String> problems) {
		clear(open);
		AbstractContainerMenu menu = open.menu;
		menu.setCarried(new ItemStack(Items.IRON_INGOT, 16));
		menu.clicked(-999, AbstractContainerMenu.getQuickcraftMask(0, button), ContainerInput.QUICK_CRAFT, open.player);
		for (int i = 0; i < 4; i++) {
			menu.clicked(menu.findSlot(open.inventory, MAIN_SLOT + i).orElseThrow(),
					AbstractContainerMenu.getQuickcraftMask(1, button), ContainerInput.QUICK_CRAFT, open.player);
		}
		menu.clicked(-999, AbstractContainerMenu.getQuickcraftMask(2, button), ContainerInput.QUICK_CRAFT, open.player);
		for (int i = 0; i < 4; i++) {
			int got = open.inventory.getItem(MAIN_SLOT + i).getCount();
			if (got != each) {
				problems.add(what + ": slot " + i + " got " + got + ", expected " + each);
			}
		}
		if (menu.getCarried().getCount() != left) {
			problems.add(what + ": the cursor keeps " + menu.getCarried().getCount() + ", expected " + left);
		}
		menu.setCarried(ItemStack.EMPTY);
	}

	/** One opened server-side menu and its viewer. */
	private record Open(AbstractContainerMenu menu, Inventory inventory, ServerPlayer player) {}

	/** Places each menu's block, opens its menu and hands it to {@code body}; returns how many menus were opened. */
	private static int forEachMenu(GameTestHelper helper, BiConsumer<String, Open> body) {
		ServerPlayer player = AlaGameTestHelper.survivalPlayer(helper);
		int opened = 0;
		for (ContentManifest.MenuDef<?> def : ContentManifest.MENUS) {
			Block block = BuiltInRegistries.BLOCK.getValue(Industrialization.id(def.id()));
			if (block == Blocks.AIR) {
				continue;
			}
			helper.setBlock(POS, block);
			if (helper.getLevel().getBlockEntity(helper.absolutePos(POS)) instanceof MenuProvider provider) {
				AbstractContainerMenu menu = provider.createMenu(1, player.getInventory(), player);
				if (menu instanceof MachineMenu && menu.findSlot(player.getInventory(), MAIN_SLOT).isPresent()) {
					Open open = new Open(menu, player.getInventory(), player);
					body.accept(def.id(), open);
					clear(open);
					opened++;
				}
			}
			helper.setBlock(POS, Blocks.AIR);
		}
		return opened;
	}

	private static void clear(Open open) {
		open.inventory.clearContent();
		machineSlots(open.menu, open.inventory).forEach(slot -> slot.container.setItem(slot.getContainerSlot(),
				ItemStack.EMPTY));
	}

	private static List<Slot> machineSlots(AbstractContainerMenu menu, Inventory inventory) {
		return menu.slots.stream().filter(slot -> slot.container != inventory).toList();
	}

	/** Up to {@link #ITEMS_PER_MENU} registered items some machine slot accepts, spread over the menu's slots. */
	private static List<Item> acceptedItems(AbstractContainerMenu menu, Inventory inventory) {
		List<Item> accepted = new ArrayList<>();
		for (Slot slot : machineSlots(menu, inventory)) {
			int perSlot = 0;
			for (Item item : BuiltInRegistries.ITEM) {
				if (perSlot == 2 || accepted.size() == ITEMS_PER_MENU) {
					break;
				}
				if (item != Items.AIR && !accepted.contains(item) && slot.mayPlace(new ItemStack(item))) {
					accepted.add(item);
					perSlot++;
				}
			}
		}
		return accepted;
	}
}
