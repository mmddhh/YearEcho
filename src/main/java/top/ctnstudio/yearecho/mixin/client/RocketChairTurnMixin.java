package top.ctnstudio.yearecho.mixin.client;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.ctnstudio.yearecho.client.firework.RocketChairClient;
import top.ctnstudio.yearecho.world.entity.firework.RocketChairEntity;

@Mixin(Entity.class)
public abstract class RocketChairTurnMixin {
	@Inject(method = "turn", at = @At("HEAD"))
	private void yearEcho$turnChair(double horizontal, double vertical, CallbackInfo ci) {
		if ((Object) this instanceof LocalPlayer player && player.getVehicle() instanceof RocketChairEntity chair) {
			RocketChairClient.turn(player, chair, (float) vertical * 0.15F);
		}
	}
}
