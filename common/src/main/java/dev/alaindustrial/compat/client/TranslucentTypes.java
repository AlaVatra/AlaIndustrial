package dev.alaindustrial.compat.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import dev.alaindustrial.Industrialization;
import dev.alaindustrial.mixin.client.RenderTypeInvoker;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.ItemRenderPipelineVariant;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * Translucent render types the mod builds itself — a version facade (MOD-777, ADR-036): every Minecraft
 * line has a twin of this class with the same signature, and only the body differs, because the pipeline
 * classes moved packages and the render setup gained order-independent transparency between the lines.
 *
 * <p><b>Why a translucent block-entity surface must not write depth.</b> A block entity's translucent
 * custom geometry is drawn BEFORE the translucent terrain layer, where water is. Vanilla's
 * {@code Sheets.translucentBlockItemSheet()} writes depth like an opaque surface, so everything of the
 * translucent terrain behind such a surface then fails the depth test: behind the closed door of the
 * teleporter capsule the lake had no water at all. A surface drawn with {@link #blockSheetNoDepthWrite()}
 * still tests depth — solid blocks in front of it hide it — but leaves the depth buffer alone, the way the
 * vanilla beacon beam does. The price is the blend order: water behind the glass is laid over the glass's
 * tint instead of under it, which at the capsule glass's low alpha cannot be seen.
 *
 * <p><b>This twin: Minecraft 26.4.</b> Pipelines are dynamic here: vanilla's translucent item pipeline is
 * {@code RenderPipelines.item(new ItemParameters(ItemRenderPipelineVariant.TRANSLUCENT, stage))}, one per
 * order-independent-transparency stage, and a render setup takes a function from the stage to the pipeline instead
 * of a pipeline plus {@code setOitPipelines}. Without "Improved Transparency" (stage {@code null}) this twin hands
 * over a copy of vanilla's non-OIT translucent item pipeline — its shaders, defines, bindings, vertex format
 * ({@code ENTITY}), blend and alpha cutout — with depth writes off; with it on, every OIT stage gets vanilla's own
 * translucent item pipeline unchanged, exactly as the 26.3 twin handed vanilla's {@code OIT_ITEM} over. The setup is
 * otherwise vanilla's {@code itemTranslucent} on the given sheet. {@code RenderType.create} is package-private,
 * hence {@link RenderTypeInvoker}.
 *
 * <p><b>A surface with solid texels needs a second pass (MOD-780).</b> A texel at full alpha drawn with
 * {@link #blockSheetNoDepthWrite()} leaves no depth either, so water behind it is later blended over it: the
 * plate of the reactor door would turn blue wherever the coolant stands behind it. Such a surface draws its solid
 * texels first, from a sprite that holds only them, on vanilla's cutout sheet: the pass goes to the solid feature
 * phase, so its depth is in place before any translucent geometry, the terrain's water included.
 *
 * <p><b>Every pipeline here is named to Iris</b> ({@link #entityPipelines()}, MOD-1037): a pipeline in the
 * {@code ENTITY} format that Iris does not know breaks the picture while a shader pack is on. A second pass with a
 * cutout of its own cannot be named so: Iris's program has a cutout of 0.1, and the door's slit would turn solid.
 */
public final class TranslucentTypes {

	private static final RenderPipeline NO_DEPTH_WRITE_PIPELINE = noDepthWritePipeline();
	// The block atlas, as the block sprite mapper names it: TextureAtlas.LOCATION_BLOCKS names the same sheet but is
	// deprecated in 26.3.
	private static final RenderType BLOCK_SHEET_NO_DEPTH_WRITE = noDepthWriteType(Sheets.BLOCKS_MAPPER.sheet(),
			"alaindustrial_item_translucent_no_depth_write");
	/** {@link #sheetNoDepthWrite} types by texture; built on the render thread, read there only. */
	private static final Map<Identifier, RenderType> SHEET_NO_DEPTH_WRITE = new HashMap<>();

	private TranslucentTypes() {
	}

	/**
	 * A translucent, lit, overlay-aware type for quads in the {@code ENTITY} vertex format textured from
	 * the block atlas, which tests depth but never writes it.
	 */
	public static RenderType blockSheetNoDepthWrite() {
		return BLOCK_SHEET_NO_DEPTH_WRITE;
	}

	/**
	 * {@link #blockSheetNoDepthWrite()} sampling {@code texture} instead of the block atlas — another atlas, such as
	 * the chest sheet, or a plain image (MOD-824, R1-3: a chest in the town hall's schematic is drawn from the chest
	 * sheet). The block atlas answers the very type {@link #blockSheetNoDepthWrite()} returns; every other texture
	 * gets its own type, built once.
	 */
	public static RenderType sheetNoDepthWrite(Identifier texture) {
		if (texture.equals(Sheets.BLOCKS_MAPPER.sheet())) {
			return BLOCK_SHEET_NO_DEPTH_WRITE;
		}
		return SHEET_NO_DEPTH_WRITE.computeIfAbsent(texture, t -> noDepthWriteType(t,
				"alaindustrial_translucent_no_depth_write_" + t.toDebugFileName()));
	}

	/**
	 * The pipelines this class builds, all in the {@code ENTITY} vertex format; as objects, because their class sits in
	 * another package on each line and {@code IrisPipelines} is one for both.
	 */
	public static List<Object> entityPipelines() {
		return List.of(NO_DEPTH_WRITE_PIPELINE);
	}

	private static RenderPipeline noDepthWritePipeline() {
		RenderPipeline source = vanillaTranslucentItem(null);
		// The source copied whole as a snippet — shaders, defines, bind groups, blend, vertex format, topology —
		// then only the depth state replaced: same test, no write.
		DepthStencilState depth = source.getDepthStencilState();
		RenderPipeline.Snippet copy = new RenderPipeline.Snippet(source.getShaders(),
				Optional.of(source.getShaderDefines()), Optional.of(source.getBindGroupLayouts()),
				source.getColorTargetStates().toArray(new ColorTargetState[0]),
				source.getColorTargetStates().size(), Optional.ofNullable(depth),
				Optional.of(source.getPolygonMode()), Optional.of(source.isCull()),
				source.getVertexFormatBindings().toArray(new VertexFormat[0]),
				Optional.of(source.getPrimitiveTopology()), source.pushConstantSize());
		return RenderPipeline.builder(copy)
				.withLocation(Industrialization.id("pipeline/item_translucent_no_depth_write"))
				.withDepthStencilState(new DepthStencilState(depth == null
						? DepthStencilState.DEFAULT.depthTest() : depth.depthTest(), false))
				.build();
	}

	private static RenderPipeline vanillaTranslucentItem(@Nullable OitStage stage) {
		return RenderPipelines.item(new RenderPipelines.ItemParameters(ItemRenderPipelineVariant.TRANSLUCENT, stage));
	}

	private static RenderType noDepthWriteType(Identifier texture, String name) {
		RenderSetup setup = RenderSetup.builder(stage -> stage == null ? NO_DEPTH_WRITE_PIPELINE
						: vanillaTranslucentItem(stage))
				.withTexture("Sampler0", texture)
				.useLightmap()
				.useOverlay()
				.affectsCrumbling()
				.sortOnUpload()
				.createRenderSetup();
		return RenderTypeInvoker.alaindustrial$create(name, setup);
	}
}
