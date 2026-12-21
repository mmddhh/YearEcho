package top.ctnstudio.yearecho.server.firecracker;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import top.ctnstudio.yearecho.common.entity.firework.FireworkCarrierEntity;
import top.ctnstudio.yearecho.common.gameplay.festival.FestivalProgress;

/**
 * 实际绽放时重新核对点火时记录的条件，延迟连发也遵循这一规则。
 */
final class LaunchSite {
	private final Vec3 origin;
	private final boolean open;
	private final boolean clear;
	private final boolean quiet;
	private final double surface;
	boolean safe;

	LaunchSite(CompoundTag tag) {
		origin = new Vec3(tag.getDouble("X"), tag.getDouble("Y"), tag.getDouble("Z"));
		surface = tag.getDouble("Surface");
		open = tag.getBoolean("Open");
		clear = tag.getBoolean("Clear");
		quiet = tag.getBoolean("Quiet");
		safe = tag.getBoolean("Safe");
	}

	LaunchSite(ServerLevel level, Vec3 origin) {
		this(level, origin, Double.NaN);
	}

	private LaunchSite(ServerLevel level, Vec3 origin, double surface) {
		this.origin = origin;
		this.surface = surface;
		BlockPos pos = BlockPos.containing(origin);
		open = outdoors(level, pos);
		clear = open && clearOfFuel(level, pos);
		quiet = open && quietTime(level, origin);
	}

	LaunchSite(ServerLevel level, FireworkCarrierEntity tube, ServerPlayer owner) {
		this(level, tube.position(), tube.isWaterproof() ? waterSurface(level, tube.getBoundingBox()) : Double.NaN);
		safe = open && owner != null && owner.level() == level && owner.distanceToSqr(origin) < 64
				&& (tube.onGround() || !level.noCollision(tube, tube.getBoundingBox().move(0, -0.1, 0)));
	}

	private static boolean outdoors(ServerLevel level, BlockPos pos) {
		return level.dimensionType().hasSkyLight() && level.canSeeSky(pos)
				&& level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) <= pos.getY();
	}

	private static boolean clearOfFuel(ServerLevel level, BlockPos center) {
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-5, -5, -5), center.offset(5, 5, 5))) {
			if (pos.distSqr(center) > 25) {
				continue;
			}
			if (!level.hasChunkAt(pos)) {
				return false;
			}
			var state = level.getBlockState(pos);
			if (state.isAir()) {
				continue;
			}
			for (Direction face : Direction.values()) {
				if (state.isFlammable(level, pos, face)) {
					return false;
				}
			}
		}
		return true;
	}

	private static boolean quietTime(ServerLevel level, Vec3 pos) {
		long time = Math.floorMod(level.getDayTime(), 24000L);
		return ((time >= 12000 && time < 14000) || (time >= 17000 && time < 19000)) && noSleepers(level, pos);
	}

	private static boolean noSleepers(ServerLevel level, Vec3 pos) {
		return level.getEntitiesOfClass(Villager.class, new AABB(pos, pos).inflate(8),
				villager -> villager.isSleeping() && villager.distanceToSqr(pos) <= 64).isEmpty();
	}

	private static double waterSurface(ServerLevel level, AABB bounds) {
		BlockPos min = BlockPos.containing(bounds.minX + 0.001, bounds.minY + 0.001, bounds.minZ + 0.001);
		BlockPos max = BlockPos.containing(bounds.maxX - 0.001, bounds.maxY - 0.001, bounds.maxZ - 0.001);
		for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
			var fluid = level.getFluidState(pos);
			if (!fluid.is(FluidTags.WATER) || pos.getY() + fluid.getHeight(level, pos) < Math.min(bounds.maxY, pos.getY() + 1)) {
				return Double.NaN;
			}
		}
		BlockPos top = BlockPos.containing(bounds.getCenter().x, bounds.maxY - 0.001, bounds.getCenter().z);
		while (level.getFluidState(top.above()).is(FluidTags.WATER)) {
			top = top.above();
		}
		return top.getY() + level.getFluidState(top).getHeight(level, top);
	}

	CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		tag.putDouble("X", origin.x);
		tag.putDouble("Y", origin.y);
		tag.putDouble("Z", origin.z);
		tag.putDouble("Surface", surface);
		tag.putBoolean("Open", open);
		tag.putBoolean("Clear", clear);
		tag.putBoolean("Quiet", quiet);
		tag.putBoolean("Safe", safe);
		return tag;
	}

	void bloom(ServerLevel level, ServerPlayer owner, Entity rocket, boolean finished) {
		if (rocket.getY() > surface && !level.getFluidState(rocket.blockPosition()).is(FluidTags.WATER)) {
			FestivalProgress.trigger(owner, "waxed_underwater_firework");
		}
		BlockPos pos = BlockPos.containing(origin);
		if (!open || !level.hasChunkAt(pos) || !outdoors(level, pos)) {
			safe = false;
			return;
		}
		if (clear && clearOfFuel(level, pos)) {
			FestivalProgress.trigger(owner, "open_air_safe_launch");
		}
		if (quiet && quietTime(level, origin) && noSleepers(level, rocket.position())) {
			FestivalProgress.trigger(owner, "civilized_firework_time");
		}
		safe &= owner.level() == level && owner.isAlive() && !owner.isSpectator() && owner.distanceToSqr(origin) >= 64;
		if (finished && safe) {
			FestivalProgress.trigger(owner, "safe_viewing_distance");
		}
	}
}
