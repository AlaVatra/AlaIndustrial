package dev.alaindustrial.gametest;

import dev.alaindustrial.Industrialization;
import dev.alaindustrial.attachment.PlayerDataCarryOver;
import dev.alaindustrial.journal.JournalProgress;
import dev.alaindustrial.journal.JournalService;
import dev.alaindustrial.journal.JournalState;
import dev.alaindustrial.journal.JournalStore;
import dev.alaindustrial.registry.ModContent;
import dev.alaindustrial.skill.SkillPoints;
import dev.alaindustrial.stats.PlayerModStats;
import dev.alaindustrial.stats.PlayerStatsStore;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The Engineer's Journal on the server (MOD-1049, MOD-1052): an advancement closes its item, a chapter pays once and
 * for ever, and nothing about an old or a newer world loses or repeats that.
 *
 * <p>The advancements are awarded directly; whether the deeds earn them is {@link JournalAdvancementScenarios}. Mock
 * players never fire the join event, so a join is its two steps called by hand, in the roster's order.
 */
public final class JournalProgressScenarios {

	/** The scenarios of this part (MOD-713): the gametest lanes register them from here. */
	public static final class Roster {
		public static final List<RosterEntry> ENTRIES = List.of(
				RosterEntry.of(JournalProgressScenarios::anyOfTheAdvancementsClosesTheItem,
						"mod1049_any_of_the_advancements_closes_the_item"),
				RosterEntry.of(JournalProgressScenarios::workDoneAheadIsCredited,
						"mod1049_work_done_ahead_is_credited"),
				RosterEntry.of(JournalProgressScenarios::anOldWorldIsCreditedOnJoin,
						"mod1049_old_world_is_credited_on_join"),
				RosterEntry.of(JournalProgressScenarios::progressSurvivesDeathAndRelog,
						"mod1049_progress_survives_death_and_relog"),
				RosterEntry.of(JournalProgressScenarios::idsOfANewerBuildAreKept,
						"mod1049_ids_of_a_newer_build_are_kept"),
				RosterEntry.of(JournalProgressScenarios::aPlayerWithNothingEarnedIsUntouched,
						"mod1049_player_with_nothing_earned_is_untouched"),
				RosterEntry.of(JournalProgressScenarios::nothingIsPaidBeforeTheSavedDataIsInPlace,
						"mod1052_nothing_is_paid_before_the_saved_data_is_in_place"),
				RosterEntry.of(JournalProgressScenarios::aFullInventoryDropsTheReward,
						"mod1052_full_inventory_drops_the_reward"),
				RosterEntry.of(JournalProgressScenarios::aDeadPlayerFindsTheRewardOnTheGround,
						"mod1052_dead_player_finds_the_reward_on_the_ground"),
				RosterEntry.of(JournalProgressScenarios::theLastChapterGivesFragments,
						"mod1052_last_chapter_gives_fragments"));

		private Roster() {}
	}

	private JournalProgressScenarios() {}

	private static Item circuit() {
		return ModContent.ELECTRONIC_CIRCUIT.get();
	}

	private static void award(GameTestHelper helper, ServerPlayer player, String... paths) {
		for (String path : paths) {
			AdvancementHolder holder = helper.getLevel().getServer().getAdvancements().get(Industrialization.id(path));
			if (holder == null) {
				throw helper.assertionException("no advancement " + path);
			}
			holder.value().criteria().keySet().forEach(name -> player.getAdvancements().award(holder, name));
		}
	}

	private static void join(ServerPlayer player) {
		PlayerDataCarryOver.applyOnJoin(player);
		JournalService.refresh(player);
	}

	private static void assertState(GameTestHelper helper, ServerPlayer player, Set<String> items,
			Set<String> chapters) {
		helper.assertValueEqual(JournalStore.get(player), new JournalState(items, chapters), "the player's journal");
	}

	/** Circuits lying within reach of the player, and removes them so the next scenario does not find them. */
	private static int onTheGround(GameTestHelper helper, ServerPlayer player, Item item) {
		int count = 0;
		for (ItemEntity entity : helper.getLevel().getEntitiesOfClass(ItemEntity.class,
				player.getBoundingBox().inflate(3))) {
			if (entity.getItem().is(item)) {
				count += entity.getItem().getCount();
				entity.discard();
			}
		}
		return count;
	}

	/** A survival player standing in this test's own cell, so that a drop is told from another test's. */
	private static ServerPlayer player(GameTestHelper helper) {
		ServerPlayer player = AlaGameTestHelper.survivalPlayer(helper);
		player.setPos(helper.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 2, 1.5)));
		return player;
	}

	/**
	 * @implements MOD-1049 — an item with a choice closes by either of its advancements.
	 */
	public static void anyOfTheAdvancementsClosesTheItem(GameTestHelper helper) {
		for (String either : List.of("kok_sagyz_root", "first_oil")) {
			ServerPlayer player = player(helper);
			award(helper, player, either);
			assertState(helper, player, Set.of("rubber_source"), Set.of());
		}
		helper.succeed();
	}

	/**
	 * @implements MOD-1049, MOD-1052 — a milestone of a chapter not yet open is credited and pays nothing; opening it
	 *     closes both chapters at once and pays each once.
	 */
	public static void workDoneAheadIsCredited(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		award(helper, player, "cable_power");
		assertState(helper, player, Set.of("first_machine"), Set.of());
		helper.assertValueEqual(player.getInventory().countItem(circuit()), 0, "circuits before the chapter opened");

		award(helper, player, "first_wire");
		assertState(helper, player, Set.of("first_machine", "copper_cable"), Set.of("record", "first_current"));
		helper.assertValueEqual(player.getInventory().countItem(circuit()), 1, "circuits for the chapter");

		award(helper, player, "wrench_work", "free_power");
		JournalService.refresh(player);
		helper.assertValueEqual(player.getInventory().countItem(circuit()), 1, "circuits after more items");
		helper.succeed();
	}

	/**
	 * @implements MOD-1049, MOD-1052 — a player of a world from before the journal has the advancements and no
	 *     journal data: the join credits them and pays, the next join pays nothing.
	 */
	public static void anOldWorldIsCreditedOnJoin(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		PlayerModStats stats = new PlayerModStats(10L, 7L, 4, Map.of(), 3L, 0L);
		PlayerStatsStore.set(player, stats);
		award(helper, player, "first_wire", "cable_power", "first_circuit", "dust_to_dust");
		CompoundTag old = PlayerDataCarryOverScenarios.save(player);
		withoutJournal(old);
		player.getInventory().clearContent();
		JournalStore.set(player, JournalState.EMPTY);

		PlayerDataCarryOverScenarios.load(player, old);
		player.getInventory().clearContent();
		assertState(helper, player, Set.of(), Set.of());
		join(player);
		assertState(helper, player, Set.of("copper_cable", "first_machine", "circuit", "macerator"),
				Set.of("record", "first_current", "circuit"));
		helper.assertValueEqual(player.getInventory().countItem(circuit()), 1, "circuits for the old world");
		helper.assertValueEqual(player.getInventory().countItem(ModContent.KOK_SAGYZ_SEEDS.get()), 4, "seeds");
		helper.assertValueEqual(PlayerStatsStore.get(player), stats, "the stats beside the journal");

		join(player);
		helper.assertValueEqual(player.getInventory().countItem(circuit()), 1, "circuits after the second join");
		helper.succeed();
	}

	/** Takes the journal out of every carrier of player data, however deep it sits. */
	private static void withoutJournal(CompoundTag tag) {
		tag.remove("player_journal");
		tag.remove("alaindustrial:player_journal");
		for (String key : List.copyOf(tag.keySet())) {
			tag.getCompound(key).ifPresent(JournalProgressScenarios::withoutJournal);
		}
	}

	/**
	 * @implements MOD-1049, MOD-1052 — the progress is there after a respawn and after a relog, and the chapters it
	 *     holds are not paid again though the advancements are earned anew.
	 */
	public static void progressSurvivesDeathAndRelog(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		award(helper, player, "first_wire", "cable_power");
		JournalState state = JournalStore.get(player);

		ServerPlayer relogged = player(helper);
		CompoundTag saved = PlayerDataCarryOverScenarios.save(player);
		saved.remove("UUID");
		PlayerDataCarryOverScenarios.load(relogged, saved);
		relogged.getInventory().clearContent();
		join(relogged);
		helper.assertValueEqual(JournalStore.get(relogged), state, "the journal after a relog");
		award(helper, relogged, "first_wire", "cable_power");
		JournalService.refresh(relogged);
		helper.assertValueEqual(relogged.getInventory().countItem(circuit()), 0, "circuits paid again");

		player.setHealth(0);
		ServerPlayer respawned = helper.getLevel().getServer().getPlayerList().respawn(player, false,
				net.minecraft.world.entity.Entity.RemovalReason.KILLED);
		helper.assertValueEqual(JournalStore.get(respawned), state, "the journal after a death");
		JournalService.refresh(respawned);
		helper.assertValueEqual(respawned.getInventory().countItem(circuit()), 0, "circuits after a death");
		helper.succeed();
	}

	/**
	 * @implements MOD-1049 — ids this build does not know stay in the save through a credit; the packet leaves
	 *     them out.
	 */
	public static void idsOfANewerBuildAreKept(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		JournalStore.set(player, new JournalState(Set.of("from_a_newer_build"), Set.of("newer_chapter")));
		award(helper, player, "wooden_gear");
		assertState(helper, player, Set.of("from_a_newer_build", "wooden_gear"), Set.of("newer_chapter"));

		RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(),
				helper.getLevel().registryAccess());
		JournalProgress.STREAM_CODEC.encode(buffer, new JournalProgress(JournalStore.get(player)));
		helper.assertValueEqual(JournalProgress.STREAM_CODEC.decode(buffer),
				new JournalProgress(new JournalState(Set.of("wooden_gear"), Set.of())), "what the client is sent");
		helper.succeed();
	}

	/**
	 * @implements MOD-1049 — looking writes nothing: the very same value is there after a join with nothing earned.
	 */
	public static void aPlayerWithNothingEarnedIsUntouched(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		JournalState set = new JournalState(Set.of("wooden_gear"), Set.of());
		JournalStore.set(player, set);
		join(player);
		if (JournalStore.get(player) != set) {
			helper.fail("a refresh with nothing new replaced the player's journal, and so synced it");
			return;
		}
		helper.succeed();
	}

	/**
	 * @implements MOD-1052 — between the load and the join an earned advancement pays nothing: the value about to
	 *     land would erase the record of it. The join then finds the chapter closed long ago.
	 */
	public static void nothingIsPaidBeforeTheSavedDataIsInPlace(GameTestHelper helper) {
		ServerPlayer source = player(helper);
		award(helper, source, "first_wire", "cable_power");
		CompoundTag saved = PlayerDataCarryOverScenarios.save(source);
		saved.remove("UUID");

		ServerPlayer player = player(helper);
		PlayerDataCarryOverScenarios.load(player, saved);
		JournalStore.set(player, JournalState.EMPTY);
		player.getInventory().clearContent();
		award(helper, player, "first_wire", "cable_power");
		helper.assertValueEqual(player.getInventory().countItem(circuit()), 0, "circuits before the join");
		join(player);
		helper.assertValueEqual(player.getInventory().countItem(circuit()), 0, "circuits after the join");
		helper.assertValueEqual(JournalStore.get(player), JournalStore.get(source), "the journal after the join");
		helper.succeed();
	}

	/**
	 * @implements MOD-1052 — no room for the reward: it lies at the player's feet.
	 */
	public static void aFullInventoryDropsTheReward(GameTestHelper helper) {
		for (boolean creative : new boolean[] {false, true}) {
			ServerPlayer player = player(helper);
			player.getAbilities().instabuild = creative;
			for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
				player.getInventory().setItem(slot, new ItemStack(Items.DIRT, 64));
			}
			award(helper, player, "first_wire", "cable_power");
			helper.assertValueEqual(player.getInventory().countItem(circuit()), 0, "circuits in a full inventory");
			helper.assertValueEqual(onTheGround(helper, player, circuit()), 1,
					"circuits on the ground, creative=" + creative);
		}
		helper.succeed();
	}

	/**
	 * @implements MOD-1052 — the inventory of a dead player is about to be emptied, so the reward goes to the ground.
	 */
	public static void aDeadPlayerFindsTheRewardOnTheGround(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.setHealth(0);
		award(helper, player, "first_wire", "cable_power");
		helper.assertValueEqual(player.getInventory().countItem(circuit()), 0, "circuits in a dead player's inventory");
		helper.assertValueEqual(onTheGround(helper, player, circuit()), 1, "circuits on the ground");
		helper.succeed();
	}

	/**
	 * @implements MOD-1052 — closing the last chapter adds three Ala-Fragments to those of the level, and no level.
	 */
	public static void theLastChapterGivesFragments(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		PlayerModStats stats = new PlayerModStats(0L, 0L, 2, Map.of(), 0L, 0L);
		PlayerStatsStore.set(player, stats);
		award(helper, player, "first_wire", "cable_power", "first_circuit", "dust_to_dust", "cable_insulation",
				"advanced_circuit");
		helper.assertValueEqual(SkillPoints.earned(stats, JournalStore.get(player)), 1, "Fragments before the chapter");
		award(helper, player, "mv_storage");
		helper.assertValueEqual(SkillPoints.earned(PlayerStatsStore.get(player), JournalStore.get(player)), 4,
				"Fragments after the chapter");
		helper.assertValueEqual(PlayerStatsStore.get(player), stats, "the level's own stats");
		helper.succeed();
	}
}
