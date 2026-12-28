package dev.alaindustrial.menu;

import dev.alaindustrial.block.entity.CreativeEnergySinkBlockEntity;
import dev.alaindustrial.block.entity.CreativeEnergySinkBlockEntity.Channel;
import dev.alaindustrial.block.entity.MachineBlockEntity;
import dev.alaindustrial.core.energy.EnergyTier;
import dev.alaindustrial.registry.ModContent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;

/**
 * Menu for the Creative Energy Sink (MOD-1016): the limit's switch, presets and slider, the three readouts and the
 * reset of the total. No machine slots.
 *
 * <p>Everything the player presses travels on the vanilla container-button channel. The id of a limit is
 * {@link #LIMIT_BASE} plus the EU itself, so any number of the scale can be asked for; the packet carries its id as
 * a VAR_INT (the reactor's log button relies on the same).
 */
public class CreativeEnergySinkMenu extends MachineMenu {

	/** Panel height, the creative source's: the two windows are one family. */
	public static final int IMAGE_HEIGHT = 220;

	/** Switch the limit on or off. The server flips its own state; the client never sends a target. */
	public static final int BUTTON_TOGGLE = 0;
	/** Limit presets, in the order the screen draws them: LV, MV, HV. */
	public static final int BUTTON_PRESET_LV = 1;
	public static final int BUTTON_PRESET_MV = 2;
	public static final int BUTTON_PRESET_HV = 3;
	/** Start the total from zero. */
	public static final int BUTTON_RESET = 4;
	/** Limit ids start here; the id is {@code LIMIT_BASE + EU per tick}. */
	public static final int LIMIT_BASE = 16;

	private final CreativeEnergySinkBlockEntity sink;

	/** Server side. */
	public CreativeEnergySinkMenu(int syncId, Inventory playerInventory, MachineBlockEntity be,
			ContainerLevelAccess access) {
		super(ModContent.CREATIVE_ENERGY_SINK_MENU.get(), syncId, playerInventory, be, be.getDataAccess(),
				access, ModContent.CREATIVE_ENERGY_SINK.get());
		this.sink = be instanceof CreativeEnergySinkBlockEntity s ? s : null;
	}

	/** Client side: no slots and no upgrade block. */
	public CreativeEnergySinkMenu(int syncId, Inventory playerInventory) {
		super(ModContent.CREATIVE_ENERGY_SINK_MENU.get(), syncId, playerInventory,
				clientStub(CreativeEnergySinkBlockEntity.MACHINE_SLOTS, CreativeEnergySinkBlockEntity.DATA_COUNT),
				ModContent.CREATIVE_ENERGY_SINK.get());
		this.sink = null;
	}

	@Override
	protected void addMachineSlots() {
		// Nothing to put in: the window only sets the limit and shows the intake.
	}

	/** Applies a click on the server; an id off the list changes nothing. */
	@Override
	public boolean clickMenuButton(Player player, int id) {
		if (sink == null || !(player instanceof ServerPlayer)) {
			return false;
		}
		switch (id) {
			case BUTTON_TOGGLE -> sink.setLimited(!sink.isLimited());
			case BUTTON_PRESET_LV -> sink.setLimit((int) EnergyTier.LV.maxVoltage());
			case BUTTON_PRESET_MV -> sink.setLimit((int) EnergyTier.MV.maxVoltage());
			case BUTTON_PRESET_HV -> sink.setLimit((int) EnergyTier.HV.maxVoltage());
			case BUTTON_RESET -> sink.resetTotal();
			default -> {
				if (id < LIMIT_BASE || id > LIMIT_BASE + CreativeEnergySinkBlockEntity.MAX_LIMIT) {
					return false;
				}
				sink.setLimit(id - LIMIT_BASE);
			}
		}
		return true;
	}

	// --- readouts for the screen ---------------------------------------------------------------

	public boolean isLimited() {
		return channel(Channel.LIMITED) != 0;
	}

	/** The limit in EU/tick; kept while it is switched off. */
	public int getLimit() {
		return channel(Channel.LIMIT);
	}

	/** EU taken in during the last tick. */
	public long getCurrentIntake() {
		return joined(Channel.CURRENT_LOW, Channel.CURRENT_HIGH);
	}

	/** Average intake of the last seconds, in EU/tick. */
	public long getAverageIntake() {
		return joined(Channel.AVERAGE_LOW, Channel.AVERAGE_HIGH);
	}

	/** EU taken in since the last reset. */
	public long getTotalIntake() {
		return joined(Channel.TOTAL_LOW, Channel.TOTAL_HIGH);
	}

	/** The {@code long} whose halves the block sends in {@code low} and {@code high}. */
	private long joined(Channel low, Channel high) {
		return (long) channel(high) << Integer.SIZE | Integer.toUnsignedLong(channel(low));
	}

	@Override
	protected int playerInventoryY() {
		return 138;
	}

	@Override
	protected int hotbarY() {
		return 196;
	}
}
