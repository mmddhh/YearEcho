package top.ctnstudio.yearecho.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.ctnstudio.yearecho.client.decoration.FirstPersonParticleManager;
import top.ctnstudio.yearecho.client.decoration.SparklerHand;

@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
	@Inject(method = "renderItem", at = @At("HEAD"))
	private void yearEcho$fuse(LivingEntity actor, ItemStack stack, ItemDisplayContext display, boolean left,
	                           PoseStack poses, MultiBufferSource buffers, int light, CallbackInfo callback) {
		if (display.firstPerson() && actor instanceof LocalPlayer player) {
			SparklerHand.renderFuse(player, stack, display, left, poses);
		}
	}

	@Inject(method = "renderHandsWithItems", at = @At("TAIL"))
	private void yearEcho$handParticles(float partialTick, PoseStack poses, MultiBufferSource.BufferSource buffers,
	                                    LocalPlayer player, int light, CallbackInfo callback) {
		var minecraft = Minecraft.getInstance();
		FirstPersonParticleManager.renderHandParticles(minecraft.gameRenderer.lightTexture(), minecraft.getTextureManager(), partialTick);
	}
}
