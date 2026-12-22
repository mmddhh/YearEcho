package top.ctnstudio.yearecho.registry;

import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.advancement.SimpleEventTrigger;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

public final class YearEchoCriteriaTriggers {
	public static final DeferredRegister<CriterionTrigger<?>> TRIGGERS =
			DeferredRegister.create(Registries.TRIGGER_TYPE, YearEcho.MOD_ID);

	public static final DeferredHolder<CriterionTrigger<?>, SimpleEventTrigger> SNAP_POP =
			TRIGGERS.register("snap_pop", SimpleEventTrigger::new);
	public static final DeferredHolder<CriterionTrigger<?>, SimpleEventTrigger> SPARKLER_NIGHT =
			TRIGGERS.register("sparkler_night", SimpleEventTrigger::new);
	public static final DeferredHolder<CriterionTrigger<?>, SimpleEventTrigger> BOW_SHOT =
			TRIGGERS.register("bow_shot", SimpleEventTrigger::new);
	public static final DeferredHolder<CriterionTrigger<?>, SimpleEventTrigger> BLAST_FISHING =
			TRIGGERS.register("blast_fishing", SimpleEventTrigger::new);
	public static final DeferredHolder<CriterionTrigger<?>, SimpleEventTrigger> SHATTER_FRAGILE =
			TRIGGERS.register("shatter_fragile", SimpleEventTrigger::new);
	public static final DeferredHolder<CriterionTrigger<?>, SimpleEventTrigger> CHEST_PRANK =
			TRIGGERS.register("chest_prank", SimpleEventTrigger::new);
	public static final DeferredHolder<CriterionTrigger<?>, SimpleEventTrigger> SKY_RIDER =
			TRIGGERS.register("sky_rider", SimpleEventTrigger::new);
	public static final DeferredHolder<CriterionTrigger<?>, SimpleEventTrigger> BASIN_HEAD =
			TRIGGERS.register("basin_head", SimpleEventTrigger::new);
	public static final DeferredHolder<CriterionTrigger<?>, SimpleEventTrigger> KITCHEN_GOD_OFFERING =
			TRIGGERS.register("kitchen_god_offering", SimpleEventTrigger::new);

	private static final Map<String, Supplier<SimpleEventTrigger>> FESTIVAL = new LinkedHashMap<>();

	static {
		registerFestival("hang_lantern");
		registerFestival("decorate_home");
		registerFestival("door_god_ward");
		registerFestival("share_feast");
		registerFestival("dumpling_luck");
		registerFestival("string_and_bamboo");
		registerFestival("fuse_chain");
		registerFestival("red_envelope_visit");
		registerFestival("nian_boss_clear");
		registerFestival("watch_lantern");
		registerFestival("solve_riddle");
		registerFestival("eat_yuanxiao");
		registerFestival("five_in_one_tick");
		registerFestival("chain_25_bursts");
		registerFestival("long_fuse_32");
		registerFestival("triple_two_stage");
		registerFestival("waxed_underwater_firework");
		registerFestival("incense_ignite_firecracker");
		registerFestival("three_incense_lit");
		registerFestival("basin_sky_high");
		registerFestival("basin_rider_launch");
		registerFestival("basin_impact_kill");
		registerFestival("lava_basin_float");
		registerFestival("basin_helmet_combat");
		registerFestival("slime_glue_mob_detonate");
		registerFestival("slime_glue_wall_ceiling");
		registerFestival("last_moment_throw");
		registerFestival("hopper_or_gui_chest_prank");
		registerFestival("chain_container_blast");
		registerFestival("rain_snow_dud");
		registerFestival("flame_bow_auto_ignite");
		registerFestival("long_range_snap_hit");
		registerFestival("safe_viewing_distance");
		registerFestival("open_air_safe_launch");
		registerFestival("wan_hu_firework");
		registerFestival("splash_water_extinguish");
		registerFestival("hand_blast_warning");
		registerFestival("basin_self_hazard_warning");
		registerFestival("no_harm_villager_pet");
		registerFestival("green_new_year");
		registerFestival("civilized_firework_time");
		registerFestival("bamboo_scare_mobs");
		registerFestival("upside_down_fu");
		registerFestival("brush_write_couplet");
	}

	private static void registerFestival(String name) {
		FESTIVAL.put(name, TRIGGERS.register(name, SimpleEventTrigger::new));
	}

	public static SimpleEventTrigger festival(String name) {
		return FESTIVAL.get(name).get();
	}
}
