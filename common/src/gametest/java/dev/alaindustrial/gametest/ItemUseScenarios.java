package dev.alaindustrial.gametest;

import dev.alaindustrial.Industrialization;
import dev.alaindustrial.entity.ChestBoatVariants;
import dev.alaindustrial.entity.ModChestBoat;
import dev.alaindustrial.registry.ModContent;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Items whose behaviour Minecraft 26.4 moved into data components or tags (MOD-1059): the repair material of the
 * fluxweave armour, the entity a chest boat item spawns, and what a dispenser does with a spawn egg.
 */
public final class ItemUseScenarios {

	/** This class's world gametests for both loaders (ADR-038); nested so reading them does not initialise it. */
	public static final class Roster {
		public static final List<RosterEntry> ENTRIES = List.of(
				RosterEntry.of(ItemUseScenarios::anvilRepairsFluxweaveWithItsCloth, "item_use_anvil_repairs_fluxweave"),
				RosterEntry.of(ItemUseScenarios::everyChestBoatPlacesItsOwnBoat, "item_use_chest_boats_placed"),
				RosterEntry.of(ItemUseScenarios::dispenserHatchesTheOilSlime, "item_use_dispenser_oil_slime_egg")
						.ticks(60));

		private Roster() {}
	}

	private ItemUseScenarios() {}

	private static final BlockPos CELL = new BlockPos(3, 2, 3);

	/** @implements MOD-1059-ITM01 — an anvil repairs worn fluxweave armour with fluxweave cloth, not with leather */
	public static void anvilRepairsFluxweaveWithItsCloth(GameTestHelper helper) {
		for (String piece : List.of("helmet", "chestplate", "leggings", "boots")) {
			Item armour = BuiltInRegistries.ITEM.getValue(Industrialization.id("fluxweave_" + piece));
			ItemStack worn = new ItemStack(armour);
			worn.setDamageValue(worn.getMaxDamage() - 1);
			ItemStack repaired = anvil(helper, worn, ModContent.FLUXWEAVE_CLOTH.get());
			helper.assertTrue(repaired.is(armour) && repaired.getDamageValue() < worn.getDamageValue(),
					"fluxweave cloth does not repair the " + piece + ": the anvil offers " + repaired);
			helper.assertTrue(anvil(helper, worn, Items.LEATHER).isEmpty(), "leather repairs the " + piece);
		}
		helper.succeed();
	}

	private static ItemStack anvil(GameTestHelper helper, ItemStack worn, Item material) {
		ServerPlayer player = AlaGameTestHelper.survivalPlayer(helper);
		AnvilMenu menu = new AnvilMenu(1, player.getInventory());
		menu.getSlot(AnvilMenu.INPUT_SLOT).set(worn.copy());
		menu.getSlot(AnvilMenu.ADDITIONAL_SLOT).set(new ItemStack(material, 4));
		return menu.getSlot(AnvilMenu.RESULT_SLOT).getItem();
	}

	/**
	 * Every wood and chest pair is used on a water pool as a player does.
	 *
	 * @implements MOD-1059-ITM02 — each chest boat item places the boat of its own id, once, and is used up
	 */
	public static void everyChestBoatPlacesItsOwnBoat(GameTestHelper helper) {
		for (int x = 1; x <= 5; x++) {
			for (int z = 1; z <= 5; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
				boolean rim = x == 1 || x == 5 || z == 1 || z == 5;
				helper.setBlock(new BlockPos(x, 2, z), rim ? Blocks.STONE : Blocks.WATER);
			}
		}
		ServerPlayer player = AlaGameTestHelper.survivalPlayer(helper);
		Vec3 stand = helper.absoluteVec(new Vec3(3.5, 5.0, 3.5));
		player.snapTo(stand.x, stand.y, stand.z, 0.0F, 90.0F);
		AABB pool = new AABB(helper.absolutePos(CELL)).inflate(3.0);
		List<String> wrong = new ArrayList<>();
		for (ChestBoatVariants.Variant variant : ChestBoatVariants.ALL) {
			Item item = BuiltInRegistries.ITEM.getValue(Industrialization.id(variant.id()));
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
			player.gameMode.useItem(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
			List<ModChestBoat> boats = helper.getLevel().getEntitiesOfClass(ModChestBoat.class, pool);
			if (boats.size() != 1 || !player.getMainHandItem().isEmpty()
					|| !BuiltInRegistries.ENTITY_TYPE.getKey(boats.getFirst().getType()).getPath()
							.equals(variant.id())) {
				wrong.add(variant.id() + " -> " + boats);
			}
			boats.forEach(Entity::discard);
		}
		helper.assertTrue(wrong.isEmpty(), wrong.size() + " boat(s) wrong: " + wrong);
		helper.succeed();
	}

	/** @implements MOD-1059-ITM03 — a dispenser with an oil slime egg spawns one oil slime and spends the egg */
	public static void dispenserHatchesTheOilSlime(GameTestHelper helper) {
		helper.setBlock(CELL, Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.UP));
		DispenserBlockEntity dispenser = helper.getBlockEntity(CELL, DispenserBlockEntity.class);
		Item egg = BuiltInRegistries.ITEM.getValue(Industrialization.id("oil_slime_spawn_egg"));
		dispenser.setItem(0, new ItemStack(egg));
		helper.setBlock(CELL.below(), Blocks.REDSTONE_BLOCK);
		helper.runAfterDelay(20, () -> {
			long slimes = helper.getLevel().getEntities((Entity) null, new AABB(helper.absolutePos(CELL)).inflate(4.0),
					entity -> BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType())
							.equals(Industrialization.id("oil_slime"))).size();
			helper.assertTrue(slimes == 1, "expected one oil slime, found " + slimes);
			helper.assertTrue(dispenser.getItem(0).isEmpty(), "the egg is still in the dispenser");
			helper.succeed();
		});
	}
}
