package dev.alaindustrial.client;

import com.mojang.serialization.MapCodec;
import dev.alaindustrial.Industrialization;
import dev.alaindustrial.client.render.BlueprintResultItemModel;
import dev.alaindustrial.client.render.CableColorTintSource;
import dev.alaindustrial.client.render.CapsuleGlassTintSource;
import dev.alaindustrial.client.render.FluidTankItemTintSource;
import dev.alaindustrial.client.render.SlingshotAmmoItemModel;
import dev.alaindustrial.client.render.TodoSheetItemModel;
import java.util.List;
import java.util.Objects;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.resources.Identifier;

/**
 * The mod's own {@code type}s for {@code assets/.../items/*.json}: item model types and item tint source types,
 * declared once and replayed by every loader into the client registries
 * {@code BuiltInClientRegistries.ITEM_MODEL_TYPE} and {@code ITEM_TINT_SOURCE_TYPE}.
 *
 * <p>Minecraft 26.4 turned the late-bound id mappers {@code ItemModels.ID_MAPPER} and {@code ItemTintSources.ID_MAPPER}
 * into those two registries, so a codec is a registry entry now, written while the client registries are open: Fabric
 * in {@code onInitializeClient} (fabric-registry-sync freezes them after client setup), NeoForge on the
 * {@code RegisterEvent} of each registry. Both moments come before the first resource reload parses the item models.
 */
public final class ClientCodecTypes {

	/** One codec under the mod's namespace. */
	public record CodecDef<T>(String path, MapCodec<? extends T> codec) {
		public CodecDef {
			Objects.requireNonNull(path, "path");
			Objects.requireNonNull(codec, "codec");
		}

		public Identifier id() {
			return Industrialization.id(path);
		}
	}

	/** Item model types: the blueprint's product (MOD-275), the slingshot's pouch (MOD-978), the to-do sheet (MOD-905). */
	public static final List<CodecDef<ItemModel.Unbaked>> ITEM_MODEL_TYPES = List.of(
			new CodecDef<>(BlueprintResultItemModel.TYPE_PATH, BlueprintResultItemModel.Unbaked.MAP_CODEC),
			new CodecDef<>(SlingshotAmmoItemModel.TYPE_PATH, SlingshotAmmoItemModel.Unbaked.MAP_CODEC),
			new CodecDef<>(TodoSheetItemModel.TYPE_PATH, TodoSheetItemModel.Unbaked.MAP_CODEC));

	/** Item tint source types: the fluid tank, the capsule glass, the cable colour. */
	public static final List<CodecDef<ItemTintSource>> ITEM_TINT_SOURCE_TYPES = List.of(
			new CodecDef<>(FluidTankItemTintSource.TYPE_PATH, FluidTankItemTintSource.MAP_CODEC),
			new CodecDef<>(CapsuleGlassTintSource.TYPE_PATH, CapsuleGlassTintSource.MAP_CODEC),
			new CodecDef<>(CableColorTintSource.TYPE_PATH, CableColorTintSource.MAP_CODEC));

	private ClientCodecTypes() {
	}
}
