package dev.alaindustrial.core.machine;

/**
 * Which block textures a wooden water wheel of a given wood is built from (MOD-1012). A wood is named by the path of
 * its planks ("spruce_planks"), so a wood added to the game needs a recipe and an icon and no code. No Minecraft
 * imports: the L1 lane pins the names.
 */
public final class WheelWood {

	/** The wood of a wheel that names none: every wheel made before MOD-1012 and every freshly crafted one. */
	public static final String DEFAULT_PLANKS = "oak_planks";

	private static final String PLANKS_SUFFIX = "_planks";

	private WheelWood() {
	}

	/** The texture of the spokes and the hub: the stripped log of the same wood, under the name the game gives it. */
	public static String spokeTexture(String planks) {
		String wood = planks.endsWith(PLANKS_SUFFIX)
				? planks.substring(0, planks.length() - PLANKS_SUFFIX.length()) : planks;
		return switch (wood) {
			case "crimson", "warped" -> "stripped_" + wood + "_stem";
			case "bamboo" -> "stripped_bamboo_block";
			default -> "stripped_" + wood + "_log";
		};
	}
}
