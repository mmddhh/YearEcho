package top.ctnstudio.yearecho.common.gameplay.granular;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * 预览、纸屑运动和服务端物料交互共用的清扫范围。
 */
public final class SweepArea {
	public static final double MAX_HEIGHT = .56;
	public final Vec3 center;
	public final Vec3 forward;
	public final double radius;
	public final boolean gather;
	private final Level level;

	public SweepArea(Player player, Vec3 center, double radius) {
		this(player.level(), center, radius, player.getYRot(), player.isShiftKeyDown());
	}

	public SweepArea(Level level, Vec3 center, double radius, float yaw, boolean gather) {
		this.level = level;
		this.center = center;
		this.forward = Vec3.directionFromRotation(0, yaw);
		this.radius = Math.clamp(radius, .5, 3);
		this.gather = gather;
	}

	public double strength(Vec3 point) {
		Vec3 delta = point.subtract(center);
		double distance = delta.horizontalDistance();
		if (Math.abs(delta.y) > MAX_HEIGHT || distance > radius) {
			return 0;
		}
		double height = Math.max(center.y, point.y) + .08;
		Vec3 from = new Vec3(center.x, height, center.z);
		Vec3 to = new Vec3(point.x, height, point.z);
		if (level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
				CollisionContext.empty())).getType() != HitResult.Type.MISS) {
			return 0;
		}
		return 1.0 - .8 * distance / radius;
	}

	public Vec3 direction(Vec3 point) {
		return gather ? center.subtract(point).multiply(1, 0, 1).normalize() : forward;
	}
}
