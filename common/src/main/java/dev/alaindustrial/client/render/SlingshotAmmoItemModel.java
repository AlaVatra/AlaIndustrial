package dev.alaindustrial.client.render;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import dev.alaindustrial.Industrialization;
import dev.alaindustrial.item.tool.SlingshotItem;
import dev.alaindustrial.mixin.client.ItemModelsAccessor;
import dev.alaindustrial.mixin.client.ItemStackRenderStateAccessor;
import dev.alaindustrial.mixin.client.LayerRenderStateAccessor;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * The torch in a drawn slingshot's pouch (MOD-978): the block model of the torch that will be fired, so every torch
 * of the tag, a datapack's included, shows as itself. Composed after the slingshot's own frame by
 * {@code items/slingshot.json}, and worn by the same display transform.
 *
 * <p>The torch is asked of the player who holds the slingshot, through the same {@code Player.getProjectile} the shot
 * asks. The client knows only its own inventory, so another player's torch carried outside the hands, and a holder
 * that is no player, show the plain torch.
 *
 * <p>A torch stands along Y with its foot at 0; here it lies along Z with its head away from the shooter. Its light
 * stays its own: the flame keeps glowing in a dark cave at the level the placed torch gives.
 */
public final class SlingshotAmmoItemModel implements ItemModel {
	/** The id used in {@code items/slingshot.json} as {@code "type": "alaindustrial:slingshot_ammo"}. */
	public static final String TYPE_PATH = "slingshot_ammo";

	/** The band's height in the slingshot's model, where the torch lies: {@code band_y} of its generator. */
	private static final float BAND_Y = 12.599f / 16.0f;

	private final float foot;

	private SlingshotAmmoItemModel(float footPixels) {
		this.foot = footPixels / 16.0f;
	}

	/** Adds the type to the vanilla late-bound registry. Called from every loader's client init. */
	public static void register() {
		ItemModelsAccessor.alaindustrial$idMapper()
				.put(Industrialization.id(TYPE_PATH), Unbaked.MAP_CODEC);
	}

	@Override
	public void update(ItemStackRenderState state, ItemStack stack, ItemModelResolver resolver,
			ItemDisplayContext displayContext, @Nullable ClientLevel level, @Nullable ItemOwner owner, int seed) {
		BlockState torch = torchOf(stack, owner);
		state.appendModelIdentityElement(this);
		state.appendModelIdentityElement(torch);
		ItemStackRenderStateAccessor access = (ItemStackRenderStateAccessor) state;
		int frame = access.alaindustrial$activeLayerCount() - 1;
		if (frame < 0) {
			return;
		}
		ItemStackRenderState.LayerRenderState layer = state.newLayer();
		LayerRenderStateAccessor slingshot = (LayerRenderStateAccessor) access.alaindustrial$layers()[frame];
		layer.setItemTransform(slingshot.alaindustrial$itemTransform());
		layer.setUsesBlockLight(slingshot.alaindustrial$usesBlockLight());
		layer.setQuads(ItemQuads.split(quads(torch)));
	}

	private static BlockState torchOf(ItemStack slingshot, @Nullable ItemOwner owner) {
		if (owner != null && owner.asLivingEntity() instanceof Player player) {
			ItemStack ammo = player.getProjectile(slingshot);
			if (ammo.is(SlingshotItem.AMMO) && ammo.getItem() instanceof BlockItem item) {
				return item.getBlock().defaultBlockState();
			}
		}
		return Blocks.TORCH.defaultBlockState();
	}

	private List<BakedQuad> quads(BlockState torch) {
		List<BlockStateModelPart> parts = new ArrayList<>();
		Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(torch)
				.collectParts(RandomSource.create(0L), parts);
		List<BakedQuad> quads = new ArrayList<>();
		int light = torch.getLightEmission();
		for (BlockStateModelPart part : parts) {
			lay(part.getQuads(null), light, quads);
			for (Direction side : Direction.values()) {
				lay(part.getQuads(side), light, quads);
			}
		}
		return quads;
	}

	private void lay(List<BakedQuad> standing, int light, List<BakedQuad> out) {
		for (BakedQuad quad : standing) {
			BakedQuad.MaterialInfo m = quad.materialInfo();
			out.add(new BakedQuad(lay(quad.position0()), lay(quad.position1()), lay(quad.position2()),
					lay(quad.position3()), quad.packedUV0(), quad.packedUV1(), quad.packedUV2(), quad.packedUV3(),
					lay(quad.direction()), new BakedQuad.MaterialInfo(m.sprite(), m.layer(), m.itemRenderType(),
							m.itemGlintRenderType(), m.itemGlintSpecialRenderType(), m.tintIndex(),
							m.shadeDirectionOverride(), Math.max(light, m.lightEmission()))));
		}
	}

	/** Turned a quarter about X, so up becomes away from the shooter, and set with its foot in the pouch. */
	private Vector3f lay(Vector3fc at) {
		return new Vector3f(at.x(), at.z() - 0.5f + BAND_Y, foot - at.y());
	}

	private static Direction lay(Direction side) {
		return switch (side) {
			case UP -> Direction.NORTH;
			case DOWN -> Direction.SOUTH;
			case SOUTH -> Direction.UP;
			case NORTH -> Direction.DOWN;
			default -> side;
		};
	}

	/** The unbaked form: where the torch's foot lies along Z, in model pixels, which is what a pull frame moves. */
	public record Unbaked(float foot) implements ItemModel.Unbaked {
		public static final MapCodec<Unbaked> MAP_CODEC =
				Codec.FLOAT.fieldOf("foot").xmap(Unbaked::new, Unbaked::foot);

		@Override
		public MapCodec<Unbaked> type() {
			return MAP_CODEC;
		}

		@Override
		public void resolveDependencies(ResolvableModel.Resolver resolver) {
			// The torch is the player's ammunition at render time; its block model is loaded for the world anyway.
		}

		@Override
		public ItemModel bake(ItemModel.BakingContext context, Matrix4fc transformation) {
			return new SlingshotAmmoItemModel(foot);
		}
	}
}
