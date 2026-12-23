package top.ctnstudio.yearecho.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.ctnstudio.yearecho.world.blockentity.decoration.PaperEntity;
import top.ctnstudio.yearecho.common.decoration.PaperRun;

@Mixin(Minecraft.class)
public abstract class PaperPickMixin {
	@Inject(method = "addCustomNbtData", at = @At("HEAD"), cancellable = true)
	private void yearEcho$pickPaper(ItemStack stack, BlockEntity entity, RegistryAccess registries, CallbackInfo callback) {
		if (entity instanceof PaperEntity paper) {
			PaperRun.copyArtwork(paper, stack);
			callback.cancel();
		}
	}
}
