package top.ctnstudio.yearecho.events;

import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.entity.firework.RocketChairEntity;

import java.util.function.Consumer;

@EventBusSubscriber(modid = YearEcho.MOD_ID)
public class PlayerInteractionEvents {
	private static Consumer<PlayerInteractEvent.RightClickBlock> paperEditor;

	public static void setPaperEditor(Consumer<PlayerInteractEvent.RightClickBlock> editor) {
		paperEditor = editor;
	}

	private static boolean boost(PlayerInteractEvent event) {
		var player = event.getEntity();
		if (!(player.getVehicle() instanceof RocketChairEntity chair) || !RocketChairEntity.isFuel(event.getItemStack())) {
			return false;
		}
		if (!event.getLevel().isClientSide()) {
			chair.feed(event.getItemStack(), player, true);
		}
		return true;
	}

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public static void rightClickItem(PlayerInteractEvent.RightClickItem event) {
		if (NianEvents.blocked(event)) {
			event.setCanceled(true);
		} else {
			if (boost(event)) {
				event.setCanceled(true);
				event.setCancellationResult(InteractionResult.SUCCESS);
			}
		}
	}

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public static void rightClickBlock(PlayerInteractEvent.RightClickBlock event) {
		if (NianEvents.blocked(event)) {
			event.setCanceled(true);
			return;
		}
		if (boost(event)) {
			event.setCanceled(true);
			event.setCancellationResult(InteractionResult.SUCCESS);
			return;
		}
		if (event.getLevel().isClientSide()) {
			paperEditor.accept(event);
			if (event.isCanceled()) {
				return;
			}
		}
		FestivalOfferingEvents.offerKitchenGodCandy(event);
		if (!event.isCanceled()) {
			FirecrackerWorldEvents.rightClickBlock(event);
		}
	}

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public static void entityInteract(PlayerInteractEvent.EntityInteract event) {
		if (NianEvents.blocked(event)) {
			event.setCanceled(true);
			return;
		}
		FestivalVisitEvents.visit(event);
	}

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public static void entityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
		if (NianEvents.blocked(event)) {
			event.setCanceled(true);
		} else {
			if (boost(event)) {
				event.setCanceled(true);
				event.setCancellationResult(InteractionResult.SUCCESS);
			} else {
				FirecrackerWorldEvents.entityInteractSpecific(event);
			}
		}
	}
}
