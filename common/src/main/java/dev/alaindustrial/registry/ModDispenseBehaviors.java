package dev.alaindustrial.registry;

import com.mojang.serialization.MapCodec;
import dev.alaindustrial.item.wearable.SuitDispenseBehavior;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.dispenser.DispenseBehavior;
import net.minecraft.resources.Identifier;

/**
 * The mod's dispense behaviour types (MOD-1059): one shared list, replayed into
 * {@code BuiltInRegistries.DISPENSE_BEHAVIOR_TYPE} by every loader. Since Minecraft 26.4 an item's dispenser
 * action is a list in the {@code dispense_behavior} datapack registry ({@code data/<ns>/dispense_behavior/}),
 * and every entry of such a list names a type registered here or by vanilla. The lists themselves are data.
 */
public final class ModDispenseBehaviors {

	public record Entry(Identifier id, Supplier<MapCodec<? extends DispenseBehavior>> codec) {
	}

	public static final List<Entry> TYPES = List.of(
			new Entry(SuitDispenseBehavior.TYPE_ID, () -> SuitDispenseBehavior.MAP_CODEC));

	private ModDispenseBehaviors() {
	}
}
