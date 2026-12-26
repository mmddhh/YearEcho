package top.ctnstudio.yearecho.api.physics;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 在同一次爆炸的多个受力对象之间复用爆心与环境信息。 */
public class BlastField {
	private static final double CLOSE_RANGE = 2.5;
	private static final double NEAR_BONUS = 0.10;
	private static final double WALL_BONUS = 0.05;
	private static final double BELOW_BONUS = 0.20;
	private static final double LIVING_RESPONSE = 0.5;
	private final Level level;
	private final Vec3 origin;
	private final double scale;
	private final double range;
	private final double radialSpeed;
	private final double liftSpeed;
	private final double spin;
	private int walls = -1;

	/** 用世界坐标、爆炸强度和整体缩放系数构造爆炸场。 */
	public BlastField(Level level, Vec3 origin, float power, float scale) {
		this.level = level;
		this.origin = origin;
		this.scale = scale;
		range = Math.max(3.5, power * 1.4);
		if (power <= 1.2F) {
			radialSpeed = 0.06 * power;
			liftSpeed = power <= 0.6F ? 0.17 * (power / 0.6F) : Mth.lerp((power - 0.6) / 0.6, 0.17, 0.31);
		} else {
			if (power <= 3.0F) {
				double fraction = (power - 1.2) / 1.8;
				radialSpeed = Mth.lerp(fraction, 0.072, 0.23);
				liftSpeed = Mth.lerp(fraction, 0.31, 0.55);
			} else {
				radialSpeed = Math.min(0.56, 0.23 + (power - 3.0) * 0.24);
				liftSpeed = Math.min(1.20, 0.55 + (power - 3.0) * 0.57);
			}
		}
		spin = Math.min(2.2, power * 0.5) * scale;
	}

	/** 返回爆炸影响半径，单位为格。 */
	public double range() {
		return range;
	}

	/** 返回爆心的世界坐标。 */
	public Vec3 origin() {
		return origin;
	}

	/** 按目标包围盒及向上倍率计算速度增量。 */
	public Vec3 impulse(AABB target, float upwardScale) {
		Vec3 offset = target.getCenter().subtract(origin);
		double length = offset.horizontalDistance();
		double radial = radialSpeed / Math.max(0.25, length);
		Vec3 base = new Vec3(offset.x * radial, liftSpeed * upwardScale, offset.z * radial);
		return upwardScale > 0 ? focus(target, base, 1.0) : base.scale(scale);
	}

	/** 按目标周围的环境对生物的基础冲量进行修正。 */
	public Vec3 focus(AABB target, Vec3 base) {
		return focus(target, base, LIVING_RESPONSE);
	}

	private Vec3 focus(AABB target, Vec3 base, double response) {
		Vec3 offset = target.getCenter().subtract(origin);
		double proximity = Math.max(0.0, 1.0 - offset.length() / CLOSE_RANGE);
		if (proximity == 0.0) {
			return base.scale(scale);
		}
		double gapX = Math.max(0.0, Math.abs(offset.x) - target.getXsize() * 0.5);
		double gapZ = Math.max(0.0, Math.abs(offset.z) - target.getZsize() * 0.5);
		double height = Math.max(0.0, offset.y);
		double below = Math.min(1.0, height * 8.0) * height / (Math.max(0.125, height) + Math.hypot(gapX, gapZ));
		double bonus = NEAR_BONUS + WALL_BONUS * walls() + BELOW_BONUS * below;
		double gain = scale * (1.0 + proximity * response * bonus);
		double lateral = 1.0 - 0.85 * proximity * response * below;
		double lift = Math.sqrt(base.y * base.y + base.horizontalDistanceSqr() * (1.0 - lateral * lateral));
		return new Vec3(base.x * lateral, lift, base.z * lateral).scale(gain);
	}

	/** 从水平速度计算自旋，水平速度近零或禁用自旋时返回零向量。 */
	public Vec3 spin(Vec3 velocity, float spinScale) {
		double speed = velocity.horizontalDistance();
		if (speed < 1.0E-6 || spinScale == 0) {
			return Vec3.ZERO;
		}
		double rate = 18.0 * spin * spinScale / speed;
		return new Vec3(velocity.z * rate, 0.0, -velocity.x * rate);
	}

	private int walls() {
		if (walls >= 0) {
			return walls;
		}
		walls = 0;
		BlockPos center = BlockPos.containing(origin);
		for (Direction side : Direction.Plane.HORIZONTAL) {
			BlockPos neighbor = center.relative(side);
			if (PhysicsWorld.loaded(level, neighbor) && level.getBlockState(neighbor)
					.isFaceSturdy(level, neighbor, side.getOpposite())) {
				walls++;
			}
		}
		return walls;
	}
}
