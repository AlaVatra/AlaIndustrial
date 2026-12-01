package dev.alaindustrial.client.render;

import dev.alaindustrial.block.ConcreteRailBeamBlock;
import dev.alaindustrial.block.entity.QuarryControllerBlockEntity;
import dev.alaindustrial.block.entity.quarry.QuarryFrameWorld;
import dev.alaindustrial.core.quarry.QuarryProjection;
import dev.alaindustrial.core.structure.QuarryFrameScan.Kind;
import dev.alaindustrial.network.HallSchematicPayload;
import dev.alaindustrial.registry.ModContent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * The frame ghost a loose quarry controller shows (Quarry 1.0, MOD-952): every block of the frame the player chose on
 * its screen that the world does not hold yet, as the town hall's schematic is shown ({@link HallSchematicGhosts}) -
 * translucent real models, a wrong block in a cell tinted red. A cell already right is left out, so the ghost shrinks
 * as the frame goes up.
 *
 * <p>Baked at most once a second per controller and setting: the world changes slowly while the player builds, and a
 * bake walks a few thousand cells.
 */
final class QuarryProjectionGhosts {

	/** Game ticks a bake is kept. */
	private static final long REBAKE_TICKS = 20L;

	private record Key(int along, int across, int turn) {
	}

	private record Baked(Key key, long time, HallSchematicGhosts ghosts) {
	}

	private static final Map<BlockPos, Baked> CACHE = new HashMap<>();

	private QuarryProjectionGhosts() {
	}

	/** The ghost of {@code controller}'s chosen frame, or {@code null} when it shows none. */
	static @Nullable HallSchematicGhosts of(QuarryControllerBlockEntity controller) {
		BlockPos at = controller.getBlockPos().immutable();
		if (!(controller.getLevel() instanceof ClientLevel level) || !controller.projectionShown()
				|| controller.layout() != null) {
			CACHE.remove(at);
			return null;
		}
		Key key = new Key(controller.projectionAlong(), controller.projectionAcross(), controller.projectionTurn());
		long now = level.getGameTime();
		Baked baked = CACHE.get(at);
		if (baked != null && Objects.equals(baked.key(), key) && now >= baked.time()
				&& now - baked.time() < REBAKE_TICKS) {
			return baked.ghosts().isEmpty() ? null : baked.ghosts();
		}
		List<HallSchematicPayload.Ghost> ghosts = new ArrayList<>();
		for (QuarryProjection.Cell cell : QuarryProjection.cells(key.along(), key.across(), key.turn())) {
			BlockPos pos = at.offset(cell.dx(), cell.dy(), cell.dz());
			BlockState there = level.getBlockState(pos);
			if (fits(cell, QuarryFrameWorld.kindOf(there))) {
				continue;
			}
			ghosts.add(new HallSchematicPayload.Ghost(pos.asLong(), stateOf(cell), !there.isAir()));
		}
		HallSchematicGhosts made = HallSchematicGhosts.build(at, ghosts, level);
		CACHE.put(at, new Baked(key, now, made));
		return made.isEmpty() ? null : made;
	}

	/** Whether a block of {@code kind} already stands right in {@code cell}: any foundation tier, any rail beam. */
	private static boolean fits(QuarryProjection.Cell cell, Kind kind) {
		return switch (cell.part()) {
			case FOUNDATION -> kind.foundationTier() > 0;
			case SCAFFOLD -> kind == Kind.SCAFFOLD;
			case HEAD -> kind == Kind.HEAD;
			case CONTROLLER -> kind == Kind.CONTROLLER;
			case RAIL -> kind == (cell.alongX() ? Kind.RAIL_X : Kind.RAIL_Z);
			case BRIDGE -> kind == (cell.alongX() ? Kind.BRIDGE_X : Kind.BRIDGE_Z);
			case CART -> kind == Kind.CART;
		};
	}

	/** The block the ghost shows in {@code cell}. */
	static BlockState stateOf(QuarryProjection.Cell cell) {
		Direction.Axis axis = cell.alongX() ? Direction.Axis.X : Direction.Axis.Z;
		return switch (cell.part()) {
			case FOUNDATION -> ModContent.QUARRY_FOUNDATION.get().defaultBlockState();
			case SCAFFOLD -> ModContent.TEMPERED_IRON_SCAFFOLD.get().defaultBlockState();
			case HEAD -> ModContent.QUARRY_HEAD.get().defaultBlockState();
			case CONTROLLER -> ModContent.QUARRY_CONTROLLER.get().defaultBlockState();
			case RAIL -> ModContent.CONCRETE_RAIL_BEAM.get().defaultBlockState()
					.setValue(ConcreteRailBeamBlock.AXIS, axis);
			case BRIDGE -> ModContent.QUARRY_BRIDGE_BEAM.get().defaultBlockState()
					.setValue(ConcreteRailBeamBlock.AXIS, axis);
			case CART -> ModContent.QUARRY_CART.get().defaultBlockState();
		};
	}
}
