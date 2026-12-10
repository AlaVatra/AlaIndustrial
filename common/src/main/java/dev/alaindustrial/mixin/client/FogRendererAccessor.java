package dev.alaindustrial.mixin.client;

import java.util.List;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.client.renderer.fog.environment.FogEnvironment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Reaches {@code FogRenderer.FOG_ENVIRONMENTS} so the oil fog can be inserted into it (MOD-248).
 *
 * <p>The field is {@code private static final}. Up to 26.3 it held a mutable {@code ArrayList}, so
 * adding to it was enough; since 26.4 it holds an immutable {@code List.of(...)}, so the list is
 * replaced instead: the getter reads the current list, the {@link Mutable} setter stores a copy with
 * the oil entry inserted. Replacing works on both shapes of the field, so the same code serves every
 * line — see {@code OilFogEnvironment} for why there is no data-driven alternative and why the
 * insertion position matters.
 */
@Mixin(FogRenderer.class)
public interface FogRendererAccessor {

	@Accessor("FOG_ENVIRONMENTS")
	static List<FogEnvironment> alaindustrial$fogEnvironments() {
		throw new AssertionError("mixin accessor not applied");
	}

	@Mutable
	@Accessor("FOG_ENVIRONMENTS")
	static void alaindustrial$setFogEnvironments(List<FogEnvironment> environments) {
		throw new AssertionError("mixin accessor not applied");
	}
}
