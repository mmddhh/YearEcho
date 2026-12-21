package top.ctnstudio.yearecho.server.firecracker;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class FragileBlocks {
	private static boolean fragile(BlockState state) {
		return state.is(Blocks.DECORATED_POT) || state.is(Tags.Blocks.GLASS_BLOCKS) || state.is(Tags.Blocks.GLASS_PANES);
	}

	public static void collect(ServerLevel level, Vec3 center, double radius, @Nullable Entity owner, List<BlockPos> targets) {
		BlockPos origin = BlockPos.containing(center);
		for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(center.add(-radius, -radius, -radius)),
				BlockPos.containing(center.add(radius, radius, radius)))) {
			if (!level.hasChunkAt(pos) || !fragile(level.getBlockState(pos)) || new AABB(pos).distanceToSqr(center) > radius * radius) {
				continue;
			}
			if (owner instanceof Player player && (!player.mayBuild() || !level.mayInteract(player, pos))) {
				continue;
			}
			Vec3 end = pos.getCenter();
			boolean blocked = BlockGetter.traverseBlocks(center, end, level, (world, cursor) -> {
				if (cursor.equals(pos) || cursor.equals(origin)) {
					return null;
				}
				if (!world.hasChunkAt(cursor)) {
					return true;
				}
				var obstacle = world.getBlockState(cursor).getCollisionShape(world, cursor);
				return obstacle.clip(center, end, cursor) == null ? null : Boolean.TRUE;
			}, world -> false);
			if (!blocked) {
				targets.add(pos.immutable());
			}
		}
	}

	public static boolean shatter(ServerLevel level, List<BlockPos> targets, @Nullable Entity source) {
		boolean shattered = false;
		for (BlockPos pos : targets) {
			if (!level.hasChunkAt(pos)) {
				continue;
			}
			BlockState state = level.getBlockState(pos);
			if (!fragile(state)) {
				continue;
			}
			if (state.is(Blocks.DECORATED_POT)) {
				level.setBlock(pos, state.setValue(BlockStateProperties.CRACKED, true), 4);
			}
			shattered |= level.destroyBlock(pos, true, source);
		}
		return shattered;
	}
}
