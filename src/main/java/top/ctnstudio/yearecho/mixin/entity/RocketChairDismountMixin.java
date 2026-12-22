package top.ctnstudio.yearecho.mixin.entity;

import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.ctnstudio.yearecho.common.entity.firework.RocketChairEntity;

@Mixin(Player.class)
public abstract class RocketChairDismountMixin {
	@Inject(method = "wantsToStopRiding", at = @At("HEAD"), cancellable = true)
	private void yearEcho$guardDismount(CallbackInfoReturnable<Boolean> result) {
		if (((Player) (Object) this).getVehicle() instanceof RocketChairEntity chair && !chair.parked()) {
			result.setReturnValue(false);
		}
	}
}
