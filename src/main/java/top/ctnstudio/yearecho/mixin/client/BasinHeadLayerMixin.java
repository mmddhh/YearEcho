package top.ctnstudio.yearecho.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.ctnstudio.yearecho.client.decoration.BasinHeadwear;

@Mixin(CustomHeadLayer.class)
public abstract class BasinHeadLayerMixin {
	@Inject(method = "render", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/entity/layers/CustomHeadLayer;translateToHead(Lcom/mojang/blaze3d/vertex/PoseStack;Z)V"), cancellable = true)
	private void yearEcho$headwear(PoseStack poses, MultiBufferSource buffers, int light,
	                               LivingEntity entity, float swing, float amount, float partialTick,
	                               float age, float yaw, float pitch, CallbackInfo callback) {
		var headwear = BasinHeadwear.of(entity.getItemBySlot(EquipmentSlot.HEAD));
		if (headwear == null) {
			return;
		}
		headwear.render(poses, buffers, light);
		poses.popPose();
		callback.cancel();
	}
}
