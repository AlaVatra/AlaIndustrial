package dev.alaindustrial.block;

import com.mojang.serialization.MapCodec;
import dev.alaindustrial.block.entity.ItemPipeBlockEntity;
import dev.alaindustrial.core.item.ItemLookup;
import dev.alaindustrial.core.item.ItemNetworkManager;
import dev.alaindustrial.core.item.PipeFaceMode;
import dev.alaindustrial.core.item.PipeFaceRender;
import dev.alaindustrial.compat.ServerDrops;
import dev.alaindustrial.menu.ItemFilterMenu;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.util.RandomSource;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import dev.alaindustrial.core.item.PipeTier;
import dev.alaindustrial.registry.ModContent;
import org.jspecify.annotations.Nullable;

/**
 * Passive multipart item pipe. Routing state lives in {@link ItemPipeBlockEntity}, not blockstate;
 * the blockstate carries only what the model needs — per face, what to draw ({@link PipeFaceRender}).
 *
 * <p>A horizontal face touching a half-block neighbour draws a dropped arm so the sleeve hugs the
 * neighbour's side instead of floating above it (MOD-540) — the same fix cables got in MOD-042, with
 * the "low" answer folded into the face value rather than added as a fifth property; the reasoning,
 * and its price in blockstates, is on {@link PipeFaceRender}.
 *
 * <p><b>The 26.2 block-codec seam (MOD-703).</b> Minecraft 26.2 requires every block to name a codec
 * ({@code BlockBehaviour.codec()} is abstract there); 26.3 removed block codecs. {@link #codec()} answers it
 * once for every subclass, so no subclass carries a {@code CODEC} of its own and their sources are the same
 * on both lines. It has no {@code @Override} on purpose: on 26.2 it overrides, on 26.3 it is a method of its
 * own that nothing calls.
 */
public class ItemPipeBlock extends BaseEntityBlock {
	private static final Map<Direction, EnumProperty<PipeFaceRender>> FACE_MODES = new EnumMap<>(Direction.class);
	static {
		FACE_MODES.put(Direction.DOWN,
				EnumProperty.create("down_mode", PipeFaceRender.class, PipeFaceRender.VERTICAL));
		FACE_MODES.put(Direction.UP,
				EnumProperty.create("up_mode", PipeFaceRender.class, PipeFaceRender.VERTICAL));
		FACE_MODES.put(Direction.NORTH, EnumProperty.create("north_mode", PipeFaceRender.class));
		FACE_MODES.put(Direction.SOUTH, EnumProperty.create("south_mode", PipeFaceRender.class));
		FACE_MODES.put(Direction.WEST, EnumProperty.create("west_mode", PipeFaceRender.class));
		FACE_MODES.put(Direction.EAST, EnumProperty.create("east_mode", PipeFaceRender.class));
	}

	public ItemPipeBlock(Properties properties) {
		super(properties);
		BlockState state = stateDefinition.any();
		for (EnumProperty<PipeFaceRender> property : FACE_MODES.values()) {
			state = state.setValue(property, PipeFaceRender.DISABLED);
		}
		registerDefaultState(state);
	}

	/**
	 * Which grade this pipe is (MOD-581). A subclass carries the answer in its type rather than a field,
	 * so nothing can lose it: the two grades are separate blocks, exactly as the cable grades are.
	 */
	public PipeTier tier() {
		return PipeTier.BASIC;
	}

	/**
	 * This grade's shape for these six faces. Overridden by the advanced pipe, which has its own
	 * precomputed table — never its own assembly (ADR-023: {@code initCache} asks 20 times per state,
	 * and there are 38 416 states).
	 */
	protected VoxelShape shapeFor(PipeFaceRender down, PipeFaceRender up, PipeFaceRender north,
			PipeFaceRender south, PipeFaceRender west, PipeFaceRender east) {
		return PipeShapes.of(down, up, north, south, west, east);
	}

	@Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		FACE_MODES.values().forEach(builder::add);
	}

	@Override public BlockState getStateForPlacement(BlockPlaceContext context) {
		BlockState state = defaultBlockState();
		for (Direction dir : Direction.values()) {
			state = state.setValue(FACE_MODES.get(dir), visibleRender(context.getLevel(), context.getClickedPos(), dir));
		}
		return state;
	}

	@Override protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess tickAccess,
			BlockPos pos, Direction direction, BlockPos neighbourPos, BlockState neighbourState, RandomSource random) {
		return state.setValue(FACE_MODES.get(direction), visibleRender(level, pos, direction));
	}

	@Override protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock,
			Orientation orientation, boolean movedByPiston) {
		super.neighborChanged(state, level, pos, neighborBlock, orientation, movedByPiston);
		if (level instanceof ServerLevel server) ItemNetworkManager.onNeighbourChanged(server, pos);
	}

	/** Connection contract shared by state refresh and the graph manager. */
	public static boolean shouldConnectTo(LevelReader level, BlockPos pos, Direction direction) {
		if (faceMode(level, pos, direction) == PipeFaceMode.DISABLED) return false;
		if (!hasEndpointCandidate(level, pos, direction)) return false;
		BlockPos neighbour = pos.relative(direction);
		return !(level.getBlockState(neighbour).getBlock() instanceof ItemPipeBlock)
				|| faceMode(level, neighbour, direction.getOpposite()) != PipeFaceMode.DISABLED;
	}

	/**
	 * True when a face touches a configurable inventory or pipe, independent of its current mode.
	 * The wrench uses this to restore a disabled, visually hidden endpoint from a click on the
	 * exposed side of the pipe.
	 *
	 * <p>A face that offers no slots is <b>not</b> a candidate (MOD-234). Every machine in the mod keeps
	 * its front face inert to automation, but the inventory behind it is still a valid port — so a pipe
	 * laid against that face connected, rendered its terminal, registered as an endpoint, and then moved
	 * nothing for ever with no hint anywhere. A player wiring a machine's front to a chest sees a
	 * correct-looking build that does nothing (owner report, 2026-07-26). Refusing the connection makes
	 * the geometry tell the truth: the pipe does not join that face, so the mistake is visible the
	 * moment it is made. Both the rendered connection and the transfer endpoints resolve through here,
	 * so the two cannot disagree.
	 */
	public static boolean hasEndpointCandidate(LevelReader level, BlockPos pos, Direction direction) {
		BlockPos neighbour = pos.relative(direction);
		if (level.getBlockState(neighbour).getBlock() instanceof ItemPipeBlock) return true;
		Direction faceTowardsPipe = direction.getOpposite();
		if (level.getBlockEntity(neighbour) instanceof WorldlyContainer sided
				&& sided.getSlotsForFace(faceTowardsPipe).length == 0) {
			return false;
		}
		return level instanceof Level world
				&& ItemLookup.get().find(world, neighbour, faceTowardsPipe) != null;
	}

	private static PipeFaceMode faceMode(LevelReader level, BlockPos pos, Direction direction) {
		return level.getBlockEntity(pos) instanceof ItemPipeBlockEntity pipe
				? pipe.faceMode(direction) : PipeFaceMode.NEUTRAL;
	}

	/**
	 * What one face draws. A missing neighbour intentionally maps to {@link PipeFaceRender#DISABLED}
	 * without overwriting the player's persistent BE configuration, so reconnecting a chest restores
	 * its selected mode while an unconnected pipe stays visually compact.
	 *
	 * <p>The half-block answer rides along here rather than in a property of its own (MOD-540), which
	 * is why the low arm needs no plumbing beyond this line: every path that keeps a face current —
	 * placement, {@code updateShape}, {@link #refreshConnections} and the once-per-load re-derive in
	 * {@link ItemPipeBlockEntity} — already goes through this method.
	 */
	private static PipeFaceRender visibleRender(LevelReader level, BlockPos pos, Direction direction) {
		if (!shouldConnectTo(level, pos, direction)) {
			return PipeFaceRender.DISABLED;
		}
		boolean low = direction.getAxis().isHorizontal()
				&& HalfBlockNeighbour.isLow(level, pos.relative(direction));
		return PipeFaceRender.of(faceMode(level, pos, direction), low);
	}

	/**
	 * What the given face of this state draws. The blockstate property itself stays private — this is
	 * the read the gametests and any future tooling use, so the six properties keep exactly one owner.
	 */
	public static PipeFaceRender renderAt(BlockState state, Direction direction) {
		return state.getValue(FACE_MODES.get(direction));
	}

	/**
	 * The same state with one face set to {@code render}. Paired with {@link #renderAt} so the six
	 * properties keep a single owner even where a caller needs to write one — today that is the
	 * gametest covering the low-arm branch a future half-block fluid port would take.
	 */
	public static BlockState withRender(BlockState state, Direction direction, PipeFaceRender render) {
		return state.setValue(FACE_MODES.get(direction), render);
	}

	/** Recompute the six baked model faces without recursively dirtying every neighbour network. */
	public static void refreshConnections(Level level, BlockPos pos) {
		BlockState current = level.getBlockState(pos);
		if (!(current.getBlock() instanceof ItemPipeBlock)) return;
		BlockState updated = current;
		for (Direction dir : Direction.values()) {
			updated = updated.setValue(FACE_MODES.get(dir), visibleRender(level, pos, dir));
		}
		if (updated != current) level.setBlock(pos, updated, Block.UPDATE_CLIENTS);
	}

	@Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return shapeFor(renderAt(state, Direction.DOWN), renderAt(state, Direction.UP),
				renderAt(state, Direction.NORTH), renderAt(state, Direction.SOUTH),
				renderAt(state, Direction.WEST), renderAt(state, Direction.EAST));
	}

	// --- filter attachments (MOD-641) --------------------------------------------------------------

	/**
	 * Whether a filter may sit on {@code direction}: a face that touches an inventory, not a joint with
	 * another pipe — a joint is an internal route, nothing enters or leaves the network there, so a filter
	 * on it would never be asked. Same test the network uses to make the face an endpoint.
	 */
	public static boolean isFilterFace(LevelReader level, BlockPos pos, Direction direction) {
		return !(level.getBlockState(pos.relative(direction)).getBlock() instanceof ItemPipeBlock)
				&& hasEndpointCandidate(level, pos, direction);
	}

	/**
	 * The face of the pipe at {@code pos} a click at {@code hit} means, among the faces {@code eligible}
	 * accepts: the clicked face itself when it qualifies, otherwise the qualifying face nearest the hit — an
	 * end touching an inventory is usually hidden by it, so the player clicks the free side of the arm. The
	 * wrench reads a click the same way. {@code null} when no face qualifies.
	 */
	@Nullable
	public static Direction faceNear(Vec3 hit, BlockPos pos, Direction clicked, Predicate<Direction> eligible) {
		if (eligible.test(clicked)) return clicked;
		double x = hit.x - pos.getX();
		double y = hit.y - pos.getY();
		double z = hit.z - pos.getZ();
		Direction nearest = null;
		double best = Double.MAX_VALUE;
		for (Direction candidate : Direction.values()) {
			if (!eligible.test(candidate)) continue;
			double distance = switch (candidate) {
				case DOWN -> y;
				case UP -> 1.0D - y;
				case NORTH -> z;
				case SOUTH -> 1.0D - z;
				case WEST -> x;
				case EAST -> 1.0D - x;
			};
			if (distance < best) {
				best = distance;
				nearest = candidate;
			}
		}
		return nearest;
	}

	/**
	 * An empty hand on a fitted filter (MOD-641): a plain click opens its screen, a sneaking click takes it
	 * off into the inventory with its list. Any item in the main hand — a wrench, another filter — leaves the
	 * click to that item. A click near no filter does nothing, so the pipe stays as inert to an empty hand as
	 * it always was.
	 */
	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
			BlockHitResult hit) {
		if (!player.getMainHandItem().isEmpty() || !(level.getBlockEntity(pos) instanceof ItemPipeBlockEntity pipe)
				|| !pipe.hasAnyFilter()) {
			return InteractionResult.PASS;
		}
		Direction face = faceNear(hit.getLocation(), pos, hit.getDirection(), pipe::hasFilter);
		if (face == null) {
			return InteractionResult.PASS;
		}
		if (!(player instanceof ServerPlayer serverPlayer)) {
			return InteractionResult.SUCCESS;
		}
		if (player.isSecondaryUseActive()) {
			ServerDrops.placeBackInInventory(player, pipe.removeFilter(face));
			level.playSound(null, pos, SoundEvents.COPPER_BULB_TURN_OFF, SoundSource.BLOCKS, 0.6f, 0.9f);
			return InteractionResult.SUCCESS;
		}
		serverPlayer.openMenu(new SimpleMenuProvider(
				(syncId, inventory, p) -> ItemFilterMenu.forPipe(syncId, inventory, pipe, face),
				pipe.filterStack(face).getHoverName()));
		return InteractionResult.SUCCESS;
	}

	@Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new ItemPipeBlockEntity(pos, state); }
	@Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
		super.setPlacedBy(level, pos, state, placer, stack);
		if (level.getBlockEntity(pos) instanceof ItemPipeBlockEntity pipe) pipe.ensureRegistered();
	}
	@Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
			BlockEntityType<T> type) {
		if (level.isClientSide() || type != ModContent.ITEM_PIPE_BE.get()) return null;
		return (world, pos, blockState, entity) -> ((ItemPipeBlockEntity) entity).serverTick(world, pos, blockState);
	}

	/**
	 * The codec Minecraft 26.2 asks every block for: the unit codec of this very instance. 26.2 reads block
	 * codecs only in the datagen block-list report ({@code BlockTypes.CODEC} → {@code BlockListReport},
	 * javap), so nothing at run time decodes a block through it.
	 */
	protected MapCodec<? extends BaseEntityBlock> codec() {
		return MapCodec.unit(this);
	}
}
