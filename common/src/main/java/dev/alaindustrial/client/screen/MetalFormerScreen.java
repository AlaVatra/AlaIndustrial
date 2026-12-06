package dev.alaindustrial.client.screen;

import dev.alaindustrial.Industrialization;
import dev.alaindustrial.core.machine.StatusLine;
import dev.alaindustrial.menu.MetalFormerMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

/**
 * Texture-backed screen for the LV metal former (MOD-382). The atlas shares the extractor's geometry
 * (input 56,35, output 117,35, chevrons between them); its progress chevrons are the warm running tone.
 */
public class MetalFormerScreen extends ProgressMachineScreen<MetalFormerMenu> {
	private static final Identifier TEXTURE = Industrialization.id("textures/gui/container/metal_former.png");

	// Warm progress-chevron sprite in the atlas service area: u=188-216 (29px), v=2-7 (6px), drawn at 80,39.
	private static final ProgressSpec PROGRESS = new ProgressSpec(
			188, 2, 29, 6,
			80, 39,
			true);

	/** Click area of the recipe viewers (MOD-716): the chevrons, padded two pixels above and below. */
	public static final GuiRect PROGRESS_AREA = new GuiRect(PROGRESS.destX(), PROGRESS.destY() - 2,
			PROGRESS.spriteW(), PROGRESS.spriteH() + 4);

	/** Atlas, energy bar, progress sprite and status row: the whole screen (MOD-716, CLI-3). */
	private static final MachineLayout LAYOUT = MachineLayout.of(TEXTURE, EnergyBarSpec.LEFT)
			.withProgress(PROGRESS)
			.withStatus(MachineLayout.StatusBand.STANDARD);

	public MetalFormerScreen(MetalFormerMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, LAYOUT);
	}

	/** Status row (MOD-458): no recipe, a partial portion (fewer than four ingots), a blocked output. */
	@Override
	protected StatusLine status() {
		return this.menu.getStatus();
	}
}
