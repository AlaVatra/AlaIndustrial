package dev.alaindustrial.gametest;

import dev.alaindustrial.Config;
import dev.alaindustrial.block.ItemPipeBlock;
import dev.alaindustrial.block.entity.ItemPipeBlockEntity;
import dev.alaindustrial.core.item.ItemFilter;
import dev.alaindustrial.core.item.ItemNetworkManager;
import dev.alaindustrial.core.item.PipeFaceMode;
import dev.alaindustrial.item.misc.ItemPipeFilterItem;
import dev.alaindustrial.registry.ModContent;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The item-pipe filter (MOD-641): an attachment on a pipe face that lets through only its samples, or
 * everything except them. The rig is the plain pipe line of {@code ItemPipeScenarios}, chest → two pipes →
 * chest, with the refused item placed FIRST in the source, so a filter that let everything through would move
 * it and turn these red.
 */
public final class ItemPipeFilterScenarios {

	/** This class's world gametests for every loader (ADR-038); nested so reading them does not initialise it. */
	public static final class Roster {
		public static final List<RosterEntry> ENTRIES = List.of(
				RosterEntry.of(ItemPipeFilterScenarios::allowListOnTheTakingFaceTakesOnlyItsSamples,
						"mod641_item_pipe_filter_allow_list_on_extract_face").ticks(20, 40),
				RosterEntry.of(ItemPipeFilterScenarios::denyListOnThePuttingFaceKeepsItsSamplesOut,
						"mod641_item_pipe_filter_deny_list_on_insert_face").ticks(20, 40),
				RosterEntry.of(ItemPipeFilterScenarios::freshFilterHoldsNothingBack,
						"mod641_item_pipe_filter_fresh_filter_holds_nothing_back").ticks(20, 40),
				RosterEntry.of(ItemPipeFilterScenarios::rightClickFitsOnTheFaceByAnInventory,
						"mod641_item_pipe_filter_right_click_fits_on_inventory_face").ticks(20, 40),
				RosterEntry.of(ItemPipeFilterScenarios::filtersDropWithTheirListWhenThePipeBreaks,
						"mod641_item_pipe_filter_drops_with_list_when_pipe_breaks").ticks(20, 40),
				RosterEntry.of(ItemPipeFilterScenarios::filtersSurviveASaveAndLoad,
						"mod641_item_pipe_filter_survives_save_and_load").ticks(20, 40));

		private Roster() {}
	}

	private ItemPipeFilterScenarios() {}

	private static final BlockPos SOURCE = new BlockPos(1, 2, 1);
	private static final BlockPos PIPE_A = new BlockPos(2, 2, 1);
	private static final BlockPos PIPE_B = new BlockPos(3, 2, 1);
	private static final BlockPos TARGET = new BlockPos(4, 2, 1);
	/** Cobblestone first, iron second: the order an unfiltered pipe would take them in. */
	private static final int COBBLE = 16;
	private static final int IRON = 16;

	/** Chest → pipe A (takes from the west) → pipe B (puts to the east) → chest, stocked; null after a fail. */
	private static ItemPipeBlockEntity[] build(GameTestHelper helper) {
		helper.setBlock(SOURCE, ModContent.IRON_CHEST.get());
		helper.setBlock(PIPE_A, ModContent.ITEM_PIPE.get());
		helper.setBlock(PIPE_B, ModContent.ITEM_PIPE.get());
		helper.setBlock(TARGET, ModContent.IRON_CHEST.get());
		Container source = container(helper, SOURCE);
		ItemPipeBlockEntity a = pipe(helper, PIPE_A);
		ItemPipeBlockEntity b = pipe(helper, PIPE_B);
		if (source == null || a == null || b == null || container(helper, TARGET) == null) {
			helper.fail("MOD-641 rig: a block entity is missing");
			return null;
		}
		source.setItem(0, new ItemStack(Items.COBBLESTONE, COBBLE));
		source.setItem(1, new ItemStack(Items.IRON_INGOT, IRON));
		a.setFaceMode(Direction.WEST, PipeFaceMode.EXTRACT);
		b.setFaceMode(Direction.EAST, PipeFaceMode.INSERT);
		a.serverTick(helper.getLevel(), a.getBlockPos(), a.getBlockState());
		b.serverTick(helper.getLevel(), b.getBlockPos(), b.getBlockState());
		return new ItemPipeBlockEntity[] {a, b};
	}

	private static ItemStack filterStack(boolean allowList, ItemStack... samples) {
		ItemFilter filter = ItemFilter.EMPTY.withAllowList(allowList);
		for (int i = 0; i < samples.length; i++) {
			filter = filter.withCell(i, samples[i]);
		}
		ItemStack stack = new ItemStack(ModContent.ITEM_PIPE_FILTER.get());
		ItemPipeFilterItem.setFilter(stack, filter);
		return stack;
	}

	/** Enough line ticks for several transfers, so a leak through the filter cannot hide in a single one. */
	private static void runLine(GameTestHelper helper) {
		int ticks = 4 * (Math.max(1, Config.itemPipeTransferIntervalTicks) + 1);
		for (int t = 0; t < ticks; t++) {
			ItemNetworkManager.tickAll(helper.getLevel());
		}
	}

	private static int count(Container container, net.minecraft.world.item.Item item) {
		int total = 0;
		for (int slot = 0; slot < container.getContainerSize(); slot++) {
			ItemStack stack = container.getItem(slot);
			if (stack.is(item)) total += stack.getCount();
		}
		return total;
	}

	/**
	 * Iron moved, cobblestone stayed in the source, and every item is still somewhere: none lost, none
	 * duplicated.
	 */
	private static void expectOnlyIronMoved(GameTestHelper helper, String setup) {
		Container source = container(helper, SOURCE);
		Container target = container(helper, TARGET);
		int cobbleMoved = count(target, Items.COBBLESTONE);
		int ironMoved = count(target, Items.IRON_INGOT);
		if (cobbleMoved != 0) {
			helper.fail(setup + ": " + cobbleMoved + " cobblestone passed a filter that refuses it");
			return;
		}
		if (ironMoved == 0) {
			helper.fail(setup + ": no iron moved through a filter that lets it pass");
			return;
		}
		int cobbleTotal = count(source, Items.COBBLESTONE) + cobbleMoved;
		int ironTotal = count(source, Items.IRON_INGOT) + ironMoved;
		if (cobbleTotal != COBBLE || ironTotal != IRON) {
			helper.fail(setup + ": items lost or duplicated, cobblestone " + cobbleTotal + "/" + COBBLE + ", iron "
					+ ironTotal + "/" + IRON);
			return;
		}
		helper.succeed();
	}

	/** @implements MOD-641 — an allow list on the face that takes from a chest takes only its samples */
	public static void allowListOnTheTakingFaceTakesOnlyItsSamples(GameTestHelper helper) {
		ItemPipeBlockEntity[] pipes = build(helper);
		if (pipes == null) return;
		pipes[0].setFilterStack(Direction.WEST, filterStack(true, new ItemStack(Items.IRON_INGOT)));
		runLine(helper);
		expectOnlyIronMoved(helper, "allow list [iron] on the taking face");
	}

	/** @implements MOD-641 — a deny list on the face that puts into a chest keeps its samples out */
	public static void denyListOnThePuttingFaceKeepsItsSamplesOut(GameTestHelper helper) {
		ItemPipeBlockEntity[] pipes = build(helper);
		if (pipes == null) return;
		pipes[1].setFilterStack(Direction.EAST, filterStack(false, new ItemStack(Items.COBBLESTONE)));
		runLine(helper);
		expectOnlyIronMoved(helper, "deny list [cobblestone] on the putting face");
	}

	/** @implements MOD-641 — a filter fresh from the crafting table holds nothing back */
	public static void freshFilterHoldsNothingBack(GameTestHelper helper) {
		ItemPipeBlockEntity[] pipes = build(helper);
		if (pipes == null) return;
		pipes[0].setFilterStack(Direction.WEST, new ItemStack(ModContent.ITEM_PIPE_FILTER.get()));
		runLine(helper);
		int cobbleMoved = count(container(helper, TARGET), Items.COBBLESTONE);
		helper.assertTrue(cobbleMoved > 0, "a fresh filter (an empty deny list) held the first item back");
		helper.succeed();
	}

	/**
	 * @implements MOD-641 — a right-click with a filter fits it on the clicked pipe face that touches an
	 * inventory, takes one from the stack, and fits nothing on a pipe that touches no inventory
	 */
	public static void rightClickFitsOnTheFaceByAnInventory(GameTestHelper helper) {
		ItemPipeBlockEntity[] pipes = build(helper);
		if (pipes == null) return;
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		ItemStack held = new ItemStack(ModContent.ITEM_PIPE_FILTER.get(), 2);
		player.setItemInHand(InteractionHand.MAIN_HAND, held);
		useOn(helper, player, PIPE_A, Direction.WEST);
		helper.assertTrue(pipes[0].hasFilter(Direction.WEST), "the filter did not go on the face by the chest");
		helper.assertTrue(held.getCount() == 1, "fitting a filter left " + held.getCount() + " of 2 in hand");
		useOn(helper, player, PIPE_A, Direction.WEST);
		helper.assertTrue(held.getCount() == 1, "a second filter went on a face that already has one");

		BlockPos lone = new BlockPos(2, 2, 4);
		helper.setBlock(lone, ModContent.ITEM_PIPE.get());
		ItemPipeBlockEntity lonePipe = pipe(helper, lone);
		useOn(helper, player, lone, Direction.WEST);
		helper.assertTrue(lonePipe != null && !lonePipe.hasAnyFilter() && held.getCount() == 1,
				"a filter went on a pipe that touches no inventory");
		helper.assertFalse(ItemPipeBlock.isFilterFace(helper.getLevel(), helper.absolutePos(PIPE_A), Direction.EAST),
				"the face between two pipes counts as a face for a filter");
		helper.succeed();
	}

	/** @implements MOD-641 — breaking a pipe drops its filters, each with its list */
	public static void filtersDropWithTheirListWhenThePipeBreaks(GameTestHelper helper) {
		ItemPipeBlockEntity[] pipes = build(helper);
		if (pipes == null) return;
		pipes[0].setFilterStack(Direction.WEST, filterStack(true, new ItemStack(Items.IRON_INGOT)));
		helper.setBlock(PIPE_A, Blocks.AIR);
		AABB around = new AABB(helper.absolutePos(PIPE_A)).inflate(2.0);
		List<ItemEntity> drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class, around,
				entity -> entity.getItem().is(ModContent.ITEM_PIPE_FILTER.get()));
		helper.assertTrue(drops.size() == 1, "breaking the pipe dropped " + drops.size() + " filters, expected 1");
		ItemFilter dropped = ItemPipeFilterItem.filterOf(drops.get(0).getItem());
		helper.assertTrue(dropped.allowList() && dropped.passes(new ItemStack(Items.IRON_INGOT))
						&& !dropped.passes(new ItemStack(Items.COBBLESTONE)),
				"the dropped filter lost its list: " + dropped);
		helper.succeed();
	}

	/** @implements MOD-641 — a pipe's filters are saved with the world and read back */
	public static void filtersSurviveASaveAndLoad(GameTestHelper helper) {
		ItemPipeBlockEntity[] pipes = build(helper);
		if (pipes == null) return;
		pipes[1].setFilterStack(Direction.EAST, filterStack(false, new ItemStack(Items.COBBLESTONE)));
		var access = helper.getLevel().registryAccess();
		CompoundTag tag = pipes[1].saveWithFullMetadata(access);
		ItemPipeBlockEntity copy = new ItemPipeBlockEntity(pipes[1].getBlockPos(), pipes[1].getBlockState());
		copy.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, access, tag));
		ItemFilter read = copy.filter(Direction.EAST);
		helper.assertTrue(read != null && !read.allowList() && !read.passes(new ItemStack(Items.COBBLESTONE))
						&& read.passes(new ItemStack(Items.IRON_INGOT)),
				"after a reload the filter on the east face is " + read);
		helper.assertTrue(!copy.hasFilter(Direction.WEST), "a reload made up a filter on a face that had none");
		helper.succeed();
	}

	private static void useOn(GameTestHelper helper, Player player, BlockPos target, Direction face) {
		BlockPos abs = helper.absolutePos(target);
		Vec3 hit = Vec3.atCenterOf(abs).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
		player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
				new BlockHitResult(hit, face, abs, false)));
	}

	private static ItemPipeBlockEntity pipe(GameTestHelper helper, BlockPos relative) {
		return helper.getLevel().getBlockEntity(helper.absolutePos(relative)) instanceof ItemPipeBlockEntity pipe
				? pipe : null;
	}

	private static Container container(GameTestHelper helper, BlockPos relative) {
		return helper.getLevel().getBlockEntity(helper.absolutePos(relative)) instanceof Container container
				? container : null;
	}
}
