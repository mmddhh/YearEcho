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
		if (player == null || client.gameMode == null || !player.isShiftKeyDown() || player.isSpectator()) {
			return;
		}
		BigRedFirecracker red = BigRedFirecracker.pulledBy(player);
		if (red == null) {
			return;
		}
		// 最后一节也允许在空中松手。服务端根据手中的末节核对持有者和交互距离。
		client.gameMode.interact(player, red, red.hand());
		event.setSwingHand(false);
		event.setCanceled(true);
	}
}
