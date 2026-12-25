package top.ctnstudio.yearecho.world.entity.physics;

import top.ctnstudio.yearecho.api.physics.PhysicsWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;

@SuppressWarnings("deprecation")
class PropRestState {
	static final double TOLERANCE = 0.01;
	private static final int QUIET_TICKS = 20;
	private final Quaternionf orientation;
	private final long firstTick;
	private Vec3 position;
	private @Nullable Vec3 anchor;
	private @Nullable Vec3 support;
	private long lastTick;
	private BlockPos[] watchedPositions;
	private BlockState[] watchedStates;

	PropRestState(Vec3 position, Quaternionf orientation, @Nullable Vec3 anchor, @Nullable Vec3 support, long tick) {
		this.position = position;
		this.orientation = new Quaternionf(orientation);
		this.anchor = anchor;
		this.support = support;
		this.firstTick = tick;
		this.lastTick = tick;
	}

	private static boolean pointMoved(@Nullable Vec3 first, @Nullable Vec3 second) {
		return first == null || second == null ? first != second : !(first.distanceToSqr(second) <= TOLERANCE * TOLERANCE);
	}

	boolean hasDrifted(
			Vec3 current,
			Quaternionf rotation,
			double radius,
			@Nullable Vec3 anchorPoint,
			@Nullable Vec3 supportPoint) {
		double dot = net.minecraft.util.Mth.clamp(Math.abs(orientation.dot(rotation)), 0.0, 1.0);
		double rimTravel = 2.0 * radius * Math.sqrt(1.0 - dot * dot);
		return !(current.distanceTo(position) + rimTravel <= TOLERANCE)
				|| pointMoved(anchor, anchorPoint) || pointMoved(support, supportPoint);
	}

	boolean continuous(long tick) {
		return lastTick >= tick - 1;
	}

	void markSleeping(Vec3 current, Quaternionf rotation, @Nullable Vec3 anchorPoint, @Nullable Vec3 supportPoint) {
		position = current;
		orientation.set(rotation);
		anchor = anchorPoint;
		support = supportPoint;
	}

	boolean ready(long tick) {
		lastTick = tick;
		return tick - firstTick + 1 >= QUIET_TICKS;
	}

	boolean watchBlocks(Level level, AABB bounds) {
		if (watchedPositions != null) {
			return blocksUnchanged(level);
		}
		int minX = Mth.floor(bounds.minX - TOLERANCE);
		int minY = Mth.floor(bounds.minY - 1.0);
		int minZ = Mth.floor(bounds.minZ - TOLERANCE);
		int maxX = Mth.floor(bounds.maxX + TOLERANCE);
		int maxY = Mth.floor(bounds.maxY + TOLERANCE);
		int maxZ = Mth.floor(bounds.maxZ + TOLERANCE);
		if (!PhysicsWorld.loaded(level, minX, minZ, maxX, maxZ)) {
			return false;
		}

		int count = (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
		watchedPositions = new BlockPos[count];
		watchedStates = new BlockState[count];
		int index = 0;
		for (BlockPos cursor : BlockPos.betweenClosed(minX, minY, minZ, maxX, maxY, maxZ)) {
			BlockState state = level.getBlockState(cursor);
			if (state.getBlock().hasDynamicShape() || state.hasBlockEntity()) {
				return false;
			}
			watchedPositions[index] = cursor.immutable();
			watchedStates[index++] = state;
		}
		return true;
	}

	boolean blocksUnchanged(Level level) {
		BlockPos min = watchedPositions[0];
		BlockPos max = watchedPositions[watchedPositions.length - 1];
		if (!PhysicsWorld.loaded(level, min.getX(), min.getZ(), max.getX(), max.getZ())) {
			return false;
		}

		for (int i = 0; i < watchedPositions.length; i++) {
			if (level.getBlockState(watchedPositions[i]) != watchedStates[i]) {
				return false;
			}
		}
		return true;
	}
}
