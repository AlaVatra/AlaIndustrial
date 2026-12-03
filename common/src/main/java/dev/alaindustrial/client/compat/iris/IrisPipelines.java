package dev.alaindustrial.client.compat.iris;

import dev.alaindustrial.Industrialization;
import dev.alaindustrial.compat.client.TranslucentTypes;
import java.lang.reflect.Method;

/**
 * Names the mod's own render pipelines to the Iris shader mod (MOD-1037).
 *
 * <p>Iris draws a pipeline with a shader pack's program only when it knows the pipeline; a copy of a vanilla one is
 * another object to it. While a pack is on, Iris also writes {@code ENTITY} vertices in its own longer format, so a
 * pipeline it does not know reads them with the wrong stride: the reactor door lost its upper half and black triangles
 * crossed the screen. Iris keeps the pipeline's own blending and depth settings and replaces the program alone.
 *
 * <p>Through reflection on the public API ({@code net.irisshaders.iris.api.v0}): one place for every loader Iris exists
 * on, and no dependency for those who play without it.
 */
public final class IrisPipelines {

	private static final String API = "net.irisshaders.iris.api.v0.";
	/**
	 * Chosen by the vertex format Iris answers with. At setup a pipeline still shows vanilla's format, Iris finds no
	 * exact match and takes the program's first entry with an alpha cutout: for these two it is an {@code ENTITY} one,
	 * for the block-entity program ({@code BLOCK_TRANSLUCENT}) it is the text's, in another format (Iris 1.11.7).
	 */
	private static final String PROGRAM = "ENTITIES_TRANSLUCENT";
	private static final String SHADOW_PROGRAM = "SHADOW_ENTITIES";

	private IrisPipelines() {
	}

	/** Once, at client setup: Iris absent is the usual case and costs one failed class lookup. */
	public static void assign() {
		Class<?> api;
		try {
			api = Class.forName(API + "IrisApi");
		} catch (ClassNotFoundException absent) {
			Industrialization.LOGGER.debug("Iris is not installed, no pipelines to name to it");
			return;
		}
		try {
			Object iris = api.getMethod("getInstance").invoke(null);
			for (Object pipeline : TranslucentTypes.entityPipelines()) {
				call(api, iris, "assignPipeline", pipeline, "IrisProgram", PROGRAM);
				call(api, iris, "assignPipelineShadow", pipeline, "IrisShadowProgram", SHADOW_PROGRAM);
			}
			Industrialization.LOGGER.info("Named {} render pipeline(s) to Iris",
					TranslucentTypes.entityPipelines().size());
		} catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
			Industrialization.LOGGER.warn("Could not name the mod's render pipelines to Iris, some glass may look wrong"
					+ " with shaders", e);
		}
	}

	private static void call(Class<?> api, Object iris, String method, Object pipeline, String programs, String program)
			throws ReflectiveOperationException {
		Class<?> type = Class.forName(API + programs);
		Method target = api.getMethod(method, pipeline.getClass(), type);
		target.invoke(iris, pipeline, type.getField(program).get(null));
	}
}
