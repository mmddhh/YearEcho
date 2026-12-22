package top.ctnstudio.yearecho.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import top.ctnstudio.yearecho.common.entity.firework.RocketChairEntity;

@Mixin(LocalPlayer.class)
public abstract class RocketChairLocalPlayerMixin {
	// 火箭椅只上报操控输入，不能把预测坐标作为载具移动包回传。
	@WrapOperation(method = "tick", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/Entity;isControlledByLocalInstance()Z"))
	private boolean yearEcho$sendChairInputOnly(Entity vehicle, Operation<Boolean> original) {
		return !(vehicle instanceof RocketChairEntity) && original.call(vehicle);
	}
}
