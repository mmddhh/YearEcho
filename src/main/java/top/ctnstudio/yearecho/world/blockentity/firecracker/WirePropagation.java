package top.ctnstudio.yearecho.world.blockentity.firecracker;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RedstoneSide;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.world.block.firecracker.FuseWireBlock;
import java.util.UUID;

class WirePropagation {
	static void spread(FuseWireBlockEntity wire, Level world, Direction dir, @Nullable UUID owner) {
		BlockPos sidePos = wire.getBlockPos().relative(dir);
		Direction entry = dir.getOpposite();
		boolean canClimb = wire.sideFor(dir) == RedstoneSide.UP && FuseWireBlock.isOpenToWire(world, wire.getBlockPos().above());
		if (propagateTo(wire, owner, world, sidePos, entry)) {
			return;
		}

		if (canClimb) {
			propagateTo(wire, owner, world, sidePos.above(), entry);
		}
		if (FuseWireBlock.isOpenToWire(world, sidePos)) {
			propagateTo(wire, owner, world, sidePos.below(), entry);
		}
	}

	private static boolean propagateTo(FuseWireBlockEntity wire, @Nullable UUID owner, Level world, BlockPos nextPos, Direction entryFrom) {
		if (!(world instanceof ServerLevel server)) {
			return wire.igniteClientNeighborWire(world, nextPos, entryFrom);
		}

		wire.activateTargetBlock(server, nextPos);
		if (!server.hasChunkAt(nextPos)) {
			return false;
		}

		BlockState nextState = server.getBlockState(nextPos);
		if (nextState.getBlock() instanceof FuseWireBlock) {
			return FuseWireBlock.ignite(server, nextPos, entryFrom, owner);
		}

		return false;
	}
}
