package dev.alaindustrial.item.misc;

import dev.alaindustrial.block.ItemPipeBlock;
import dev.alaindustrial.block.entity.ItemPipeBlockEntity;
import dev.alaindustrial.client.tooltip.ItemTooltip;
import dev.alaindustrial.core.item.ItemFilter;
import dev.alaindustrial.core.tooltip.TooltipRole;
import dev.alaindustrial.menu.ItemFilterMenu;
import dev.alaindustrial.registry.ModDataComponents;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * The item-pipe filter attachment (MOD-641, tier 1): fitted on one face of an item pipe, it lets through
 * only the items its list allows — on a face that takes from an inventory and on a face that gives to one
 * alike, because a transfer must pass the filter at both of its ends.
 *
 * <p>Its list lives on this stack ({@link ItemFilter} in the {@code alaindustrial:item_filter} component),
 * so it is set up in the hand, fitted, taken off and fitted elsewhere without losing it. Tier 1 compares by
 * item only, nine cells; matching by mod or category is left for the next tier.
 *
 * <ul>
 *   <li>Right-click in the air: the filter's screen, for the stack in the hand.</li>
 *   <li>Right-click on an item pipe: fits the filter on the face of that pipe the click points at — a face
 *       that touches an inventory, the same reading of the click the wrench uses.</li>
 * </ul>
 * Taking it off, and editing a fitted one, is the pipe's empty-hand click ({@link ItemPipeBlock}).
 */
public class ItemPipeFilterItem extends Item {

	/** Cells a tier-1 filter shows. */
	public static final int CELLS = 9;

	public ItemPipeFilterItem(Properties properties) {
		super(properties);
	}

	/** The list on a filter stack; a fresh stack is the empty "everything except these" list. */
	public static ItemFilter filterOf(ItemStack stack) {
		return stack.getOrDefault(ModDataComponents.ITEM_FILTER.get(), ItemFilter.EMPTY);
	}

	/** Write {@code filter} onto a filter stack; a fresh filter removes the component, so fresh filters stack. */
	public static void setFilter(ItemStack stack, ItemFilter filter) {
		if (filter.equals(ItemFilter.EMPTY)) {
			stack.remove(ModDataComponents.ITEM_FILTER.get());
		} else {
			stack.set(ModDataComponents.ITEM_FILTER.get(), filter);
		}
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer serverPlayer) {
			// Nothing travels in the open packet: both sides find the filter in the hand the same way.
			ItemStack stack = player.getItemInHand(hand);
			serverPlayer.openMenu(new SimpleMenuProvider(
					(syncId, inventory, p) -> ItemFilterMenu.forHand(syncId, inventory),
					stack.getHoverName()));
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		Level level = context.getLevel();
		BlockPos pos = context.getClickedPos();
		if (!(level.getBlockEntity(pos) instanceof ItemPipeBlockEntity pipe)) {
			return InteractionResult.PASS;
		}
		if (level.isClientSide()) {
			// The server decides which face and whether it is free; the client only swings, as with the wrench.
			return InteractionResult.SUCCESS;
		}
		Direction face = ItemPipeBlock.faceNear(context.getClickLocation(), pos, context.getClickedFace(),
				side -> ItemPipeBlock.isFilterFace(level, pos, side));
		Player player = context.getPlayer();
		if (face == null) {
			message(player, "message.alaindustrial.item_pipe_filter.no_face");
			return InteractionResult.FAIL;
		}
		if (pipe.hasFilter(face)) {
			message(player, "message.alaindustrial.item_pipe_filter.occupied");
			return InteractionResult.FAIL;
		}
		ItemStack stack = context.getItemInHand();
		pipe.setFilterStack(face, stack);
		if (player == null || !player.getAbilities().instabuild) {
			stack.shrink(1);
		}
		level.playSound(null, pos, SoundEvents.COPPER_BULB_TURN_ON, SoundSource.BLOCKS, 0.6f, 1.2f);
		return InteractionResult.SUCCESS;
	}

	private static void message(Player player, String key) {
		if (player instanceof ServerPlayer serverPlayer) {
			serverPlayer.sendOverlayMessage(Component.translatable(key).withStyle(ChatFormatting.YELLOW));
		}
	}

	// MOD-498 — the only hook for tooltip lines an item computes itself (see MagnetFilterModuleItem).
	@SuppressWarnings("deprecation")
	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
			Consumer<Component> adder, TooltipFlag flag) {
		// Style 09b (MOD-958): the purpose line comes from the lang key; then the list's state and how to fit it.
		String base = getDescriptionId();
		ItemFilter filter = filterOf(stack);
		new ItemTooltip()
				.stat(TooltipRole.MODULE, filter.allowList() ? base + ".mode_allow" : base + ".mode_deny", null)
				.info(base + ".entries", filter.filled(), CELLS)
				.key(base + ".hint")
				.key(base + ".hint2")
				.emit(adder);
	}
}
