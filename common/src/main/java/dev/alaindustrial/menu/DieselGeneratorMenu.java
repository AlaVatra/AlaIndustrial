package dev.alaindustrial.menu;

import dev.alaindustrial.block.entity.DieselGeneratorBlockEntity;
import dev.alaindustrial.block.entity.MachineBlockEntity;
import dev.alaindustrial.registry.ModContent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;

/**
 * Menu for the diesel generator (MOD-261): a fuel bucket or capsule in, the empty container out, the soot right of
 * them. The slot row is the geothermal generator's, so the two screens read alike. Slots are added in container
 * order, so a menu slot index is its container index.
 */
public class DieselGeneratorMenu extends MachineMenu {
	/** The soot slot's item corner: the inner 16x16 fill of its frame in {@code diesel_generator.png}. */
	public static final int SOOT_X = 122;
	public static final int SOOT_Y = 34;

	/** Server side. */
	public DieselGeneratorMenu(int syncId, Inventory playerInventory, MachineBlockEntity be,
			ContainerLevelAccess access) {
		super(ModContent.DIESEL_GENERATOR_MENU.get(), syncId, playerInventory, be, be.getDataAccess(), access,
				ModContent.DIESEL_GENERATOR.get());
	}

	/** Client side. */
	public DieselGeneratorMenu(int syncId, Inventory playerInventory) {
		super(ModContent.DIESEL_GENERATOR_MENU.get(), syncId, playerInventory,
				clientStub(DieselGeneratorBlockEntity.SLOT_COUNT + UPGRADE_SLOT_COUNT,
						DieselGeneratorBlockEntity.DATA_COUNT),
				ModContent.DIESEL_GENERATOR.get());
	}

	/** Arm 1 takes the cistern chip here, as on the geothermal generator. */
	@Override
	protected UpgradeSlotKind upgradeSlotKind(int i) {
		return i == 1 ? UpgradeSlotKind.CISTERN : super.upgradeSlotKind(i);
	}

	@Override
	protected void addMachineSlots() {
		addSlot(new Slot(machine, DieselGeneratorBlockEntity.INPUT_SLOT, 60, 34, Slot.Section.FUEL));   // fuel bucket or capsule in
		addSlot(new Slot(machine, DieselGeneratorBlockEntity.OUTPUT_SLOT, 98, 34, Slot.Section.RESULT));  // empty container out
		addSlot(new OutputSlot(machine, DieselGeneratorBlockEntity.SOOT_SLOT, SOOT_X, SOOT_Y));
	}

	/** The fuel in the tank as a fluid registry id, {@link DieselGeneratorBlockEntity#FLUID_ID_NONE} when empty. */
	public int getFluidRegistryId() {
		return channel(DieselGeneratorBlockEntity.Channel.FLUID_ID);
	}
}
