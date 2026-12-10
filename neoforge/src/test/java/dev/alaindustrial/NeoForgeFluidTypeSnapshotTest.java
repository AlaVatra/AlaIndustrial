package dev.alaindustrial;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.alaindustrial.fluid.LegacyFluidIds;
import dev.alaindustrial.junit.StopEphemeralServerBeforeFmlTeardown;
import dev.alaindustrial.registry.ModFluidsManifest;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.ExtendedFluidProperties;
import net.neoforged.testframework.junit.EphemeralTestServerProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * L1.5 characterization of the NeoForge settings of the mod's fluids (MOD-708, batch 0; MOD-1059): which fluids
 * exist, every NeoForge property each declares, and which fluid every id a world may name resolves to. NeoForge
 * only: the settings are NeoForge's API; Fabric's attributes are pinned by {@code FluidAttributesSnapshotGameTest}.
 *
 * <p>Minecraft 26.4 NeoForge has no {@code FluidType} any more: its settings moved onto the fluid itself, as the
 * {@link ExtendedFluidProperties} built from NeoForge's extension of {@code Fluid.Properties}
 * ({@code ModFluidsNeoForge.extendedProperties}). Every instance field of that class is read, by reflection, as
 * {@code name=value}, so a property not exposed through a getter is pinned as well; the sound map is read as its
 * sorted keys and sound ids, and the description id through its getter, because the field is filled lazily.
 * Density, viscosity and temperature have no NeoForge counterpart on 26.4, so they leave this lane.
 *
 * <p>26.4 also keeps one fluid per liquid; the 26.3 flowing ids are read as the fluid they became
 * ({@link LegacyFluidIds}), and the {@code id} lines pin that every id of the old reference still names a fluid.
 *
 * <p><b>Updated only by hand</b> from the actual lines this test prints on a mismatch, in a commit that
 * names the behaviour change (ADR-032).
 */
@ExtendWith(EphemeralTestServerProvider.class)
@ExtendWith(StopEphemeralServerBeforeFmlTeardown.class)
class NeoForgeFluidTypeSnapshotTest {

	/** The fourteen fluid ids of the 26.3 reference, in registration order: eight fluids and six legacy ids. */
	private static final List<String> FLUIDS = List.of("oil", "flowing_oil", "diesel", "flowing_diesel",
			"fuel_oil", "flowing_fuel_oil", "biofuel", "flowing_biofuel", "nutrient_solution",
			"flowing_nutrient_solution", "honey", "flowing_honey", "steam", "experience");

	/** The settings every mod fluid shares; only {@code canDrown} and {@code descriptionId} vary. */
	private static String settings(boolean canDrown, String descriptionId) {
		return " adjacentPathType=WATER_BORDER canDrown=" + canDrown + " canExtinguish=false canHydrate=false"
				+ " canPushEntity=false descriptionId=" + descriptionId + " dripInfo=null itemMovementMultiplier=0.99"
				+ " lightEmission=0 pathType=WATER rarity=COMMON sounds={} supportsBoating=false";
	}

	/** The reference: the mod's fluids by id, then the fluid each id of the 26.3 reference names. */
	static final List<String> EXPECTED = List.of(
			"fluid biofuel" + settings(false, "block.alaindustrial.biofuel"),
			"fluid diesel" + settings(false, "block.alaindustrial.diesel"),
			"fluid experience" + settings(false, "fluid.alaindustrial.experience"),
			"fluid fuel_oil" + settings(false, "block.alaindustrial.fuel_oil"),
			"fluid honey" + settings(false, "block.alaindustrial.honey"),
			"fluid nutrient_solution" + settings(false, "block.alaindustrial.nutrient_solution"),
			// MOD-1059: crude oil drowns through this flag on 26.4 (NeoForge's breathing hook reads it); on 26.3
			// the drowning came from a mixin with no NeoForge target, and the type said false.
			"fluid oil" + settings(true, "block.alaindustrial.oil"),
			"fluid steam" + settings(false, "fluid.alaindustrial.steam"),
			"id oil -> alaindustrial:oil",
			"id flowing_oil -> alaindustrial:oil",
			"id diesel -> alaindustrial:diesel",
			"id flowing_diesel -> alaindustrial:diesel",
			"id fuel_oil -> alaindustrial:fuel_oil",
			"id flowing_fuel_oil -> alaindustrial:fuel_oil",
			"id biofuel -> alaindustrial:biofuel",
			"id flowing_biofuel -> alaindustrial:biofuel",
			"id nutrient_solution -> alaindustrial:nutrient_solution",
			"id flowing_nutrient_solution -> alaindustrial:nutrient_solution",
			"id honey -> alaindustrial:honey",
			"id flowing_honey -> alaindustrial:honey",
			"id steam -> alaindustrial:steam",
			"id experience -> alaindustrial:experience");

	/** Every instance field of {@code properties} but its owner, as sorted {@code name=value} pairs. */
	static String properties(ExtendedFluidProperties properties) throws IllegalAccessException {
		TreeMap<String, String> values = new TreeMap<>();
		for (Field field : ExtendedFluidProperties.class.getDeclaredFields()) {
			if (Modifier.isStatic(field.getModifiers()) || field.getName().equals("owner")) {
				continue;
			}
			field.setAccessible(true);
			Object value = field.get(properties);
			if (value instanceof java.util.Map<?, ?> map) {
				TreeMap<String, String> sounds = new TreeMap<>();
				for (java.util.Map.Entry<?, ?> entry : map.entrySet()) {
					Object sound = entry.getValue();
					sounds.put(String.valueOf(entry.getKey()), sound instanceof net.minecraft.sounds.SoundEvent event
							? event.location().toString() : String.valueOf(sound));
				}
				value = sounds;
			}
			values.put(field.getName(), String.valueOf(value));
		}
		// Filled on first read; the getter is what every caller sees.
		values.put("descriptionId", properties.getDescriptionId());
		StringBuilder line = new StringBuilder();
		values.forEach((name, value) -> line.append(' ').append(name).append('=').append(value));
		return line.toString();
	}

	/** The lines this loader produces: the mod's fluids sorted by id, then the reference ids in order. */
	static List<String> capture() throws IllegalAccessException {
		List<String> lines = new ArrayList<>();
		TreeMap<String, Fluid> fluids = new TreeMap<>();
		for (Fluid fluid : BuiltInRegistries.FLUID) {
			Identifier key = BuiltInRegistries.FLUID.getKey(fluid);
			if (Industrialization.MOD_ID.equals(key.getNamespace())) {
				fluids.put(key.getPath(), fluid);
			}
		}
		for (var entry : fluids.entrySet()) {
			lines.add("fluid " + entry.getKey() + properties(entry.getValue().getExtendedProperties()));
		}
		for (String path : FLUIDS) {
			Identifier id = Industrialization.id(path);
			if (!BuiltInRegistries.FLUID.containsKey(id)) {
				lines.add("id " + path + " unregistered");
				continue;
			}
			lines.add("id " + path + " -> " + BuiltInRegistries.FLUID.getKey(BuiltInRegistries.FLUID.getValue(id)));
		}
		return lines;
	}

	/**
	 * @implements MOD-708-FLD04 — the mod's NeoForge fluid settings keep every property, and every fluid id
	 *     keeps naming its fluid
	 */
	@Test
	void fluidTypesMatchTheReference() throws IllegalAccessException {
		assertEquals(String.join("\n", EXPECTED), String.join("\n", capture()),
				"MOD-708: NeoForge fluid settings differ from the reference; if intended, copy the actual lines");
	}

	/**
	 * @implements MOD-728-AC2 — every form of every {@code ModFluidsManifest} entry reports, through its
	 *     NeoForge settings, the entry's name key (26.4: NeoForge no longer carries viscosity, temperature or
	 *     the lighter-than-air sign, MOD-1059), and every legacy flowing id names the entry's fluid
	 */
	@Test
	void fluidTypesFollowTheManifest() {
		List<String> wrong = new ArrayList<>();
		for (ModFluidsManifest.FluidDef<?> def : ModFluidsManifest.FLUIDS) {
			Fluid own = BuiltInRegistries.FLUID.getValue(Industrialization.id(def.id()));
			List<String> forms = def.hasFlowing() ? List.of(def.id(), def.flowingId()) : List.of(def.id());
			for (String path : forms) {
				Fluid fluid = BuiltInRegistries.FLUID.getValue(Industrialization.id(path));
				String expected = def.id() + "/" + def.descriptionId();
				String actual = (fluid == own ? def.id() : String.valueOf(BuiltInRegistries.FLUID.getKey(fluid)))
						+ "/" + fluid.getExtendedProperties().getDescriptionId();
				if (!expected.equals(actual)) {
					wrong.add(path + ": expected " + expected + ", got " + actual);
				}
			}
		}
		assertEquals(List.of(), wrong, "MOD-728: NeoForge fluid settings differ from ModFluidsManifest");
	}
}
