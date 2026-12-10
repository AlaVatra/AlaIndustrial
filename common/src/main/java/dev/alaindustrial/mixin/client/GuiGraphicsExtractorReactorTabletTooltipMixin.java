package dev.alaindustrial.mixin.client;

import dev.alaindustrial.client.tablet.ReactorTabletLayout;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.joml.Matrix3x2fStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;

/**
 * A tooltip asked for inside the scaled reactor tablet appears where the mouse is (MOD-946).
 *
 * <p>The open tablet draws the reactor panel under a scale and a shift, and hands the panel the mouse mapped back into
 * its own layout. A tooltip is not drawn there and then: {@code setTooltipForNextFrame*} only records the position, and
 * {@code extractDeferredElements} draws it after the screen, with no pose — so a position in panel space would land
 * beside the mouse. While {@link ReactorTabletLayout#tooltipsInPose} is set (only around the tablet's own drawing),
 * the recorded position is taken through the current pose into screen space. Every other tooltip passes untouched.
 * The tablet's pose has no rotation, so each axis maps on its own.
 *
 * <p>Every overload ends in the one private {@code setTooltipForNextFrameInternal(…, Identifier, boolean, int)}
 * (26.4 sources: the shorter overload delegates to it with {@code linesBeforeExtraSpace} 0). Its two int arguments
 * before it are the position, so ordinals 0 and 1 stay x and y.
 * <p>The reverse direction (26.4): widgets read the mouse from {@code GuiGraphicsExtractor.mouseX()}/{@code mouseY()}
 * instead of a parameter, so while {@link ReactorTabletLayout#tooltipsInPose} is set those return the mouse mapped
 * back through the pose into panel space, and the tablet's buttons and sliders hover where they are drawn. The
 * suppressed-mouse value {@code -1} passes untouched.
 * Cosmetic, so it lives in the optional config.
 */
@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiGraphicsExtractorReactorTabletTooltipMixin {

	private static final String INTERNAL = "setTooltipForNextFrameInternal(Lnet/minecraft/client/gui/Font;"
			+ "Ljava/util/List;IILnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipPositioner;"
			+ "Lnet/minecraft/resources/Identifier;ZI)V";

	@Shadow
	@Final
	private Matrix3x2fStack pose;

	@ModifyVariable(method = INTERNAL, at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private int alaindustrial$tabletTooltipX(int x) {
		return ReactorTabletLayout.tooltipsInPose ? Math.round(pose.m00() * x + pose.m20()) : x;
	}

	@ModifyVariable(method = INTERNAL, at = @At("HEAD"), argsOnly = true, ordinal = 1)
	private int alaindustrial$tabletTooltipY(int y) {
		return ReactorTabletLayout.tooltipsInPose ? Math.round(pose.m11() * y + pose.m21()) : y;
	}

	@ModifyReturnValue(method = "mouseX()I", at = @At("RETURN"))
	private int alaindustrial$tabletMouseX(int x) {
		return ReactorTabletLayout.tooltipsInPose && x != -1 && pose.m00() != 0.0f
				? (int) Math.floor((x - pose.m20()) / pose.m00()) : x;
	}

	@ModifyReturnValue(method = "mouseY()I", at = @At("RETURN"))
	private int alaindustrial$tabletMouseY(int y) {
		return ReactorTabletLayout.tooltipsInPose && y != -1 && pose.m11() != 0.0f
				? (int) Math.floor((y - pose.m21()) / pose.m11()) : y;
	}
}
