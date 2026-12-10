package dev.alaindustrial.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.alaindustrial.fluid.ModFluidPhysics;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.EntityFluidInteraction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps the mod's fluids on vanilla's AIR movement path (MOD-495), and keeps a jump in them an ordinary
 * jump (MOD-1059).
 *
 * <p>See {@link ModFluidPhysics} for the full mechanism. Since Minecraft 26.4 vanilla itself treats every
 * fluid as a liquid: {@code isInLiquid()} is true inside any fluid, so {@code shouldTravelInFluid} sends an
 * entity in oil into {@code travelInFluid}, which runs LAVA movement for anything that is not water (on
 * NeoForge, water movement). Up to 26.3 only water and lava did that, and NeoForge alone added its fluid
 * types — so this mixin, written for NeoForge in MOD-495, is now what keeps BOTH loaders on the air path the
 * mod's physics ({@code FluidImmersion}) is built on.
 *
 * <p><b>The jump.</b> 26.4 also turns a held jump inside any fluid deeper than the jump threshold into
 * {@code jumpInLiquid} (a swim stroke, +0.04 a tick) instead of a jump from the ground. Up to 26.3 a modded
 * fluid never did that, and the climb-out speeds of {@code FluidImmersion} are computed from its own
 * ascent impulse alone; adding the stroke on top would make every fluid three times easier to climb out of.
 * So the mod's fluids are taken out of the list of fluids to jump in; water and lava in the same cells stay.
 *
 * <p><b>Why here rather than {@code FluidType#move}.</b> Answering the routing question is one implementation
 * for both loaders and leaves every movement rule to vanilla.
 *
 * <p><b>Why the water/lava guard.</b> An entity can be inside our fluid and inside water at the same time — a
 * flooded shaft, a deposit meeting a spring. Returning false unconditionally would strip water physics in
 * exactly those places, so the override applies only when vanilla's own two fluids are not involved.
 *
 * <p><b>Config note:</b> registered in {@code alaindustrial.mixins.json} ({@code required: true}), unlike the
 * cosmetic MOD-248/MOD-250 injections: without it every deposit moves its waders like lava.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityModFluidTravelMixin {

	@Inject(method = "shouldTravelInFluid", at = @At("HEAD"), cancellable = true)
	private void alaindustrial$modFluidsKeepAirPhysics(FluidState fluidState,
			CallbackInfoReturnable<Boolean> cir) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (self.isInWater() || self.isInLava()) {
			return;
		}
		if (ModFluidPhysics.staysOnAirPath(fluidState.getType())) {
			cir.setReturnValue(false);
		}
	}

	@WrapOperation(method = "aiStep", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/EntityFluidInteraction;getFluidsToJumpIn(D)Ljava/util/List;"))
	private List<Holder<Fluid>> alaindustrial$modFluidsKeepGroundJump(EntityFluidInteraction interaction,
			double threshold, Operation<List<Holder<Fluid>>> original) {
		List<Holder<Fluid>> fluids = original.call(interaction, threshold);
		if (fluids.stream().noneMatch(fluid -> ModFluidPhysics.staysOnAirPath(fluid.value()))) {
			return fluids;
		}
		List<Holder<Fluid>> vanilla = new ArrayList<>(fluids.size());
		for (Holder<Fluid> fluid : fluids) {
			if (!ModFluidPhysics.staysOnAirPath(fluid.value())) {
				vanilla.add(fluid);
			}
		}
		return vanilla;
	}
}
