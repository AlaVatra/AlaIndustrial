package dev.alaindustrial.advancement;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.alaindustrial.compat.CriterionPlayer;
import java.util.Optional;
import net.minecraft.advancements.triggers.SimpleCriterionTrigger;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

/**
 * Fires when the player reaches a step of the diesel advancement chain (MOD-261): one trigger with a
 * {@code milestone} field, the shape of {@link GeothermalMilestoneTrigger}. The generator burns on its own tick, so
 * the step goes to the player who placed it, while they are online ({@code ModCriteria.fireDieselMilestone}).
 */
public class DieselMilestoneTrigger extends SimpleCriterionTrigger<DieselMilestoneTrigger.TriggerInstance> {

	@Override
	public Codec<TriggerInstance> codec() {
		return TriggerInstance.CODEC;
	}

	/** Called with the step the player just reached. */
	public void trigger(ServerPlayer player, DieselMilestone milestone) {
		trigger(player, instance -> instance.matches(milestone));
	}

	public record TriggerInstance(
			Optional<Holder<LootItemCondition>> player,
			String milestone)
			implements SimpleCriterionTrigger.SimpleInstance {

		public static final Codec<TriggerInstance> CODEC = RecordCodecBuilder.create(i -> i.group(
				CriterionPlayer.FIELD.forGetter(TriggerInstance::player),
				Codec.STRING.fieldOf("milestone").forGetter(TriggerInstance::milestone)
		).apply(i, TriggerInstance::new));

		boolean matches(DieselMilestone actual) {
			// An unreadable name never matches, so a typo in a datapack never hands the step out.
			return DieselMilestone.byId(milestone) == actual;
		}
	}
}
