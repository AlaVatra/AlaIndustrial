package dev.alaindustrial.item.wearable;

import com.mojang.serialization.MapCodec;
import dev.alaindustrial.Industrialization;
import dev.alaindustrial.core.radiation.RadiationMobs;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DispenseBehavior;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Dispenser support for the shielding suit (MOD-535).
 *
 * <p>Vanilla's {@code EquipmentDispenseItemBehavior} equips a villager just fine, but only if the
 * villager stands INSIDE the one block the dispenser faces — and a villager wanders. A player who
 * dispensed a suit at a villager that had stepped half a block aside got the pieces spat on the
 * floor, a bare (and doomed) villager, and later a zombie villager wearing the armor it had picked
 * up: exactly the report that looked like the shielding itself was broken.
 *
 * <p>This behavior widens the target to a 3×3×3 area centred on the facing block and accepts ONLY
 * the mobs the mechanic is FOR — villagers, wandering traders, cows (the same closed list
 * {@link RadiationMobs#isConvertible} keeps). With nobody suitable in range the piece is spat out
 * where the player can see it: a silent fallback onto whoever else happened to be standing at the
 * rig (the player, usually) is how the first live round produced four equip sounds, a bare
 * villager and a "shielding is broken" report. Everything else mirrors vanilla: the slot must be
 * one {@link #takesFromDispenser} accepts (vanilla's {@code canEquipWithDispenser} without its
 * loot-pickup gate, MOD-569), the piece lands via {@code setItemSlot}, a {@code Mob}
 * gets {@code setGuaranteedDrop} + {@code setPersistenceRequired}. The leather equip sound plays on
 * success — now meaning exactly one thing: a convertible mob got the piece.
 *
 * <p>Minecraft 26.4 made dispensing data-driven: an item carries a {@code minecraft:dispense_behavior} component
 * naming a list in the {@code dispense_behavior} datapack registry, and the dispenser runs that list until an
 * entry stops it. The suit pieces name {@link #BEHAVIOR} ({@link #declare}), whose list is this behaviour
 * followed by {@code minecraft:drop_item} ({@code data/alaindustrial/dispense_behavior/shielding_suit.json}): a
 * miss here answers {@code failure()} and the next entry spits the piece out, exactly where the old
 * {@code DefaultDispenseItemBehavior} fallback put it, with the same click and smoke. The behaviour's type
 * {@link #TYPE_ID} is one entry of {@link dev.alaindustrial.registry.ModDispenseBehaviors#TYPES}, replayed into
 * {@code BuiltInRegistries.DISPENSE_BEHAVIOR_TYPE} by every loader.
 */
public final class SuitDispenseBehavior implements DispenseBehavior {

	public static final SuitDispenseBehavior INSTANCE = new SuitDispenseBehavior();
	public static final MapCodec<SuitDispenseBehavior> MAP_CODEC = MapCodec.unit(INSTANCE);
	/** The behaviour type, {@code alaindustrial:shielding_suit_equip}. */
	public static final Identifier TYPE_ID = Industrialization.id("shielding_suit_equip");
	/** The list the four suit pieces dispense with: this behaviour, then {@code minecraft:drop_item}. */
	public static final ResourceKey<List<DispenseBehavior>> BEHAVIOR = ResourceKey.create(
			Registries.DISPENSE_BEHAVIOR, Industrialization.id("shielding_suit"));

	private SuitDispenseBehavior() {
	}

	/** Gives a suit piece the suit's dispense list instead of the vanilla equipment one. */
	public static Item.Properties declare(Item.Properties props) {
		return props.dispensed(BEHAVIOR);
	}

	@Override
	public DispenseBehavior.DispenseResult execute(BlockSource source, ItemStack dispensed) {
		LivingEntity wearer = findWearer(source, dispensed);
		if (wearer == null) {
			return DispenseBehavior.DispenseResult.failure();
		}
		ServerLevel level = source.level();
		EquipmentSlot slot = wearer.getEquipmentSlotForItem(dispensed);
		wearer.setItemSlot(slot, dispensed.split(1));
		if (wearer instanceof Mob mob) {
			mob.setGuaranteedDrop(slot);
			mob.setPersistenceRequired();
		}
		Equippable equippable = dispensed.get(DataComponents.EQUIPPABLE);
		if (equippable != null) {
			equippable.equipSound().ifPresent(sound -> level.playSound(null, wearer.getX(), wearer.getY(),
					wearer.getZ(), sound, SoundSource.NEUTRAL, 1.0f, 1.0f));
		}
		return DispenseBehavior.DispenseResult.success(dispensed);
	}

	@Override
	public MapCodec<SuitDispenseBehavior> codec() {
		return MAP_CODEC;
	}

	/**
	 * Who this dispense lands on, if anybody: a CONVERTIBLE mob only — villager, trader, cow — from
	 * the widened area, closest to the nozzle first. Anything else is a miss: the piece is spat out
	 * where the player can see it, because the first live round taught us what silent fallbacks cost
	 * (vanilla equips only the single facing block; an earlier draft of this behavior accepted any
	 * living entity and quietly dressed the PLAYER standing at the rig while the villager had
	 * wandered off — four equip sounds, a bare villager, and a bug report about broken shielding).
	 */
	private static LivingEntity findWearer(BlockSource source, ItemStack dispensed) {
		ServerLevel level = source.level();
		BlockPos facing = source.pos().relative(source.state().getValue(DispenserBlock.FACING));
		Vec3 centre = Vec3.atCenterOf(facing);
		Vec3 nozzle = Vec3.atCenterOf(source.pos());
		return level.getEntitiesOfClass(Mob.class,
						AABB.ofSize(centre, 3.0, 3.0, 3.0), RadiationMobs::isConvertible).stream()
				.filter(mob -> takesFromDispenser(mob, dispensed))
				.min(Comparator.comparingInt(SuitDispenseBehavior::preference)
						.thenComparing(entity -> entity.distanceToSqr(nozzle)))
				.orElse(null);
	}

	/**
	 * Vanilla's {@code LivingEntity.canEquipWithDispenser} minus its last question (MOD-569): alive, not a
	 * spectator, a dispensable piece the species may wear, and an EMPTY slot — an occupied one is never
	 * overwritten. Vanilla then asks {@code canDispenserEquipIntoSlot}, which {@code Mob} answers with
	 * {@code canPickUpLoot()}: a villager sets that flag in its constructor, a cow never does, so the vanilla
	 * check refused the very livestock this behaviour exists for and the piece fell on the floor. Picking up
	 * loot is not what a suit asks of its wearer, and the species gate is already {@link
	 * RadiationMobs#isConvertible}. Same steps on 26.3 and 26.2 (javap).
	 */
	static boolean takesFromDispenser(Mob mob, ItemStack dispensed) {
		if (!mob.isAlive() || mob.isSpectator()) {
			return false;
		}
		Equippable equippable = dispensed.get(DataComponents.EQUIPPABLE);
		if (equippable == null || !equippable.dispensable()) {
			return false;
		}
		EquipmentSlot slot = equippable.slot();
		return mob.canUseSlot(slot) && equippable.canBeEquippedBy(mob.typeHolder())
				&& mob.getItemBySlot(slot).isEmpty();
	}

	/** Villagers and traders are what the feature is about; cows are the livestock half of it. */
	private static int preference(LivingEntity entity) {
		return entity instanceof AbstractVillager ? 0 : 1;
	}
}
