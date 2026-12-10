package dev.alaindustrial.core.neoforge;

import dev.alaindustrial.fluid.FluidImmersion;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingBreatheEvent;

/**
 * Air comes back in the mod's harmless fluids on NeoForge as it does on Fabric (MOD-1059, golden rule 6).
 *
 * <p>Vanilla's {@code LivingEntity#baseTick} drains air only while the eyes are in water and refills it everywhere
 * else, so on Fabric a head in diesel, fuel oil, biofuel, nutrient solution or honey gets its air back, four points a
 * tick. NeoForge replaces that block with {@code CommonHooks.onLivingBreathe}: any non-empty fluid at the eyes is
 * "not air", and a fluid the entity cannot drown in keeps it from drowning but sets the refill to zero — the air bar
 * froze in those fluids instead (on 26.3 as well, through {@code FluidType.isAir}). Crude oil, the one fluid of
 * the mod that drowns, is left to NeoForge on both counts.
 *
 * <p>This listener gives the refill back when the entity can breathe, NeoForge zeroed the refill, and the eyes are
 * in one of the mod's fluids whose profile does not drown ({@link FluidImmersion#atEyes}, the test the Fabric
 * drowning mixin uses too). The amount is vanilla's {@code LivingEntity#increaseAirSupply} step — plus four,
 * capped at the maximum — which no vanilla subclass overrides; the method is protected, so it is restated here.
 */
public final class NeoForgeFluidBreathing {

	/** Vanilla's per-tick refill, {@code LivingEntity#increaseAirSupply}. */
	static final int VANILLA_REFILL = 4;

	private NeoForgeFluidBreathing() {
	}

	/** Adds the listener to the game bus; called once by the NeoForge entry point. */
	public static void install() {
		NeoForge.EVENT_BUS.addListener(NeoForgeFluidBreathing::onBreathe);
	}

	private static void onBreathe(LivingBreatheEvent event) {
		if (!event.canBreathe() || event.getRefillAirAmount() > 0) {
			return;
		}
		LivingEntity entity = event.getEntity();
		FluidImmersion profile = FluidImmersion.atEyes(entity);
		if (profile == null || profile.drowns()) {
			return;
		}
		int air = entity.getAirSupply();
		event.setRefillAirAmount(Math.min(air + VANILLA_REFILL, entity.getMaxAirSupply()) - air);
	}
}
