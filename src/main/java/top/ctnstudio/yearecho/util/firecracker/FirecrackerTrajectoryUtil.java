package top.ctnstudio.yearecho.util.firecracker;

import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public class FirecrackerTrajectoryUtil {
	public static final double SURFACE_OFFSET = 0.0625;
	public static final double NORMAL_RESTITUTION = 0.15;
	private static final int FULL_CHARGE_TICKS = 20;
	private static final float MIN_THROW_SPEED = 0.4F;
	private static final float MAX_THROW_SPEED = 1.5F;
	private static final double TANGENT_DAMPING = 0.72;
	private static final double SETTLE_SPEED_SQR = 0.015;
	private static final int MAX_BOUNCES = 3;

	public static float throwSpeed(float chargeTicks) {
		int baseTick = Mth.floor(chargeTicks);
		float fraction = chargeTicks - baseTick;
		return Mth.lerp(fraction, speedAtTick(baseTick), speedAtTick(baseTick + 1));
	}

	private static float speedAtTick(int chargeTicks) {
		float charge = Mth.clamp(chargeTicks / (float) FULL_CHARGE_TICKS, 0.0F, 1.0F);
		return Mth.lerp(charge, MIN_THROW_SPEED, MAX_THROW_SPEED);
	}

	public static Vec3 bounceVelocity(Vec3 velocity, Direction face) {
		Vec3 normal = new Vec3(face.getStepX(), face.getStepY(), face.getStepZ());
		double normalSpeed = velocity.dot(normal);
		Vec3 normalComponent = normal.scale(normalSpeed);
		Vec3 tangentComponent = velocity.subtract(normalComponent);
		return tangentComponent.scale(TANGENT_DAMPING)
				.add(normal.scale(Math.abs(normalSpeed) * NORMAL_RESTITUTION));
	}

	public static boolean shouldSettle(Direction face, Vec3 bounced, int bounces) {
		return face == Direction.UP && (bounced.lengthSqr() < SETTLE_SPEED_SQR || bounces >= MAX_BOUNCES);
	}

	public static Vec3 offsetContact(Vec3 contact, Direction face) {
		return contact.add(face.getStepX() * SURFACE_OFFSET, face.getStepY() * SURFACE_OFFSET,
				face.getStepZ() * SURFACE_OFFSET);
	}

	public static Vec3 continuedVelocity(Direction face, Vec3 bounced, int bounces) {
		if (bounces >= MAX_BOUNCES && face != Direction.UP) {
			return new Vec3(0.0, Math.min(bounced.y, -SURFACE_OFFSET), 0.0);
		}
		return bounced;
	}
}
