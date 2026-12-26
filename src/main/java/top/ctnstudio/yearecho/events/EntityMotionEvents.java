package top.ctnstudio.yearecho.events;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.server.physics.EntityMotion;

@EventBusSubscriber(modid = YearEcho.MOD_ID)
public class EntityMotionEvents {
	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void entityJoined(EntityJoinLevelEvent event) {
		FirecrackerWorldEvents.itemJoined(event);
		if (event.getLevel() instanceof ServerLevel server) {
			EntityMotion.joined(server, event.getEntity());
		}
	}

	@SubscribeEvent
	public static void entityLeft(EntityLeaveLevelEvent event) {
		if (event.getLevel() instanceof ServerLevel server) {
			EntityMotion.left(server, event.getEntity());
		}
	}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void entityResized(EntityEvent.Size event) {
		if (event.getEntity().level() instanceof ServerLevel server && event.getEntity().isAddedToLevel()) {
			EntityMotion.queueLanding(server, event.getEntity());
		}
	}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void entityTeleported(EntityTeleportEvent event) {
		if (event.getEntity().level() instanceof ServerLevel server) {
			EntityMotion.queueLanding(server, event.getEntity());
		}
	}

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public static void beforeLevelTick(LevelTickEvent.Pre event) {
		if (event.getLevel() instanceof ServerLevel server) {
			EntityMotion.beforeLevelTick(server);
		}
	}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void afterLevelTick(LevelTickEvent.Post event) {
		if (event.getLevel() instanceof ServerLevel server) {
			EntityMotion.afterLevelTick(server);
		}
	}

	@SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
	public static void beforeEntityTick(EntityTickEvent.Pre event) {
		Entity entity = event.getEntity();
		if (entity.level() instanceof ServerLevel server && !entity.isRemoved()
				&& (!event.isCanceled() || entity.isPassenger())) {
			EntityMotion.beforeEntityTick(server, entity);
		}
	}
}
