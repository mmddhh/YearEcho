package top.ctnstudio.yearecho.mixin.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.ctnstudio.yearecho.api.client.HeldItemRenderApi;
import top.ctnstudio.yearecho.client.render.granular.GrainPose;

@Mixin(HumanoidModel.class)
public abstract class HeldArmMixin {
	@Shadow
	@Final
	public ModelPart leftArm;
	@Shadow
	@Final
	public ModelPart rightArm;
	@Shadow
	@Final
	public ModelPart body;

	@Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
	private void yearEcho$raiseArms(LivingEntity actor, float swing, float amount, float time,
	                                float yaw, float pitch, CallbackInfo callback) {
		if (!(actor instanceof Player player)) {
			return;
		}
		boolean left = player.getMainArm() == HumanoidArm.LEFT;
		HeldItemRenderApi.animateArm(leftArm, left ? player.getMainHandItem() : player.getOffhandItem(), true, time, pitch);
		HeldItemRenderApi.animateArm(rightArm, left ? player.getOffhandItem() : player.getMainHandItem(), false, time, pitch);
		GrainPose.animate(player, leftArm, rightArm, body, time, pitch);
	}
}
