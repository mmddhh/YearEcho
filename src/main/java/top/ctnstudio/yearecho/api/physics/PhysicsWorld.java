package top.ctnstudio.yearecho.api.physics;

import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public class PhysicsWorld {
	public static List<Entity> entities(Level level, @Nullable Entity except, AABB area, Predicate<Entity> filter) {
		return level.getEntities(except, area, filter);
	}

	public static Iterable<VoxelShape> blocks(Level level, @Nullable Entity entity, AABB area) {
		return level.getBlockCollisions(entity, area);
	}

	public static @Nullable Entity find(ServerLevel level, UUID id) {
		return level.getEntity(id);
	}

	public static int tick(ServerLevel level) {
		return level.getServer().getTickCount();
	}

	public static int tick(ServerPlayer player) {
		return tick(player.serverLevel());
	}

	public static boolean loaded(Level level, BlockPos pos) {
		return level.hasChunkAt(pos);
	}

	public static boolean loaded(Level level, int x, int z, int endX, int endZ) {
		return level.hasChunksAt(x, z, endX, endZ);
	}

	public static Direction nearest(Vec3 normal) {
		return Direction.getNearest(normal.x, normal.y, normal.z);
	}

	public static Vec3 center(Explosion explosion) {
		return explosion.center();
	}

	public static float radius(Explosion explosion) {
		return explosion.radius();
	}

	public static @Nullable Entity direct(Explosion explosion) {
		return explosion.getDirectSourceEntity();
	}

	public static @Nullable Entity indirect(Explosion explosion) {
		return explosion.getIndirectSourceEntity();
	}

	public static boolean noBlockCollision(Level level, Entity mover, AABB box) {
		return level.noBlockCollision(mover, box);
	}

	public static long chunkKey(Entity anchor) {
		return anchor.chunkPosition().toLong();
	}

	public static boolean entitiesLoaded(ServerLevel level, long chunk) {
		return level.areEntitiesLoaded(chunk);
	}
}
