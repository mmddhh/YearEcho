package top.ctnstudio.yearecho.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.ctnstudio.yearecho.client.effect.firecracker.PaperDebris;

@Mixin(ClientPacketListener.class)
public abstract class PaperExplosionMixin {
	@Inject(method = "handleExplosion", at = @At("TAIL"))
	private void yearEcho$disturbPaper(ClientboundExplodePacket packet, CallbackInfo callback) {
		var level = Minecraft.getInstance().level;
		if (level != null) {
			PaperDebris.burst(level, new Vec3(packet.getX(), packet.getY(), packet.getZ()), 0);
		}
	}
}
