package dev.alaindustrial.mixin;

import dev.alaindustrial.journal.JournalService;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * MOD-1049: an advancement was completed, so the Engineer's Journal looks again. The loaders have no common event for
 * it; {@code award} is the one place vanilla completes an advancement, with a single return.
 *
 * <p>{@code award} also runs while the player is still being built (criteria with no conditions, on load). There is no
 * connection yet then and the saved journal is not in place either; the join credits those.
 */
@Mixin(PlayerAdvancements.class)
public abstract class PlayerAdvancementsJournalMixin {

	@Shadow
	private ServerPlayer player;

	@Inject(method = "award", at = @At("RETURN"), require = 1)
	private void alaindustrial$creditJournal(AdvancementHolder holder, String criterion,
			CallbackInfoReturnable<Boolean> cir) {
		if (cir.getReturnValueZ() && player.connection != null
				&& ((PlayerAdvancements) (Object) this).getOrStartProgress(holder).isDone()) {
			JournalService.onAdvancementEarned(player, holder.id());
		}
	}
}
