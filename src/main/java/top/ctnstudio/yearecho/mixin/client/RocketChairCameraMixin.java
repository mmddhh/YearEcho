package top.ctnstudio.yearecho.mixin.client;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.ctnstudio.yearecho.client.firework.RocketChairClient;
import top.ctnstudio.yearecho.common.entity.firework.RocketChairEntity;

@Mixin(Camera.class)
public abstract class RocketChairCameraMixin {
	@Shadow @Final private Quaternionf rotation;
	@Shadow @Final private Vector3f forwards;
	@Shadow @Final private Vector3f up;
	@Shadow @Final private Vector3f left;
	@Shadow private float xRot;
	@Shadow private float yRot;
	@Shadow private float roll;
	@Shadow public abstract float getPartialTickTime();
	@Shadow protected abstract void setPosition(Vec3 position);

	@ModifyArg(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getMaxZoom(F)F"), index = 0)
	private float yearEcho$chairZoom(float distance) {
		var mc = Minecraft.getInstance();
		if (mc.player == null || mc.getCameraEntity() != mc.player || !(mc.player.getVehicle() instanceof RocketChairEntity chair)) {
			return distance;
		}
		double height = RocketChairEntity.SEAT + mc.player.getEyeHeight() - mc.player.getVehicleAttachmentPoint(chair).y;
		setPosition(chair.getPosition(getPartialTickTime()).add(0, height + 1.35, 0));
		return 7.8F + Math.min(1.8F, chair.boost() * 0.36F);
	}

	// NeoForge 在 setup 内派发 ComputeCameraAngles 并写入欧拉角，最后再合成座舱视图。
	@Inject(method = "setup", at = @At("RETURN"))
	private void yearEcho$cockpit(BlockGetter level, Entity entity, boolean detached, boolean reverse, float partial,
	                              CallbackInfo callback) {
		var player = Minecraft.getInstance().player;
		if (detached || entity != player || !(entity.getVehicle() instanceof RocketChairEntity chair)) {
			return;
		}
		setPosition(chair.eyeAnchor(partial));
		rotation.set(RocketChairClient.cockpitRotation(player, chair, partial));
		forwards.set(0, 0, -1).rotate(rotation);
		up.set(0, 1, 0).rotate(rotation);
		left.set(-1, 0, 0).rotate(rotation);
		// 原版视锥刷新还会读取欧拉角，渲染矩阵仍直接使用上面的四元数。
		double horizontal = Math.hypot(forwards.x, forwards.z);
		xRot = (float) Math.atan2(-forwards.y, horizontal) * Mth.RAD_TO_DEG;
		if (horizontal > 1E-6) {
			yRot = (float) Math.atan2(-forwards.x, forwards.z) * Mth.RAD_TO_DEG;
			roll = (float) Math.atan2(left.y, up.y) * Mth.RAD_TO_DEG;
		}
	}
}
