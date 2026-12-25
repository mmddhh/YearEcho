package top.ctnstudio.yearecho.network.serverbound;

import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.world.menu.RedEnvelopeMenu;
import top.ctnstudio.yearecho.world.entity.firework.RocketChairEntity;

public class ServerActions {
	public static void drive(@Nullable Player player, RocketChairInputPayload input) {
		if (player == null || !(player.getVehicle() instanceof RocketChairEntity chair)) {
			return;
		}

		if (input.dismountPressed()) {
			player.stopRiding();
			return;
		}

		if (Float.isFinite(input.lookYaw()) && Float.isFinite(input.lookPitch())) {
			chair.control(input);
		}
	}

	static void seal(@Nullable Player sender, int menuId, String wish) {
		if (sender instanceof ServerPlayer player && player.containerMenu instanceof RedEnvelopeMenu menu
				&& menu.containerId == menuId) {
			menu.seal(player, wish);
		}
	}
}
