package top.ctnstudio.yearecho.events;

import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.entity.firework.RocketChairEntity;

@EventBusSubscriber(modid = YearEcho.MOD_ID)
public final class RocketChairEvents {
	private static boolean boost(PlayerInteractEvent event) {
		var player = event.getEntity();
		if (!(player.getVehicle() instanceof RocketChairEntity chair) || !RocketChairEntity.isFuel(event.getItemStack())) return false;
		if (!event.getLevel().isClientSide) chair.feed(event.getItemStack(), player, true);
		return true;
	}

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public static void item(PlayerInteractEvent.RightClickItem event) {
		if (!boost(event)) return;
		event.setCanceled(true);
		event.setCancellationResult(InteractionResult.SUCCESS);
	}

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public static void block(PlayerInteractEvent.RightClickBlock event) {
		if (!boost(event)) return;
		event.setCanceled(true);
		event.setCancellationResult(InteractionResult.SUCCESS);
	}

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public static void entity(PlayerInteractEvent.EntityInteractSpecific event) {
		if (!boost(event)) return;
		event.setCanceled(true);
		event.setCancellationResult(InteractionResult.SUCCESS);
	}
}
