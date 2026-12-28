package dev.alaindustrial.gametest;

import dev.alaindustrial.block.HorizontalMachineBlock;
import dev.alaindustrial.block.entity.BatteryBoxBlockEntity;
import dev.alaindustrial.block.entity.CreativeEnergySinkBlockEntity;
import dev.alaindustrial.block.entity.CreativeEnergySourceBlockEntity;
import dev.alaindustrial.block.entity.GeneratorBlockEntity;
import dev.alaindustrial.core.energy.EnergyTransactions;
import dev.alaindustrial.menu.CreativeEnergySinkMenu;
import dev.alaindustrial.registry.ModContent;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.TagValueInput;

/**
 * Scenarios for the Creative Energy Sink (MOD-1016).
 *
 * <p>The delivery tests let the world tick by itself instead of driving the blocks by hand: the sink's limit is per
 * game tick, and a hand-driven rig runs many block ticks inside one.
 */
public final class CreativeEnergySinkScenarios {

	/** This class's world gametests for every loader (ADR-038); nested so reading them does not initialise it. */
	public static final class Roster {
		public static final List<RosterEntry> ENTRIES = List.of(
				RosterEntry.of(CreativeEnergySinkScenarios::everyFaceTakesEnergy, "creative_sink_every_face")
						.ticks(120),
				RosterEntry.of(CreativeEnergySinkScenarios::takesFromCableGeneratorAndBattery,
						"creative_sink_cable_generator_battery").ticks(120),
				RosterEntry.of(CreativeEnergySinkScenarios::oneLimitForAllFaces,
						"creative_sink_one_limit_for_all_faces").ticks(120),
				RosterEntry.of(CreativeEnergySinkScenarios::limitHoldsWithinOneTick,
						"creative_sink_limit_within_one_tick"),
				RosterEntry.of(CreativeEnergySinkScenarios::noLimitTakesPastInt, "creative_sink_no_limit_past_int"),
				RosterEntry.of(CreativeEnergySinkScenarios::servedAsMachineBeforeStorage,
						"creative_sink_served_before_storage").ticks(120),
				RosterEntry.of(CreativeEnergySinkScenarios::windowShowsBigNumbers, "creative_sink_window_big_numbers"),
				RosterEntry.of(CreativeEnergySinkScenarios::serverChecksButtons, "creative_sink_server_checks_buttons"),
				RosterEntry.of(CreativeEnergySinkScenarios::settingsAndTotalSurviveReload,
						"creative_sink_survives_reload"),
				RosterEntry.of(CreativeEnergySinkScenarios::notObtainableInSurvival,
						"creative_sink_not_obtainable_in_survival"));

		private Roster() {}
	}

	private CreativeEnergySinkScenarios() {}

	private static final BlockPos SINK = new BlockPos(3, 3, 3);

	private static CreativeEnergySinkBlockEntity placeSink(GameTestHelper helper, BlockPos pos) {
		helper.setBlock(pos, ModContent.CREATIVE_ENERGY_SINK.get());
		return helper.getBlockEntity(pos, CreativeEnergySinkBlockEntity.class);
	}

	private static CreativeEnergySourceBlockEntity placeSource(GameTestHelper helper, BlockPos pos, int output) {
		helper.setBlock(pos, ModContent.CREATIVE_ENERGY_SOURCE.get());
		CreativeEnergySourceBlockEntity source = helper.getBlockEntity(pos, CreativeEnergySourceBlockEntity.class);
		source.setOutputLimit(output);
		return source;
	}

	/** Offer {@code eu} at {@code face} in a committed transaction; what the sink took. */
	private static long offer(CreativeEnergySinkBlockEntity sink, Direction face, long eu) {
		long[] taken = new long[1];
		EnergyTransactions.get().runCommitting(txn -> taken[0] = sink.energyPort(face).insert(eu, txn));
		return taken[0];
	}

	/**
	 * A source set against each face in turn delivers through it, and the sink goes on taking.
	 *
	 * @implements IT-1016-FAC — every one of the six faces takes energy.
	 */
	public static void everyFaceTakesEnergy(GameTestHelper helper) {
		CreativeEnergySinkBlockEntity sink = placeSink(helper, SINK);
		GameTestSequence sequence = helper.startSequence();
		for (Direction face : Direction.values()) {
			sequence.thenExecute(() -> {
				sink.resetTotal();
				placeSource(helper, SINK.relative(face), 64);
			}).thenIdle(6).thenExecute(() -> {
				helper.assertTrue(sink.getTotalIntake() >= 64L * 3,
						"nothing like 64 EU/t came in through " + face + ": " + sink.getTotalIntake()
								+ " EU in 6 ticks");
				helper.setBlock(SINK.relative(face), Blocks.AIR);
			}).thenIdle(3);
		}
		sequence.thenSucceed();
	}

	/**
	 * Three sinks, each fed by one of: a cable line, a burning generator, a battery box. All three still take energy
	 * at the end of the run, so none has filled up, and each is lit.
	 *
	 * @implements IT-1016-SRC — a cable, a generator and a battery box all feed the sink, and it never fills.
	 */
	public static void takesFromCableGeneratorAndBattery(GameTestHelper helper) {
		BlockPos byCable = new BlockPos(5, 2, 1);
		placeSource(helper, new BlockPos(1, 2, 1), 128);
		for (int x = 2; x < 5; x++) {
			helper.setBlock(new BlockPos(x, 2, 1), ModContent.ELECTRUM_CABLE.get());
		}
		BlockPos byGenerator = new BlockPos(2, 2, 3);
		BlockPos generator = new BlockPos(1, 2, 3);
		helper.setBlock(generator, ModContent.GENERATOR.get().defaultBlockState()
				.setValue(HorizontalMachineBlock.FACING, Direction.WEST));
		helper.getBlockEntity(generator, GeneratorBlockEntity.class).setItem(0, new ItemStack(Items.COAL, 8));
		BlockPos byBattery = new BlockPos(2, 2, 5);
		BlockPos battery = new BlockPos(1, 2, 5);
		// A battery box gives out through its back only.
		helper.setBlock(battery, ModContent.BATTERY_BOX.get().defaultBlockState()
				.setValue(HorizontalMachineBlock.FACING, Direction.WEST));
		var charge = helper.getBlockEntity(battery, BatteryBoxBlockEntity.class).getEnergyStorage();
		charge.setAmountUntracked(charge.getCapacity());

		List<BlockPos> sinks = List.of(byCable, byGenerator, byBattery);
		sinks.forEach(pos -> placeSink(helper, pos));
		helper.startSequence().thenIdle(80).thenExecute(() -> {
			for (BlockPos pos : sinks) {
				CreativeEnergySinkBlockEntity sink = helper.getBlockEntity(pos, CreativeEnergySinkBlockEntity.class);
				helper.assertTrue(sink.getTotalIntake() > 0, "the sink at " + pos + " took nothing");
				helper.assertTrue(sink.getCurrentIntake() > 0, "the sink at " + pos + " stopped taking after "
						+ sink.getTotalIntake() + " EU");
				helper.assertTrue(helper.getBlockState(pos).getValue(BlockStateProperties.LIT),
						"the sink at " + pos + " works and is not lit");
			}
		}).thenSucceed();
	}

	/**
	 * Five sources against the sink and a cable line into its sixth face, 512 EU/t each: with a limit of 100 the
	 * block takes exactly 100 in every tick, with the limit off all that is offered.
	 *
	 * @implements IT-1016-LIM — the limit is one for the block and the tick, whatever the number of faces.
	 */
	public static void oneLimitForAllFaces(GameTestHelper helper) {
		CreativeEnergySinkBlockEntity sink = placeSink(helper, SINK);
		sink.setLimit(100);
		for (Direction face : Direction.values()) {
			BlockPos beside = SINK.relative(face);
			if (face == Direction.EAST) {
				helper.setBlock(beside, ModContent.ELECTRUM_CABLE.get());
				placeSource(helper, beside.relative(face), 512);
			} else {
				placeSource(helper, beside, 512);
			}
		}
		GameTestSequence sequence = helper.startSequence().thenIdle(10);
		for (int i = 0; i < 20; i++) {
			sequence.thenExecute(() -> helper.assertTrue(sink.getCurrentIntake() == 100L,
					"six feeds and a limit of 100: the last tick took " + sink.getCurrentIntake())).thenIdle(1);
		}
		sequence.thenExecute(() -> sink.setLimited(false)).thenIdle(10)
				.thenExecute(() -> helper.assertTrue(sink.getCurrentIntake() >= 5L * 512L,
						"without a limit five sources of 512 EU/t alone give 2560, the last tick took "
								+ sink.getCurrentIntake()))
				.thenExecute(() -> sink.setLimit(0)).thenIdle(3)
				.thenExecute(() -> helper.assertTrue(sink.getCurrentIntake() == 0L,
						"a limit of 0 must take nothing, the last tick took " + sink.getCurrentIntake()))
				.thenSucceed();
	}

	/**
	 * Within one game tick the budget is spent once: by offers at different faces, across the block's own tick, and
	 * not by a rolled-back dry run.
	 *
	 * @implements IT-1016-TCK — a tick of the block in the middle of a game tick gives no second budget.
	 */
	public static void limitHoldsWithinOneTick(GameTestHelper helper) {
		CreativeEnergySinkBlockEntity sink = placeSink(helper, SINK);
		sink.setLimit(100);
		long dry = EnergyTransactions.get().simulate(txn -> sink.energyPort(Direction.UP).insert(Long.MAX_VALUE, txn));
		helper.assertTrue(dry == 100L, "a dry run must offer the whole limit, offers " + dry);
		long first = offer(sink, Direction.UP, 70);
		EnergyScenarioSupport.tick(helper, sink);
		long second = offer(sink, Direction.DOWN, 70);
		EnergyScenarioSupport.tick(helper, sink);
		long third = offer(sink, Direction.NORTH, 70);
		helper.assertTrue(first == 70L && second == 30L && third == 0L,
				"limit 100, three offers of 70 in one game tick: took " + first + ", " + second + ", " + third);
		helper.succeed();
	}

	/**
	 * Without a limit the block takes more than an int in one tick, and what it promises stays finite, so the
	 * network's sum over many sinks cannot overflow.
	 *
	 * @implements IT-1016-INF — no limit is a finite number far past int; the total keeps it exactly.
	 */
	public static void noLimitTakesPastInt(GameTestHelper helper) {
		CreativeEnergySinkBlockEntity sink = placeSink(helper, SINK);
		sink.setLimited(false);
		long room = EnergyTransactions.get().simulate(txn -> sink.energyPort(Direction.UP).insert(Long.MAX_VALUE, txn));
		helper.assertTrue(room == CreativeEnergySinkBlockEntity.NO_LIMIT, "no limit offers " + room);
		helper.assertTrue(sink.perTickDemand() == room,
				"the need " + sink.perTickDemand() + " is not the room " + room);
		helper.assertTrue(Math.multiplyExact(room, 1_000_000L) > 0, "a million sinks must not overflow a sum");
		long offered = 3_000_000_000L;
		helper.assertTrue(offer(sink, Direction.UP, offered) == offered, "an offer past int was not taken whole");
		helper.runAfterDelay(2, () -> {
			helper.assertTrue(sink.getTotalIntake() == offered, "the total must be " + offered + ", is "
					+ sink.getTotalIntake());
			helper.succeed();
		});
	}

	/**
	 * A line with too little for both: the sink's known need comes before the battery box, though the box is nearer.
	 *
	 * @implements IT-1016-DEM — the line serves the sink as a machine (ADR-049), ahead of a nearer store.
	 */
	public static void servedAsMachineBeforeStorage(GameTestHelper helper) {
		placeSource(helper, new BlockPos(1, 2, 2), 100);
		for (int x = 2; x < 6; x++) {
			helper.setBlock(new BlockPos(x, 2, 2), ModContent.ELECTRUM_CABLE.get());
		}
		BlockPos box = new BlockPos(3, 2, 3);
		helper.setBlock(box, ModContent.BATTERY_BOX.get().defaultBlockState()
				.setValue(HorizontalMachineBlock.FACING, Direction.NORTH));
		CreativeEnergySinkBlockEntity sink = placeSink(helper, new BlockPos(6, 2, 2));
		helper.assertTrue(!sink.isEnergyStorageSink() && sink.perTickDemand() == sink.getLimit(),
				"the sink must be a consumer with a known need, reports " + sink.perTickDemand());
		var stored = helper.getBlockEntity(box, BatteryBoxBlockEntity.class).getEnergyStorage();
		long[] before = new long[1];
		helper.startSequence().thenIdle(30)
				.thenExecute(() -> before[0] = stored.getAmount()).thenIdle(40)
				.thenExecute(() -> {
					helper.assertTrue(sink.getAverageIntake() > 50, "the sink gets " + sink.getAverageIntake()
							+ " EU/t of the line's 100");
					helper.assertTrue(stored.getAmount() == before[0], "the box took "
							+ (stored.getAmount() - before[0]) + " EU while the sink still wanted more");
				})
				// The other way round: with the sink asking for nothing the same box does charge.
				.thenExecute(() -> sink.setLimit(0)).thenIdle(20)
				.thenExecute(() -> helper.assertTrue(stored.getAmount() > before[0],
						"the box never charges on this rig, so the check above proves nothing"))
				.thenSucceed();
	}

	/**
	 * The menu shows rates and a total past int. The values go from the server menu to the client one through
	 * {@link MenuWire}, which cuts every data slot to the packet's 16 bits.
	 *
	 * @implements IT-1016-WIN — the window's numbers survive the wire around 2^31 and 2^32 and up to the largest
	 *     long; reset clears the total.
	 */
	public static void windowShowsBigNumbers(GameTestHelper helper) {
		CreativeEnergySinkBlockEntity sink = placeSink(helper, SINK);
		sink.setLimited(false);
		long offered = 123_456_789_012L;
		offer(sink, Direction.UP, offered);
		// The next game tick closes the one the energy came in; the readouts are of closed ticks.
		helper.runAfterDelay(1, () -> {
			EnergyScenarioSupport.tick(helper, sink);
			ServerPlayer player = (ServerPlayer) helper.makeMockServerPlayer(GameType.CREATIVE);
			CreativeEnergySinkMenu client = openWindow(helper, sink, player);
			helper.assertTrue(client.getTotalIntake() == offered, "the window shows a total of "
					+ client.getTotalIntake() + ", the block took " + offered);
			helper.assertTrue(client.getCurrentIntake() == sink.getCurrentIntake()
					&& client.getAverageIntake() == sink.getAverageIntake()
					&& sink.getCurrentIntake() > 1L << 32 && sink.getAverageIntake() > 1L << 32,
					"the window shows " + client.getCurrentIntake() + " now and " + client.getAverageIntake()
							+ " on average, the block " + sink.getCurrentIntake() + " and " + sink.getAverageIntake());
			helper.assertTrue(!client.isLimited(), "the window shows a limit that is off");

			helper.assertTrue(serverMenu(helper, sink, player).clickMenuButton(player,
					CreativeEnergySinkMenu.BUTTON_RESET), "reset refused");
			long afterReset = openWindow(helper, sink, player).getTotalIntake();
			helper.assertTrue(afterReset == 0L, "after the reset the total is " + afterReset);

			RegistryAccess registries = helper.getLevel().registryAccess();
			CompoundTag tag = sink.saveCustomOnly(registries);
			for (long total : new long[] {32_768L, 65_536L, Integer.MAX_VALUE, 1L << 31, 3_000_000_000L,
					(1L << 32) - 1, 1L << 32, (1L << 32) + 40_000L, Long.MAX_VALUE}) {
				tag.putLong("Total", total);
				sink.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, registries, tag));
				long shown = openWindow(helper, sink, player).getTotalIntake();
				helper.assertTrue(shown == total, "a total of " + total + " is shown as " + shown);
			}
			helper.succeed();
		});
	}

	private static CreativeEnergySinkMenu serverMenu(GameTestHelper helper, CreativeEnergySinkBlockEntity sink,
			ServerPlayer player) {
		return new CreativeEnergySinkMenu(1, player.getInventory(), sink,
				ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(SINK)));
	}

	/** The client's menu after the server opened the sink's window for {@code player}. */
	private static CreativeEnergySinkMenu openWindow(GameTestHelper helper, CreativeEnergySinkBlockEntity sink,
			ServerPlayer player) {
		CreativeEnergySinkMenu client = new CreativeEnergySinkMenu(1, player.getInventory());
		MenuWire.open(serverMenu(helper, sink, player), client);
		return client;
	}

	/**
	 * The server takes only the buttons it knows, and only from a server player's menu; every number of the scale can
	 * be asked for and none past it.
	 *
	 * @implements IT-1016-BTN — ids off the list change nothing, the limit stays on its scale.
	 */
	public static void serverChecksButtons(GameTestHelper helper) {
		CreativeEnergySinkBlockEntity sink = placeSink(helper, SINK);
		ServerPlayer player = (ServerPlayer) helper.makeMockServerPlayer(GameType.CREATIVE);
		CreativeEnergySinkMenu menu = serverMenu(helper, sink, player);
		int max = CreativeEnergySinkBlockEntity.MAX_LIMIT;
		int base = CreativeEnergySinkMenu.LIMIT_BASE;
		int before = sink.getLimit();
		for (int id : new int[] {-1, 5, base - 1, base + max + 1, Integer.MAX_VALUE, Integer.MIN_VALUE}) {
			helper.assertTrue(!menu.clickMenuButton(player, id), "button " + id + " was accepted");
			helper.assertTrue(sink.getLimit() == before && sink.isLimited(), "button " + id + " changed the settings");
		}
		for (int eu : new int[] {0, 1, 333, max}) {
			helper.assertTrue(menu.clickMenuButton(player, base + eu) && sink.getLimit() == eu,
					"asked for " + eu + " EU/t, set " + sink.getLimit());
		}
		menu.clickMenuButton(player, CreativeEnergySinkMenu.BUTTON_TOGGLE);
		helper.assertTrue(!sink.isLimited() && sink.effectiveLimit() == CreativeEnergySinkBlockEntity.NO_LIMIT,
				"the switch did not lift the limit");
		menu.clickMenuButton(player, CreativeEnergySinkMenu.BUTTON_PRESET_LV);
		helper.assertTrue(sink.isLimited() && sink.getLimit() == 32, "the LV preset gives " + sink.getLimit());
		sink.setLimit(Integer.MAX_VALUE);
		helper.assertTrue(sink.getLimit() == max, "the block itself must clamp, holds " + sink.getLimit());
		helper.succeed();
	}

	/**
	 * Limit, switch and total come back from a save, and so does the energy taken in the very tick of the save.
	 *
	 * @implements IT-1016-SAV — settings and total survive a save, with nothing lost or counted twice.
	 */
	public static void settingsAndTotalSurviveReload(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		RegistryAccess registries = level.registryAccess();
		CreativeEnergySinkBlockEntity sink = placeSink(helper, SINK);
		sink.setLimit(288);
		sink.setLimited(false);
		long offered = 5_000_000_000L;
		offer(sink, Direction.UP, offered);

		CompoundTag tag = sink.saveCustomOnly(registries);
		BlockPos abs = helper.absolutePos(SINK);
		CreativeEnergySinkBlockEntity restored = new CreativeEnergySinkBlockEntity(abs, level.getBlockState(abs));
		restored.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, registries, tag));
		helper.assertTrue(!restored.isLimited() && restored.getLimit() == 288,
				"round trip: limited " + restored.isLimited() + ", limit " + restored.getLimit());
		// Booked by the first touch after the load, and once only.
		restored.setLevel(level);
		for (int touch = 0; touch < 2; touch++) {
			EnergyTransactions.get().simulate(txn -> restored.energyPort(Direction.UP).insert(1L, txn));
			helper.assertTrue(restored.getTotalIntake() == offered && restored.getEnergyStorage().getAmount() == 0L,
					"round trip: total " + restored.getTotalIntake() + " of " + offered + ", still held "
							+ restored.getEnergyStorage().getAmount());
		}

		CompoundTag bad = sink.saveCustomOnly(registries);
		bad.putInt("Limit", -5);
		bad.putLong("Total", -5L);
		bad.putLong("Energy", 0L);
		restored.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, registries, bad));
		helper.assertTrue(restored.getLimit() == 0 && restored.getTotalIntake() == 0L,
				"a damaged save must read as zeros, reads " + restored.getLimit() + ", " + restored.getTotalIntake());
		helper.succeed();
	}

	/**
	 * No loaded recipe yields the block, no pickaxe digs it and it drops nothing.
	 *
	 * @implements IT-1016-NOS — a survival player can neither craft, mine nor get the block as a drop.
	 */
	public static void notObtainableInSurvival(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ItemStack expected = new ItemStack(ModContent.CREATIVE_ENERGY_SINK_ITEM.get());
		ContextMap context = SlotDisplayContext.fromLevel(level);
		for (RecipeHolder<?> holder : level.getServer().getRecipeManager().getRecipes()) {
			for (RecipeDisplay display : holder.value().display()) {
				for (ItemStack result : display.result().resolveForStacks(context)) {
					helper.assertTrue(result.isEmpty() || !ItemStack.isSameItem(result, expected),
							"recipe " + holder.id() + " yields the creative energy sink");
				}
			}
		}
		placeSink(helper, SINK);
		BlockPos abs = helper.absolutePos(SINK);
		BlockState state = level.getBlockState(abs);
		ServerPlayer player = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
		ItemStack pickaxe = new ItemStack(Items.NETHERITE_PICKAXE);
		player.getInventory().setItem(player.getInventory().getSelectedSlot(), pickaxe);
		float progress = state.getDestroyProgress(player, level, abs);
		helper.assertTrue(progress <= 0.0F, "a survival player digs the sink at " + progress + " a tick");
		List<ItemStack> drops = Block.getDrops(state, level, abs, level.getBlockEntity(abs), player, pickaxe);
		helper.assertTrue(drops.isEmpty(), "the sink drops " + drops);
		helper.succeed();
	}
}
