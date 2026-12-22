package top.ctnstudio.yearecho.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import top.ctnstudio.yearecho.common.entity.firework.RocketChairEntity;

@Mixin(ClientPacketListener.class)
public abstract class RocketChairTrackingMixin {
	// 让原版继续解码相对坐标并交给火箭椅的 lerpTo 做预测纠偏。
	@WrapOperation(method = {"handleMoveEntity", "handleTeleportEntity"}, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/Entity;isControlledByLocalInstance()Z"))
	private boolean yearEcho$acceptChairUpdates(Entity vehicle, Operation<Boolean> original) {
		return !(vehicle instanceof RocketChairEntity) && original.call(vehicle);
	}
}
