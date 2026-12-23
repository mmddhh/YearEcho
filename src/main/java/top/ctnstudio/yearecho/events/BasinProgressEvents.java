package top.ctnstudio.yearecho.events;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.gameplay.festival.FestivalProgress;
import top.ctnstudio.yearecho.registry.YearEchoItems;
import top.ctnstudio.yearecho.server.physics.BasinProgress;

@EventBusSubscriber(modid = YearEcho.MOD_ID)
public class BasinProgressEvents {
	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void killed(LivingDeathEvent event) {
		if (event.getEntity() instanceof Enemy && event.getSource().getEntity() instanceof ServerPlayer killer
				&& killer.getItemBySlot(EquipmentSlot.HEAD).is(YearEchoItems.IRON_BASIN.get())) {
			FestivalProgress.trigger(killer, "basin_helmet_combat");
		}
	}

	@SubscribeEvent
	public static void playerTick(PlayerTickEvent.Post event) {
		if (event.getEntity() instanceof ServerPlayer player) {
			BasinProgress.tick(player);
		}
		LanternViewingEvents.watchLantern(event);
	}
}
