package top.ctnstudio.yearecho.util.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import top.ctnstudio.yearecho.util.collision.OrientedBox;

import java.util.List;

public final class TntBasinContact {
	private static final double EPSILON = 1.0E-7;

	public static boolean entersTop(AABB tnt, Vec3 start, Vec3 end) {
		BlockHitResult hit = AABB.clip(List.of(tnt), start, end, BlockPos.ZERO);
		return hit != null && hit.getDirection() == Direction.UP;
	}

	public static boolean overlapsTopFootprint(OrientedBox basin, AABB tnt) {
		Vec3 x = basin.axisX();
		Vec3 z = basin.axisZ();
		if (Math.abs(x.x * z.z - x.z * z.x) <= EPSILON) {
			return false;
		}
		Vec3 offset = BasinHeadLandingUtil.bottomCenter(basin).subtract(tnt.getCenter());
		return overlapsOnAxis(basin, tnt, offset, 1.0, 0.0)
				&& overlapsOnAxis(basin, tnt, offset, 0.0, 1.0)
				&& overlapsOnAxis(basin, tnt, offset, -x.z, x.x)
				&& overlapsOnAxis(basin, tnt, offset, -z.z, z.x);
	}

	private static boolean overlapsOnAxis(OrientedBox basin, AABB tnt, Vec3 offset, double x, double z) {
		double basinRadius = basin.halfExtents().x * Math.abs(basin.axisX().x * x + basin.axisX().z * z)
				+ basin.halfExtents().z * Math.abs(basin.axisZ().x * x + basin.axisZ().z * z);
		double tntRadius = (tnt.getXsize() * Math.abs(x) + tnt.getZsize() * Math.abs(z)) * 0.5;
		return basinRadius + tntRadius - Math.abs(offset.x * x + offset.z * z) > EPSILON;
	}
}
