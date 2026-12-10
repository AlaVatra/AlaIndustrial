package dev.alaindustrial.compat;

import net.minecraft.util.CommonColors;
import net.minecraft.world.item.DyeColor;

/**
 * The texture tint of a dye colour (MOD-1059, ADR-036): the colour vanilla tints a dyed collar, banner pattern or
 * sheep with. Every line has a twin of this class with the same signature; only the body differs.
 *
 * <p><b>This twin: Minecraft 26.4</b>, where {@code DyeColor} lost {@code getTextureDiffuseColor()} and the
 * same sixteen values live in {@code CommonColors.TEXTURE_TINT_COLORS} (opaque ARGB, e.g. white
 * {@code 0xFFF9FFFE}, as the 26.3 field held {@code 0xF9FFFE} with alpha).
 */
public final class LineDyes {

	private LineDyes() {
	}

	/** The dye's texture tint as opaque ARGB. */
	public static int textureColor(DyeColor dye) {
		return CommonColors.TEXTURE_TINT_COLORS.pick(dye);
	}
}
