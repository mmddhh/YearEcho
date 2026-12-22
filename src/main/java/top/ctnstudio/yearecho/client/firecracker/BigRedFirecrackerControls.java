package top.ctnstudio.yearecho.client.firecracker;

import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.client.event.InputEvent;
import top.ctnstudio.yearecho.common.entity.firecracker.BigRedFirecracker;

public final class BigRedFirecrackerControls {
	public static void use(InputEvent.InteractionKeyMappingTriggered event) {
		if (!event.isUseItem() || event.getHand() != InteractionHand.MAIN_HAND) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		var player = client.player;
		if (player == null || client.gameMode == null || player.isSpectator()) {
			return;
		}
		BigRedFirecracker red = BigRedFirecracker.pulledBy(player);
		if (red == null) {
			return;
		}
		client.gameMode.interact(player, red, red.hand());
		event.setSwingHand(false);
		event.setCanceled(true);
	}
}
