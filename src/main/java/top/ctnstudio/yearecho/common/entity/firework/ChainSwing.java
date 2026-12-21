package top.ctnstudio.yearecho.common.entity.firework;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * 以移动的握持点为原点，沿世界坐标轴进行无碰撞的 Verlet 链模拟。
 */
public final class ChainSwing {
	private static final float STEP = 0.125F;
	private static final float GRAVITY = 0.05F;
	private static final int CONSTRAINT_PASSES = 6;
	private final float length;
	private final Vector3f[] joints;
	private final Vector3f[] previous;
	private final Vector3f delta = new Vector3f();
	private final Vector3f down = new Vector3f(0, -1, 0);
	private Vec3 grip;
	private double time;

	public ChainSwing(int links) {
		length = 1.0F / links;
		joints = new Vector3f[links + 1];
		previous = new Vector3f[links + 1];
		for (int i = 0; i <= links; i++) {
			joints[i] = new Vector3f();
			previous[i] = new Vector3f();
		}
	}

	public void follow(Vec3 position, double now) {
		double elapsed = now - time;
		if (grip == null || elapsed < 0 || elapsed > 3 || grip.distanceToSqr(position) > 4) {
			grip = position;
			time = now;
			for (int i = 1; i < joints.length; i++) {
				joints[i].set(down).mul(i * length);
				previous[i].set(joints[i]);
			}
			return;
		}
		int steps = (int) (elapsed / STEP);
		if (steps == 0) {
			return;
		}
		Vec3 travel = position.subtract(grip).scale(STEP / elapsed);
		Vector3f motion = travel.toVector3f();
		for (int i = 0; i < steps; i++) {
			advance(motion);
		}
		grip = grip.add(travel.scale(steps));
		time += steps * STEP;
	}

	private void advance(Vector3f motion) {
		for (int i = 1; i < joints.length; i++) {
			delta.set(joints[i]).sub(previous[i]).mul(0.975F);
			previous[i].set(joints[i]).sub(motion);
			joints[i].set(previous[i]).add(delta).fma(GRAVITY * STEP * STEP, down);
		}
		// 先在相邻节段之间分配张力，再从固定端开始逐段校正长度。
		for (int pass = 0; pass < CONSTRAINT_PASSES; pass++) {
			for (int i = 1; i < joints.length; i++) {
				delta.set(joints[i]).sub(joints[i - 1]);
				float distance = delta.length();
				if (distance < 1.0E-6F) {
					delta.set(down).mul(length);
				} else {
					delta.mul(length / distance - 1);
				}
				if (i > 1 && pass < CONSTRAINT_PASSES - 1) {
					delta.mul(0.5F);
					joints[i - 1].sub(delta);
				}
				joints[i].add(delta);
			}
		}
	}

	public Vector3f link(int index, Vector3f target) {
		return target.set(joints[index + 1]).sub(joints[index]);
	}
}
