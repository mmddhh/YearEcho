package top.ctnstudio.yearecho.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.ctnstudio.yearecho.api.client.HeldItemRenderApi;
import top.ctnstudio.yearecho.client.render.granular.GranularPass;

@Mixin(ItemInHandLayer.class)
public abstract class HeldItemLayerMixin {
	@Inject(method = "renderArmWithItem", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"), cancellable = true)
	private void yearEcho$heldTip(LivingEntity actor, ItemStack stack, ItemDisplayContext display,
	                              HumanoidArm arm, PoseStack poses, MultiBufferSource buffers, int light, CallbackInfo callback) {
		if (actor instanceof Player player && (GranularPass.captureHand(player, stack, arm, poses)
				|| HeldItemRenderApi.renderThirdPerson(player, stack, arm, poses, buffers, light))) {
			poses.popPose();
			callback.cancel();
		}
	}
}
