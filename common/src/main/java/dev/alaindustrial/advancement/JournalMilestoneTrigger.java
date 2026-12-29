package dev.alaindustrial.advancement;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.alaindustrial.compat.CriterionPlayer;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import net.minecraft.advancements.triggers.SimpleCriterionTrigger;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

/**
 * Fires when the player does one of the deeds of the Engineer's Journal (MOD-1048): one trigger with a
 * {@code milestone} field, the shape of {@link DieselMilestoneTrigger}. A machine's deed goes to the player who placed
 * it, while they are online ({@code ModCriteria.fireJournalMilestone}).
 */
public class JournalMilestoneTrigger extends SimpleCriterionTrigger<JournalMilestoneTrigger.TriggerInstance> {

	@Override
	public Codec<TriggerInstance> codec() {
		return TriggerInstance.CODEC;
	}

	/** Called with the deed the player just did. */
	public void trigger(ServerPlayer player, JournalMilestone milestone) {
		trigger(player, milestone, () -> true);
	}

	/**
	 * Called when the player may have done {@code milestone}; {@code proof} decides. It is asked only while the player
	 * still lacks an advancement listening for this deed, so a costly look around a machine stops with the award.
	 */
	public void trigger(ServerPlayer player, JournalMilestone milestone, BooleanSupplier proof) {
		trigger(player, instance -> instance.matches(milestone) && proof.getAsBoolean());
	}

	public record TriggerInstance(
			Optional<Holder<LootItemCondition>> player,
			String milestone)
			implements SimpleCriterionTrigger.SimpleInstance {

		public static final Codec<TriggerInstance> CODEC = RecordCodecBuilder.create(i -> i.group(
				CriterionPlayer.FIELD.forGetter(TriggerInstance::player),
				Codec.STRING.fieldOf("milestone").forGetter(TriggerInstance::milestone)
		).apply(i, TriggerInstance::new));

		boolean matches(JournalMilestone actual) {
			// An unreadable name never matches, so a typo in a datapack never hands the deed out.
			return JournalMilestone.byId(milestone) == actual;
		}
	}
}
