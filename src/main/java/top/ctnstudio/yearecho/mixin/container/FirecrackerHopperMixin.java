package top.ctnstudio.yearecho.mixin.container;

import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.ctnstudio.yearecho.server.firecracker.FirecrackerScheduler;
import top.ctnstudio.yearecho.server.firecracker.PyroProgress;

@Mixin(HopperBlockEntity.class)
public abstract class FirecrackerHopperMixin {
	@Inject(method = "tryMoveInItem", at = @At("RETURN"))
	private static void yearEcho$trackTransfer(Container source, Container destination, ItemStack moved,
	                                           int slot, Direction direction, CallbackInfoReturnable<ItemStack> result) {
		if (source instanceof HopperBlockEntity hopper && hopper.getLevel() instanceof ServerLevel level
				&& result.getReturnValue().isEmpty()) {
			PyroProgress.containerRoute(level, destination.getItem(slot));
		}
	}

	@Inject(method = "setItem(ILnet/minecraft/world/item/ItemStack;)V", at = @At("RETURN"))
	private void yearEcho$trackSlotChange(int slot, ItemStack stack, CallbackInfo callback) {
		HopperBlockEntity hopper = (HopperBlockEntity) (Object) this;
		if (hopper.getLevel() instanceof ServerLevel level && level.getServer().isSameThread()) {
			FirecrackerScheduler.containerChanged(level, hopper.getBlockPos(), hopper);
		}
	}
}
