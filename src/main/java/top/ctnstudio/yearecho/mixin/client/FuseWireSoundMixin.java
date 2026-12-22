package top.ctnstudio.yearecho.mixin.client;

import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.ctnstudio.yearecho.client.effect.FuseSound;
import top.ctnstudio.yearecho.common.blockentity.firecracker.FuseWireBlockEntity;

@Mixin(FuseWireBlockEntity.class)
public abstract class FuseWireSoundMixin {
	@Inject(method = "tickClient", at = @At("RETURN"))
	private void yearEcho$burn(Level level, CallbackInfo callback) {
		var wire = (FuseWireBlockEntity) (Object) this;
		if (wire.isBurning() && !wire.isClientFinished() && !wire.isRemoved()) {
			FuseSound.sustain(wire, wire.getBlockPos().getCenter(), false);
		}
	}
}
