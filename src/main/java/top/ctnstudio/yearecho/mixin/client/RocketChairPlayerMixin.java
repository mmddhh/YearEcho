package top.ctnstudio.yearecho.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.ctnstudio.yearecho.client.render.entity.RocketChairRenderer;
import top.ctnstudio.yearecho.common.entity.firework.RocketChairEntity;

@Mixin(PlayerRenderer.class)
public abstract class RocketChairPlayerMixin {
	@Inject(method = "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",
			at = @At("HEAD"), cancellable = true)
	private void yearEcho$seat(AbstractClientPlayer player, PoseStack poses, float bob, float yaw, float partial,
							   float scale, CallbackInfo callback) {
		if (player.getVehicle() instanceof RocketChairEntity chair) {
			var attachment = player.getVehicleAttachmentPoint(chair);
			var offset = chair.seatAnchor(partial).subtract(attachment).subtract(player.getPosition(partial));
			poses.translate(offset.x / scale, offset.y / scale, offset.z / scale);
			RocketChairRenderer.pose(poses, chair, partial, attachment.y / scale);
			callback.cancel();
		}
	}
}
