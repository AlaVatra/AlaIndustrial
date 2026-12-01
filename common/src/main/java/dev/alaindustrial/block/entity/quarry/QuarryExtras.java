package dev.alaindustrial.block.entity.quarry;

import dev.alaindustrial.Config;
import dev.alaindustrial.registry.ModContent;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * What Quarry 1.0 (MOD-952) gives the quarry beyond digging, held by the controller as one field: the module of the
 * panel's bottom arm (fortune or silk touch), the junk filter and the experience the ores give.
 *
 * <ul>
 *   <li><b>Module.</b> The blocks break with a pickaxe enchanted as the module says, for more energy: fortune
 *       {@link Config#quarryFortuneEuFactor}, silk touch {@link Config#quarrySilkEuFactor}. One arm, so one
 *       module.</li>
 *   <li><b>Junk filter.</b> {@value #FILTER_SLOTS} ghost cells; a drop of the same item as one of them is thrown away
 *       instead of filling the buffer. The block is still paid for: the quarry digs it, it just does not keep it.</li>
 *   <li><b>Experience.</b> Kept up to {@link Config#quarryExperienceMax}; what comes beyond is lost, as an orb left
 *       lying would be. A player takes it all at once from the screen.</li>
 * </ul>
 */
public final class QuarryExtras {

	/** Ghost cells of the junk filter. */
	public static final int FILTER_SLOTS = 9;

	/** Which module sits in the panel's bottom arm. */
	public enum Module {
		NONE, FORTUNE, SILK_TOUCH;

		/** The module {@code stack} is, or {@link #NONE}. */
		public static Module of(ItemStack stack) {
			if (stack.is(ModContent.QUARRY_FORTUNE_MODULE.get())) {
				return FORTUNE;
			}
			if (stack.is(ModContent.QUARRY_SILK_MODULE.get())) {
				return SILK_TOUCH;
			}
			return NONE;
		}

		/** The energy multiplier the module costs. */
		public double euFactor() {
			return switch (this) {
				case NONE -> 1.0D;
				case FORTUNE -> Math.max(1.0D, Config.quarryFortuneEuFactor);
				case SILK_TOUCH -> Math.max(1.0D, Config.quarrySilkEuFactor);
			};
		}
	}

	/** The fortune level the fortune module breaks with. */
	public static final int FORTUNE_LEVEL = 3;

	private final SimpleContainer filter;
	private final Runnable changed;
	private int experience;

	public QuarryExtras(Runnable changed) {
		this.changed = changed;
		this.filter = new SimpleContainer(FILTER_SLOTS) {
			@Override
			public void setChanged() {
				super.setChanged();
				changed.run();
			}
		};
	}

	/** The filter's ghost cells, for the menu. */
	public Container filter() {
		return filter;
	}

	/** Sets ghost cell {@code cell} to one of {@code stack} (or clears it for an empty stack). */
	public void setFilterCell(int cell, ItemStack stack) {
		if (cell < 0 || cell >= FILTER_SLOTS) {
			return;
		}
		filter.setItem(cell, stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1));
	}

	/** Whether the filter throws {@code stack} away. */
	public boolean junk(ItemStack stack) {
		if (stack.isEmpty()) {
			return false;
		}
		for (int i = 0; i < FILTER_SLOTS; i++) {
			ItemStack cell = filter.getItem(i);
			if (!cell.isEmpty() && cell.is(stack.getItem())) {
				return true;
			}
		}
		return false;
	}

	/** The pickaxe the blocks break with under {@code module}. */
	public static ItemStack tool(HolderLookup.@Nullable Provider registries, Module module) {
		ItemStack pickaxe = new ItemStack(Items.NETHERITE_PICKAXE);
		if (registries == null || module == Module.NONE) {
			return pickaxe;
		}
		var enchantments = registries.lookupOrThrow(Registries.ENCHANTMENT);
		if (module == Module.FORTUNE) {
			pickaxe.enchant(enchantments.getOrThrow(Enchantments.FORTUNE), FORTUNE_LEVEL);
		} else {
			pickaxe.enchant(enchantments.getOrThrow(Enchantments.SILK_TOUCH), 1);
		}
		return pickaxe;
	}

	public int experience() {
		return experience;
	}

	/** Keeps {@code points} more experience, up to the cap. */
	public void addExperience(int points) {
		int kept = Math.min(Math.max(0, Config.quarryExperienceMax), experience + Math.max(0, points));
		if (kept != experience) {
			experience = kept;
			changed.run();
		}
	}

	/** Gives everything kept to {@code player}; whether there was anything. */
	public boolean giveExperience(Player player) {
		if (experience <= 0) {
			return false;
		}
		player.giveExperiencePoints(experience);
		experience = 0;
		changed.run();
		return true;
	}

	public void save(ValueOutput output) {
		output.putInt("QuarryXp", experience);
		ValueOutput.TypedOutputList<ItemStack> cells = output.list("QuarryFilter", ItemStack.OPTIONAL_CODEC);
		for (int i = 0; i < FILTER_SLOTS; i++) {
			cells.add(filter.getItem(i));
		}
	}

	public void load(ValueInput input) {
		experience = Math.max(0, input.getIntOr("QuarryXp", 0));
		int i = 0;
		for (ItemStack stack : input.listOrEmpty("QuarryFilter", ItemStack.OPTIONAL_CODEC)) {
			if (i < FILTER_SLOTS) {
				filter.setItem(i++, stack);
			}
		}
		while (i < FILTER_SLOTS) {
			filter.setItem(i++, ItemStack.EMPTY);
		}
	}
}
