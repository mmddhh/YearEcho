package top.ctnstudio.yearecho.mixin.client;

import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.ctnstudio.yearecho.api.firework.FireworkProgram;
import top.ctnstudio.yearecho.client.effect.firecracker.FirecrackerEffects;
import top.ctnstudio.yearecho.client.firework.BloomEffects;
import top.ctnstudio.yearecho.common.firework.ShowItems;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;

@Mixin(FireworkRocketEntity.class)
public abstract class ShowBloomMixin {
	@Inject(method = "handleEntityEvent", at = @At("HEAD"), cancellable = true)
	private void yearEcho$bloom(byte event, CallbackInfo callback) {
		if (event != 17) {
			return;
		}
		FireworkRocketEntity rocket = (FireworkRocketEntity) (Object) this;
		var stack = rocket.getItem();
		if (!stack.has(YearEchoDataComponents.FIREWORK_TUBE_LAUNCH.get()) && FireworkProgram.decode(ShowItems.data(stack)) == null) {
			FirecrackerEffects.rocketBurst(rocket.level(), rocket.position());
			return;
		}
		BloomEffects.physical(rocket, stack);
		callback.cancel();
	}
}
