package dev.alaindustrial.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.alaindustrial.block.entity.ItemPipeBlockEntity;
import dev.alaindustrial.item.misc.ItemPipeFilterItem;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.SpriteGetter;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Draws the filter attachments fitted on an item pipe (MOD-641): a square brass grille clamped round the arm
 * just behind its end, and a lamp band round the grille's rim — green for "only these", red for "all except
 * these" — so a player reads both where a filter sits and which way it works without opening it.
 *
 * <p><b>Why a renderer and not the block model.</b> The blockstate already carries what every face draws, and
 * a pipe has tens of thousands of states (ADR-023, {@code PipeFaceRender}); a filter flag per face would
 * multiply them again. The attachments arrive with the block entity's update tag, which this renderer reads.
 *
 * <p>Everything stays inside the pipe's own cell, so the frustum box both Forge loaders cull by needs no
 * widening. A pipe with no filter costs one flag read per frame.
 */
public final class ItemPipeFilterRenderer
		implements BlockEntityRenderer<ItemPipeBlockEntity, ItemPipeFilterRenderer.State> {

	/** Half the grille's side, in pixels from the arm's centre line: a 9-px square round the 4-px arm. */
	private static final float ACROSS = 4.5F;
	/**
	 * Where the grille sits along the arm, in pixels from the face: behind the 3-px extract head and the
	 * 2-px insert nozzle, in front of the core. Off every model element's face plane (the pipe models use
	 * whole and half pixels), so no surface of the grille is coplanar with the arm's.
	 */
	private static final float NEAR = 3.3F;
	private static final float FAR = 5.3F;
	/** The lamp band: a fifth of a pixel proud of the rim (the breaker lamp's margin), narrower than the rim. */
	private static final float LAMP_PROUD = 0.2F;
	private static final float LAMP_INSET = 0.6F;

	/** The sprite's solid brass corner the rims sample: its top-left two pixels. */
	private static final float RIM_UV = 2.0F / 16.0F;

	private static final int LAMP_ALLOW = 0xFF4ADC6E;
	private static final int LAMP_DENY = 0xFFD1483C;

	private static final SpriteId GRILLE =
			Sheets.BLOCKS_MAPPER.apply(Identifier.fromNamespaceAndPath("alaindustrial", "item_pipe_filter_grille"));
	private static final SpriteId LAMP =
			Sheets.BLOCKS_MAPPER.apply(Identifier.fromNamespaceAndPath("alaindustrial", "item_pipe_filter_lamp"));

	private final SpriteGetter sprites;

	public ItemPipeFilterRenderer(BlockEntityRendererProvider.Context context) {
		this.sprites = context.sprites();
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(ItemPipeBlockEntity entity, State state, float partialTicks,
			Vec3 cameraPosition, ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
		BlockEntityRenderer.super.extractRenderState(entity, state, partialTicks, cameraPosition, breakProgress);
		state.fitted = 0;
		state.allow = 0;
		if (!entity.hasAnyFilter()) {
			return;
		}
		for (Direction side : Direction.values()) {
			if (entity.hasFilter(side)) {
				state.fitted |= 1 << side.ordinal();
				if (ItemPipeFilterItem.filterOf(entity.filterStack(side)).allowList()) {
					state.allow |= 1 << side.ordinal();
				}
			}
		}
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		int fitted = state.fitted;
		if (fitted == 0) {
			return;
		}
		int light = state.lightCoords;
		int allow = state.allow;
		TextureAtlasSprite grille = sprites.get(GRILLE);
		collector.submitCustomGeometry(poseStack, GRILLE.renderType(ignored -> Sheets.cutoutBlockItemSheet()),
				(pose, consumer) -> {
					QuadEmitter quads = new QuadEmitter(pose, consumer, light).sprite(grille).color(-1);
					for (Direction side : Direction.values()) {
						if ((fitted & (1 << side.ordinal())) != 0) {
							box(quads, side, ACROSS, NEAR, FAR, true);
						}
					}
				});
		TextureAtlasSprite lamp = sprites.get(LAMP);
		collector.submitCustomGeometry(poseStack, LAMP.renderType(ignored -> Sheets.cutoutBlockItemSheet()),
				(pose, consumer) -> {
					QuadEmitter quads = new QuadEmitter(pose, consumer, light).sprite(lamp);
					for (Direction side : Direction.values()) {
						int bit = 1 << side.ordinal();
						if ((fitted & bit) != 0) {
							quads.color((allow & bit) != 0 ? LAMP_ALLOW : LAMP_DENY);
							box(quads, side, ACROSS + LAMP_PROUD, NEAR + LAMP_INSET, FAR - LAMP_INSET, false);
						}
					}
				});
	}

	/**
	 * A square box round the arm leaving through {@code side}: {@code across} pixels either side of the arm's
	 * centre line, from {@code near} to {@code far} pixels in from that face. The two ends — across the arm —
	 * are drawn only for the grille ({@code withEnds}); the lamp is a band round the rim.
	 */
	private static void box(QuadEmitter quads, Direction side, float across, float near, float far, boolean withEnds) {
		float a0 = (8.0F - across) / 16.0F;
		float a1 = (8.0F + across) / 16.0F;
		boolean positive = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
		float l0 = (positive ? 16.0F - far : near) / 16.0F;
		float l1 = (positive ? 16.0F - near : far) / 16.0F;
		float x0 = a0, x1 = a1, y0 = a0, y1 = a1, z0 = a0, z1 = a1;
		switch (side.getAxis()) {
			case X -> { x0 = l0; x1 = l1; }
			case Y -> { y0 = l0; y1 = l1; }
			case Z -> { z0 = l0; z1 = l1; }
		}
		// The grille's face takes the middle of the sprite (UVs in sprite fractions, pixel for pixel); a rim
		// takes the sprite's solid brass corner, which reads the same whichever way the face lays its UVs.
		for (Direction face : Direction.values()) {
			boolean end = face.getAxis() == side.getAxis();
			if (end && !withEnds) {
				continue;
			}
			if (end) {
				quads.cubeFace(face, x0, y0, z0, x1, y1, z1, a0, a0, a1, a1);
			} else {
				quads.cubeFace(face, x0, y0, z0, x1, y1, z1, 0.0F, 0.0F, RIM_UV, RIM_UV);
			}
		}
	}

	public static final class State extends BlockEntityRenderState {
		/** Faces with a filter, one bit per {@link Direction#ordinal()}. */
		private int fitted;
		/** Of those, the faces whose filter lets through only its list. */
		private int allow;
	}
}
