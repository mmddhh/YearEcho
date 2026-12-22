package top.ctnstudio.yearecho.mixin.client;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import top.ctnstudio.yearecho.common.entity.firework.RocketChairEntity;

@Mixin(Camera.class)
public abstract class RocketChairCameraMixin {
	@Shadow public abstract Vec3 getPosition();
	@Shadow protected abstract void setPosition(Vec3 position);

	@ModifyArg(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getMaxZoom(F)F"), index = 0)
	private float yearEcho$chairZoom(float distance) {
		var mc = Minecraft.getInstance();
		if (mc.player == null || mc.getCameraEntity() != mc.player || !(mc.player.getVehicle() instanceof RocketChairEntity chair)) {
			return distance;
		}
		setPosition(getPosition().add(0, 1.35, 0));
		return 7.8F + Math.min(1.8F, chair.boost() * 0.36F);
	}
}
