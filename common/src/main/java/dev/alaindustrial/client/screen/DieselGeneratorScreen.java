package dev.alaindustrial.client.screen;

import dev.alaindustrial.Industrialization;
import dev.alaindustrial.block.entity.DieselGeneratorBlockEntity;
import dev.alaindustrial.menu.DieselGeneratorMenu;
import dev.alaindustrial.registry.ModContent;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

/**
 * Texture-backed screen for the Diesel Generator (MOD-261), laid out like the Geothermal Generator's.
 *
 * <p>Left bar: the fuel tank (bottom-up), drawn with the fuel's own texture via {@link FluidGauge}, the fluid read
 * off the synced registry id, since the tank holds any of three fuels. Right bar: energy. Slots: fuel bucket or
 * capsule in at (60,34), the emptied container out at (98,34), soot at (122,34).
 */
public class DieselGeneratorScreen extends MachineScreen<DieselGeneratorMenu> {
	private static final Identifier TEXTURE =
			Industrialization.id("textures/gui/container/diesel_generator.png");

	// Fuel level fill (LEFT bar): inner trough x=16-26 (11px wide), y=21-65 (44px tall), as the geothermal one.
	private static final int FUEL_W = 11, FUEL_H = 44;
	private static final int FUEL_X = 16, FUEL_BOTTOM = 65;

	/**
	 * Click area of the recipe viewers (MOD-716): the arrow between the fuel and container slots, baked into the
	 * frame at x 82..91, y 38..44, the geothermal atlas's arrow this atlas keeps.
	 */
	public static final GuiRect PROGRESS_AREA = new GuiRect(82, 38, 10, 7);

	public DieselGeneratorScreen(DieselGeneratorMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title);
	}

	@Override
	protected Identifier texture() {
		return TEXTURE;
	}

	/** The energy bar and its tooltip, drawn by the base (MOD-716). */
	@Override
	protected EnergyBarSpec energyBar() {
		return EnergyBarSpec.RIGHT;
	}

	@Override
	protected void drawMachineFrame(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		blitStaticFrame(graphics);
		int fill = fillHeight();
		if (fill > 0) {
			FluidGauge.draw(graphics, fuel(), this.leftPos + FUEL_X, this.topPos + FUEL_BOTTOM - fill, FUEL_W, fill);
		}
	}

	/** A diesel bucket in the intake slot: the bare slot said nothing about what it takes. */
	@Override
	protected void drawGhostHints(GuiGraphicsExtractor graphics) {
		ghostHint(graphics, DieselGeneratorBlockEntity.INPUT_SLOT, new ItemStack(ModContent.DIESEL_BUCKET.get()));
	}

	@Override
	protected void gaugeTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		int capacity = this.menu.getMaxProgress();
		if (capacity <= 0 || !this.isHovering(FUEL_X, FUEL_BOTTOM - FUEL_H, FUEL_W, FUEL_H, mouseX, mouseY)) {
			return;
		}
		Component text = this.menu.getFluidRegistryId() == DieselGeneratorBlockEntity.FLUID_ID_NONE
				? Component.translatable("gui.alaindustrial.diesel_generator.no_fuel", capacity)
				: Component.translatable("gui.alaindustrial.fluid", FluidGauge.displayName(fuel()),
						this.menu.getProgress(), capacity);
		graphics.setTooltipForNextFrame(this.font, text, mouseX, mouseY);
	}

	/** The gauge's fill height in pixels, 0 with an empty tank. */
	private int fillHeight() {
		int capacity = this.menu.getMaxProgress();
		if (capacity <= 0 || this.menu.getFluidRegistryId() == DieselGeneratorBlockEntity.FLUID_ID_NONE) {
			return 0;
		}
		return (int) Math.min(FUEL_H, (long) this.menu.getProgress() * FUEL_H / capacity);
	}

	private Fluid fuel() {
		return BuiltInRegistries.FLUID.byId(this.menu.getFluidRegistryId());
	}
}
