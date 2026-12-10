package dev.alaindustrial.menu;

import dev.alaindustrial.block.entity.AbstractProcessingMachineBlockEntity;
import dev.alaindustrial.block.entity.MachineBlockEntity;
import dev.alaindustrial.block.entity.ProcessingMachineStatus;
import dev.alaindustrial.block.entity.MetalFormerBlockEntity;
import dev.alaindustrial.registry.ModContent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;

/** Menu for the LV metal former (MOD-382): input slot + result-only output slot. */
public class MetalFormerMenu extends MachineMenu {
	public MetalFormerMenu(int syncId, Inventory playerInventory, MachineBlockEntity be, ContainerLevelAccess access) {
		super(ModContent.METAL_FORMER_MENU.get(), syncId, playerInventory, be, be.getDataAccess(), access,
				ModContent.METAL_FORMER.get());
	}

	public MetalFormerMenu(int syncId, Inventory playerInventory) {
		super(ModContent.METAL_FORMER_MENU.get(), syncId, playerInventory,
				clientStub(MetalFormerBlockEntity.SLOT_COUNT + UPGRADE_SLOT_COUNT, MetalFormerBlockEntity.DATA_COUNT),
				ModContent.METAL_FORMER.get());
	}

	@Override
	protected void addMachineSlots() {
		addSlot(new Slot(machine, 0, 56, 35, Slot.Section.INPUT));
		addSlot(new OutputSlot(machine, 1, 117, 35));
	}

	/** Why the machine is idle (MOD-458), read by name from the synced channels — works on both sides. */
	public ProcessingMachineStatus getStatus() {
		return ProcessingMachineStatus.byOrdinal(channel(AbstractProcessingMachineBlockEntity.Channel.STATUS));
	}
}
