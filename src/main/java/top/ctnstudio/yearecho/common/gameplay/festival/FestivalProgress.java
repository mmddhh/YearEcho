package top.ctnstudio.yearecho.common.gameplay.festival;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.registry.YearEchoCriteriaTriggers;

public final class FestivalProgress {
	public static final ResourceLocation LABA_PREP = YearEcho.id("laba_prep");
	public static final ResourceLocation KITCHEN_GOD_BLESSING = YearEcho.id("kitchen_god_blessing");
	private static final String BURST = YearEcho.MOD_ID + ":burst";

	public static boolean hasCompleted(ServerPlayer player, ResourceLocation id) {
		AdvancementHolder advancement = player.serverLevel().getServer().getAdvancements().get(id);
		return advancement != null && player.getAdvancements().getOrStartProgress(advancement).isDone();
	}

	public static void ignited(ServerPlayer player) {
		if (player != null) {
			NianEncounter.ignite(player);
		}
	}

	public static void burst(ServerPlayer player) {
		if (player == null) {
			return;
		}
		CompoundTag data = player.getPersistentData();
		CompoundTag saved = data.getCompound(Player.PERSISTED_NBT_TAG);
		saved.putBoolean(BURST, true);
		data.put(Player.PERSISTED_NBT_TAG, saved);
	}

	public static void trigger(ServerPlayer player, String event) {
		if (player == null) {
			return;
		}
		if (KITCHEN_GOD_BLESSING.getPath().equals(event)) {
			YearEchoCriteriaTriggers.KITCHEN_GOD_OFFERING.get().trigger(player);
			return;
		}
		YearEchoCriteriaTriggers.festival(event).trigger(player);
		if (event.equals("hang_lantern") || event.equals("decorate_home")) {
			checkGreenNewYear(player);
		}
	}

	public static void checkGreenNewYear(ServerPlayer player) {
		if (!player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getBoolean(BURST)
				&& hasCompleted(player, YearEcho.id("lantern_and_couplet"))
				&& hasCompleted(player, YearEcho.id("sparkler_night"))) {
			trigger(player, "green_new_year");
		}
	}

	public static String guidePage(ServerPlayer player) {
		if (hasCompleted(player, YearEcho.id("lantern_festival_finale"))) {
			return "reunion";
		}
		if (!hasCompleted(player, LABA_PREP)) {
			return "prepare";
		}
		if (!hasCompleted(player, KITCHEN_GOD_BLESSING)) {
			return "offer";
		}
		if (!hasCompleted(player, YearEcho.id("lantern_and_couplet"))) {
			return "decorate";
		}
		if (!hasCompleted(player, YearEcho.id("door_god_ward"))) {
			return "ward";
		}
		if (!hasCompleted(player, YearEcho.id("reunion_dumpling_luck"))) {
			return "feast";
		}
		if (!hasCompleted(player, YearEcho.id("red_envelope_visit"))) {
			return "visit";
		}
		return "finale";
	}
}
