package dev.alaindustrial.client.render;

import dev.alaindustrial.block.HorizontalMachineBlock;
import dev.alaindustrial.core.environment.WaterMillCells.Cell;
import dev.alaindustrial.core.environment.WaterMillCells.Water;
import dev.alaindustrial.core.environment.WaterMillClearance;
import dev.alaindustrial.core.environment.WaterMillDrive;
import dev.alaindustrial.core.environment.WaterMillInterference;
import dev.alaindustrial.registry.ModContent;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The room the water mill's wheel will take, shown before the mill is placed (MOD-1004): with a mill in hand and the
 * crosshair on a block, the nine cells of the wheel's plane. Red is a block in the way, orange a neighbouring mill's
 * wheel, green a cell whose current will turn the wheel, pale blue a free one.
 *
 * <p>It asks the same functions the generator asks ({@link WaterMillClearance}, {@link WaterMillInterference},
 * {@link WaterMillDrive}), and the block's own placement for the facing, so the ghost cannot disagree with the mill.
 * Drawn through {@link FrameGizmos}. The neighbour scan is worked out again every {@value #REFRESH_TICKS} ticks or
 * when the spot changes, not every frame.
 */
public final class WaterMillPlacementGhost {
	private static final int REFRESH_TICKS = 5;
	private static final float EDGE_WIDTH = 2.0f;
	/** The boxes are drawn a little inside their cells, or neighbouring faces would lie on one plane. */
	private static final double INSET = 0.03;
	/** The box of a block in the way is drawn around it: inside an opaque block it would not be seen. */
	private static final double OUTSET = 0.01;

	/** A cell the eye is in or beside is drawn as edges alone, or its fill would veil the view. */
	private static final double FILL_FROM_SQR = 1.0;

	/** What one cell of the wheel's plane is shown as. */
	private enum Mark {
		FREE(0, 0xCCBFEFFF),
		DRIVEN(0x4440C060, 0xE660FF80),
		CLASH(0x44FFA020, 0xE6FFB040),
		BLOCKED(0x55FF3030, 0xE6FF5050);

		private final int fill;
		private final int edge;

		Mark(int fill, int edge) {
			this.fill = fill;
			this.edge = edge;
		}
	}

	private record Marked(AABB box, Mark mark) {
	}

	private record Spot(ClientLevel level, BlockPos pos, Direction facing, long step) {
	}

	private static @Nullable Spot seen;
	private static List<Marked> cells = List.of();

	private WaterMillPlacementGhost() {
	}

	/** Per-frame entry: called by each loader's world-render hook next to the network overlay. */
	public static void submitFrame(SubmitNodeCollector collector, CameraRenderState camera) {
		Minecraft mc = Minecraft.getInstance();
		Spot spot = mc.gui.screen() == null ? spot(mc) : null;
		if (spot == null) {
			clear();
			return;
		}
		if (!spot.equals(seen)) {
			seen = spot;
			cells = cells(spot);
		}
		List<Marked> shown = cells;
		Vec3 eye = mc.player.getEyePosition();
		FrameGizmos.emit((gizmos, alphaMultiplier) -> {
			for (Marked cell : shown) {
				int fill = cell.box().distanceToSqr(eye) < FILL_FROM_SQR ? 0 : cell.mark().fill;
				OverlayGeometry.addBoxOutline(gizmos, cell.box(), fill, cell.mark().edge, EDGE_WIDTH);
			}
		}, false);
	}

	/** Forgets the last spot (no mill in hand, leaving the world). */
	public static void clear() {
		seen = null;
		cells = List.of();
	}

	private static @Nullable Spot spot(Minecraft mc) {
		LocalPlayer player = mc.player;
		ClientLevel level = mc.level;
		if (player == null || level == null) {
			return null;
		}
		InteractionHand hand = holdsMill(player.getMainHandItem()) ? InteractionHand.MAIN_HAND
				: InteractionHand.OFF_HAND;
		ItemStack mill = player.getItemInHand(hand);
		if (!holdsMill(mill) || !(mc.hitResult instanceof BlockHitResult hit)
				|| hit.getType() != HitResult.Type.BLOCK) {
			return null;
		}
		BlockPlaceContext context = new BlockPlaceContext(player, hand, mill, hit);
		if (!context.canPlace()) {
			return null;
		}
		BlockState placed = ModContent.WATER_MILL.get().getStateForPlacement(context);
		return placed == null ? null : new Spot(level, context.getClickedPos().immutable(),
				placed.getValue(HorizontalMachineBlock.FACING), level.getGameTime() / REFRESH_TICKS);
	}

	private static boolean holdsMill(ItemStack stack) {
		return stack.getItem() instanceof BlockItem item && item.getBlock() == ModContent.WATER_MILL.get();
	}

	private static List<Marked> cells(Spot spot) {
		boolean clash = WaterMillInterference.hasInterference(spot.level(), spot.pos(), spot.facing());
		List<Marked> marked = new ArrayList<>();
		for (BlockPos cell : WaterMillClearance.wheelCells(spot.pos(), spot.facing())) {
			Mark mark = WaterMillClearance.blocks(spot.level(), cell) ? Mark.BLOCKED
					: clash ? Mark.CLASH : driven(spot, cell) ? Mark.DRIVEN : Mark.FREE;
			marked.add(new Marked(new AABB(cell).deflate(mark == Mark.BLOCKED ? -OUTSET : INSET), mark));
		}
		return List.copyOf(marked);
	}

	private static boolean driven(Spot spot, BlockPos at) {
		for (Cell cell : Cell.values()) {
			if (WaterMillDrive.cell(spot.pos(), spot.facing(), cell).equals(at)) {
				return WaterMillDrive.waterAt(spot.level(), at) == Water.FLOWING;
			}
		}
		return false;
	}
}
