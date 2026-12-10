package dev.alaindustrial.fluid;

import dev.alaindustrial.Industrialization;
import dev.alaindustrial.registry.ModFluidsManifest;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import org.jspecify.annotations.Nullable;

/**
 * The fluid ids a world saved before Minecraft 26.4 may hold that no longer exist (MOD-1059).
 *
 * <p>Up to 26.3 every world fluid was two registered fluids, {@code alaindustrial:oil} and
 * {@code alaindustrial:flowing_oil}; 26.4 keeps one fluid per liquid and puts "flowing" in its state. An old
 * world still names the flowing ids: a scheduled fluid tick in a chunk ({@code fluid_ticks}), a tank or a pipe
 * that stored its fluid by id, an item whose fluid component names one, and Fabric's record of the content a
 * world was saved with. Mojang renames its own two ({@code minecraft:flowing_water}, {@code flowing_lava}) with
 * a DataFixer, but only in the chunk's fluid ticks — not inside the mod's tanks, pipes or item components, which
 * may hold them as well. A mod has no DataFixer, so the fluid registry itself reads each legacy id, the mod's
 * six and vanilla's two, as the fluid it became ({@code RegistryLegacyFluidIdMixin}), on both loaders, wherever
 * the id is looked up.
 *
 * <p>The block states need nothing: a liquid block keeps its {@code level} property 0–15 with the same meaning
 * on 26.4, and a fluid state is never saved, it is derived from the block.
 */
public final class LegacyFluidIds {
	private static final String FLOWING_PREFIX = "flowing_";

	private LegacyFluidIds() {
	}

	/** Built on first use, after the mod's classes are loaded — never from a registry's own initialisation. */
	private static final class Table {
		static final Map<Identifier, Identifier> CURRENT = build();

		private static Map<Identifier, Identifier> build() {
			Map<Identifier, Identifier> current = new HashMap<>();
			current.put(Identifier.withDefaultNamespace("flowing_water"), Identifier.withDefaultNamespace("water"));
			current.put(Identifier.withDefaultNamespace("flowing_lava"), Identifier.withDefaultNamespace("lava"));
			for (ModFluidsManifest.FluidDef<?> def : ModFluidsManifest.FLUIDS) {
				if (def.flowingId() != null) {
					current.put(Industrialization.id(def.flowingId()), Industrialization.id(def.id()));
				}
			}
			return Map.copyOf(current);
		}
	}

	/**
	 * The fluid id {@code id} names today: the fluid a 26.3 flowing id became, or {@code id} itself. Cheap for
	 * every id whose path does not start with {@code flowing_}, so it may sit on a hot registry path.
	 */
	public static Identifier current(Identifier id) {
		if (id == null || !id.getPath().startsWith(FLOWING_PREFIX)) {
			return id;
		}
		return Table.CURRENT.getOrDefault(id, id);
	}

	/** {@link #current(Identifier)} for a fluid registry key; any other key is returned unchanged. */
	@SuppressWarnings("unchecked")
	public static <T> @Nullable ResourceKey<T> current(@Nullable ResourceKey<T> key) {
		if (key == null || !key.isFor(Registries.FLUID)) {
			return key;
		}
		Identifier now = current(key.identifier());
		return now == key.identifier() ? key : (ResourceKey<T>) (Object) ResourceKey.create(Registries.FLUID, now);
	}

	/** Every legacy id and the fluid id it now reads as — for tests and diagnostics. */
	public static Map<Identifier, Identifier> all() {
		return Table.CURRENT;
	}

	/** Whether {@code id} is one of the removed 26.3 flowing ids. */
	public static boolean isLegacy(Identifier id) {
		return current(id) != id;
	}
}
