package dev.alaindustrial.registry.neoforge;

import com.mojang.serialization.MapCodec;
import dev.alaindustrial.Industrialization;
import dev.alaindustrial.registry.ModDispenseBehaviors;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.dispenser.DispenseBehavior;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * NeoForge dispense-behaviour-type registration: a replay of the shared {@link ModDispenseBehaviors#TYPES} list
 * (MOD-1059), mirroring {@link ModLootConditionsNeoForge}.
 *
 * <p>NeoForge freezes the vanilla {@code DISPENSE_BEHAVIOR_TYPE} registry before mod construction, so the codecs
 * declared in {@code common} cannot self-register there; this {@link DeferredRegister} adds them on the mod bus.
 * There is no handle to bind — a {@code dispense_behavior} list names a type by id.
 */
public final class ModDispenseBehaviorsNeoForge {

	public static final DeferredRegister<MapCodec<? extends DispenseBehavior>> DISPENSE_BEHAVIOR_TYPES =
			DeferredRegister.create(Registries.DISPENSE_BEHAVIOR_TYPE, Industrialization.MOD_ID);

	/** Every shared entry, queued the moment this class loads. */
	private static final List<DeferredHolder<MapCodec<? extends DispenseBehavior>, ?>> REGISTERED = registerAll();

	private static List<DeferredHolder<MapCodec<? extends DispenseBehavior>, ?>> registerAll() {
		List<DeferredHolder<MapCodec<? extends DispenseBehavior>, ?>> registered = new ArrayList<>();
		for (ModDispenseBehaviors.Entry entry : ModDispenseBehaviors.TYPES) {
			registered.add(DISPENSE_BEHAVIOR_TYPES.register(entry.id().getPath(), entry.codec()));
		}
		return List.copyOf(registered);
	}

	/** Class-load trigger for the {@code @Mod} ctor; also checks the replay covered the whole list. */
	public static void init() {
		if (REGISTERED.size() != ModDispenseBehaviors.TYPES.size()) {
			throw new IllegalStateException("ModDispenseBehaviorsNeoForge registered " + REGISTERED.size() + " of "
					+ ModDispenseBehaviors.TYPES.size() + " shared dispense behaviour types");
		}
	}

	private ModDispenseBehaviorsNeoForge() {
	}
}
