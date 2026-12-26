package top.ctnstudio.yearecho.mixin.container;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DecoratedPotBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.ctnstudio.yearecho.server.firecracker.FirecrackerScheduler;

@Mixin(BlockEntity.class)
public abstract class FirecrackerContainerMixin {
	@Inject(method = "setChanged(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V",
			at = @At("HEAD"))
	private static void yearEcho$trackContainer(
			Level level,
			BlockPos pos,
			BlockState blockState,
			CallbackInfo callback) {
		Block block = blockState.getBlock();
		if (!(block instanceof DecoratedPotBlock || block instanceof ChestBlock || block instanceof BarrelBlock || block instanceof HopperBlock)) {
			return;
		}
		if (!(level instanceof ServerLevel serverLevel) || !serverLevel.getServer().isSameThread()) {
			return;
		}
		LevelChunk chunk = serverLevel.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
		if (chunk != null) {
			BlockEntity blockEntity = chunk.getBlockEntities().get(pos);
			FirecrackerScheduler.containerChanged(serverLevel, pos, blockEntity);
		}
	}
}
