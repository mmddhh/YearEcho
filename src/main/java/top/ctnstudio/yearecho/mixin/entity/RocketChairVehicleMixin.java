package top.ctnstudio.yearecho.mixin.entity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import top.ctnstudio.yearecho.common.entity.firework.RocketChairEntity;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class RocketChairVehicleMixin {
	// 服务端只接受操控输入，座椅位置始终由服务端物理决定。
	@WrapOperation(method = "handleMoveVehicle", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/Entity;getControllingPassenger()Lnet/minecraft/world/entity/LivingEntity;"))
	private LivingEntity yearEcho$serverFlight(Entity vehicle, Operation<LivingEntity> original) {
		return vehicle instanceof RocketChairEntity ? null : original.call(vehicle);
	}
}
