package top.ctnstudio.yearecho.client.render.granular;

import net.minecraft.world.phys.Vec3;

import static top.ctnstudio.yearecho.client.render.granular.GrainEnvironment.BLAST;
import static top.ctnstudio.yearecho.client.render.granular.GrainEnvironment.BODY;
import static top.ctnstudio.yearecho.client.render.granular.GrainEnvironment.BRUSH;
import static top.ctnstudio.yearecho.client.render.granular.GrainEnvironment.FOOT;
import static top.ctnstudio.yearecho.client.render.granular.GrainEnvironment.VESSEL;

/**
 * 纸屑和不支持计算着色器的客户端共用这套接触计算。速度单位为格每刻。
 */
public class ToolParticle {
	public Vec3 previous, position, velocity = Vec3.ZERO;
	public boolean resting;
	int stored;
	private int shrinking = -1;

	public boolean hidden() {
		return stored != 0;
	}

	public boolean retiring() {
		return shrinking >= 0;
	}

	public void retire() {
		if (shrinking < 0) {
			shrinking = 10;
		}
	}

	public boolean expired() {
		return shrinking == 0 || shrinking > 0 && --shrinking == 0;
	}

	public float scale(float partial) {
		float t = shrinking < 0 ? 1 : Math.max(0, (shrinking - partial) / 10f);
		return t * t * (3 - 2 * t);
	}

	public void transfer() {
		ToolScene scene = GranularPass.tools();
		if (scene == null) {
			return;
		}
		for (var change : scene.changes) {
			var v = change.vessel();
			if (change.kind() == ToolScene.PROTECT) {
				continue;
			}
			if (change.kind() == ToolScene.RESTORE) {
				if (stored != v.id()) {
					continue;
				}
				position = v.world(position);
				stored = 0;
			} else {
				if (stored != 0 || !v.contains(position)) {
					continue;
				}
				if (change.kind() == ToolScene.EMPTY) {
					retire();
					continue;
				}
				position = v.local(position);
				stored = v.id();
			}
			previous = position;
			velocity = Vec3.ZERO;
			resting = false;
		}
	}

	protected boolean contacts(double radius) {
		return contacts(radius, false);
	}

	protected boolean contacts(double radius, boolean vesselsOnly) {
		var scene = GranularPass.tools();
		if (scene == null || hidden()) {
			return false;
		}
		boolean supported = false;
		for (var box : scene.boxes) {
			if (box.kind() == BLAST || vesselsOnly && box.kind() != VESSEL) {
				continue;
			}
			Vec3 delta = position.subtract(box.center());
			if (delta.lengthSqr() > box.half().lengthSqr() + 1) {
				continue;
			}
			Vec3 p = new Vec3(box.rotation().transformInverse(delta.toVector3f()));
			Vec3 depth = box.half().add(radius, radius, radius).subtract(Math.abs(p.x), Math.abs(p.y), Math.abs(p.z));
			if (depth.x <= 0 || depth.z <= 0) {
				continue;
			}
			boolean floor = box.kind() == VESSEL && box.half().y < box.half().x && box.half().y < box.half().z;
			// 一刻内可能越过薄地板的中面，应从进入时的一侧解算接触。
			if (floor && p.y < 0 && previous != null) {
				Vec3 prior = new Vec3(box.rotation().transformInverse(previous.subtract(box.center()).toVector3f()));
				if (prior.y >= box.half().y && Math.abs(prior.x) < box.half().x && Math.abs(prior.z) < box.half().z) {
					depth = new Vec3(depth.x, box.half().y + radius - p.y, depth.z);
					p = new Vec3(p.x, -p.y, p.z);
				}
			}
			if (depth.y <= (floor ? -1e-5 : 0)) {
				continue;
			}
			if (box.kind() == BODY || box.kind() == FOOT) {
				Vec3 away = delta.multiply(1, 0, 1).normalize();
				double impact = box.kind() == FOOT ? Math.clamp(-box.velocity().y, 0, .4) : 0;
				double carry = box.kind() == FOOT ? .85 : .5;
				velocity = away.scale(.065 + impact * .25).add(box.velocity().scale(carry)).add(0, impact * .31, 0);
				resting = false;
				continue;
			}
			if (box.kind() == BRUSH) {
				velocity = velocity.lerp(box.velocity(), .72);
				resting = false;
				continue;
			}
			Vec3 normal;
			if (depth.y <= Math.min(depth.x, depth.z)) {
				normal = new Vec3(0, Math.copySign(1, p.y), 0);
			} else if (depth.x < depth.z) {
				normal = new Vec3(Math.copySign(1, p.x), 0, 0);
			} else {
				normal = new Vec3(0, 0, Math.copySign(1, p.z));
			}
			normal = new Vec3(box.rotation().transform(normal.toVector3f()));
			position = position.add(normal.scale(Math.max(0, Math.min(depth.x, Math.min(depth.y, depth.z)))));
			Vec3 arm = position.subtract(box.center()).subtract(normal.scale(radius));
			Vec3 carrier = box.velocity().add(box.angular().cross(arm));
			Vec3 relative = velocity.subtract(carrier);
			double approach = relative.dot(normal);
			if (approach > 1e-5) {
				continue;
			}
			Vec3 tangent = relative.subtract(normal.scale(approach));
			double slip = .68;
			if (floor && normal.y > .5) {
				double traction = normal.y > .85 ? .045 : .006;
				slip = Math.max(0, 1 - traction / Math.max(.0001, tangent.length()));
				supported = true;
			}
			velocity = carrier.add(tangent.scale(slip));
			resting = false;
		}
		return supported;
	}
}
