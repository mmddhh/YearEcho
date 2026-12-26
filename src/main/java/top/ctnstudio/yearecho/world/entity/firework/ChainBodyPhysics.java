package top.ctnstudio.yearecho.world.entity.firework;

import net.minecraft.core.Direction.Axis;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.Random;

import static top.ctnstudio.yearecho.world.entity.firework.FirecrackerChainEntity.SECTIONS;

public class ChainBodyPhysics {
	public static final double LINK_LENGTH = 1.0 / SECTIONS;
	public static final double NODE_RADIUS = 0.08;
	private final Vec3[] nodes = new Vec3[SECTIONS + 1];
	private final Vec3[] previous = new Vec3[SECTIONS + 1];
	private final boolean[] contact = new boolean[SECTIONS + 1];

	final Quaternionf orientation = new Quaternionf();

	public ChainBodyPhysics(Vec3 anchor, Vec3 down) {
		reset(anchor, down);
	}

	void reset(Vec3 anchor, Vec3 down) {
		for (int i = 0; i <= SECTIONS; i++) {
			nodes[i] = previous[i] = anchor.add(down.scale(i * LINK_LENGTH));
			contact[i] = false;
		}
	}

	public Vec3 node(int index, float partialTick) {
		return previous[index].lerp(nodes[index], partialTick);
	}

	public AABB bounds(Vec3 anchor) {
		AABB bounds = new AABB(anchor, anchor);
		if (nodes[0].distanceToSqr(anchor) > 4) {
			return bounds.inflate(SECTIONS * LINK_LENGTH + NODE_RADIUS);
		}
		for (Vec3 node : nodes) {
			bounds = bounds.minmax(new AABB(node, node));
		}
		return bounds.inflate(NODE_RADIUS);
	}

	public void brush(AABB body, Vec3 motion) {
		Vec3 push = motion.multiply(0.35, 0, 0.35);
		if (push.lengthSqr() > 0.01) {
			push = push.normalize().scale(0.1);
		}
		for (int i = 1; i <= SECTIONS; i++) {
			if (body.distanceToSqr(nodes[i]) < NODE_RADIUS * NODE_RADIUS) {
				previous[i] = previous[i].subtract(push);
			}
		}
	}

	public void recoil(int section, long seed) {
		// 两端按同一响序生成侧向冲量，不消耗世界随机数。
		var random = new Random(seed);
		double angle = random.nextDouble() * (2 * Math.PI);
		Vec3 impulse = new Vec3(Math.cos(angle) * 0.12, 0.045, Math.sin(angle) * 0.12);
		int end = section + 1;
		previous[end] = previous[end].subtract(impulse);
		if (end > 1) {
			previous[end - 1] = previous[end - 1].subtract(impulse.scale(0.45));
		}
	}

	public void advance(Vec3 anchor, Vec3 down, boolean pinned, List<AABB> blocks) {
		if (nodes[0].distanceToSqr(anchor) > 4) {
			reset(anchor, down);
		}
		integrateNodes();
		nodes[0] = pinned ? anchor : nodes[0].lerp(anchor, 0.32);
		int passes = 8;
		for (int pass = 0; pass < passes; pass++) {
			solveLinks(down, pinned, blocks, pass == passes - 1);
		}
	}

	private void solveLinks(Vec3 down, boolean pinned, List<AABB> blocks, boolean last) {
		if (!pinned) {
			collide(0, blocks, false);
		}
		for (int i = 1; i <= SECTIONS; i++) {
			Vec3 start = nodes[i - 1];
			Vec3 direction = linkDirection(i, down);
			Vec3 target = start.add(direction.scale(LINK_LENGTH));
			if (!last && (i > 1 || !pinned)) {
				Vec3 correction = target.subtract(nodes[i]).scale(0.5);
				nodes[i - 1] = start.subtract(correction);
				nodes[i] = nodes[i].add(correction);
			} else {
				nodes[i] = target;
			}
			collide(i, blocks, last);
		}
	}

	private Vec3 linkDirection(int i, Vec3 down) {
		Vec3 start = nodes[i - 1];
		Vec3 direction = nodes[i].subtract(start).normalize();
		if (direction.lengthSqr() == 0) {
			direction = down;
		}
		if (i > 1) {
			Vec3 axis = start.subtract(nodes[i - 2]).normalize();
			double bend = direction.dot(axis);
			if (bend < 0) {
				Vec3 side = direction.subtract(axis.scale(bend)).normalize();
				direction = side.lengthSqr() == 0 ? axis : side;
			}
		}
		return direction;
	}

	private void integrateNodes() {
		for (int i = 0; i <= SECTIONS; i++) {
			Vec3 point = nodes[i];
			Vec3 velocity = point.subtract(previous[i]).scale(contact[i] ? 0.62 : 0.96).add(0, -0.035, 0);
			previous[i] = point;
			contact[i] = false;
			// 单步不跨过薄碰撞面两侧的节点半径。
			if (velocity.lengthSqr() > 4 * NODE_RADIUS * NODE_RADIUS) {
				velocity = velocity.normalize().scale(2 * NODE_RADIUS);
			}
			nodes[i] = point.add(velocity);
		}
	}

	private void collide(int index, List<AABB> blocks, boolean fixedLength) {
		Axis lastFace = null;
		for (AABB box : blocks) {
			Vec3 p = nodes[index];
			if (!inside(p, box)) {
				continue;
			}
			// 方块形状已扩张节点半径，优先从进入的面推出，避免薄墙吸到另一侧。
			Vec3 from = fixedLength ? nodes[index - 1] : previous[index];
			double x = face(p.x, from.x, box.minX, box.maxX);
			double y = face(p.y, from.y, box.minY, box.maxY);
			double z = face(p.z, from.z, box.minZ, box.maxZ);
			double dx = fixedLength && Math.abs(x - from.x) > LINK_LENGTH ? Double.MAX_VALUE : Math.abs(x - p.x);
			double dy = fixedLength && Math.abs(y - from.y) > LINK_LENGTH ? Double.MAX_VALUE : Math.abs(y - p.y);
			double dz = fixedLength && Math.abs(z - from.z) > LINK_LENGTH ? Double.MAX_VALUE : Math.abs(z - p.z);
			Axis axis = dy <= dx && dy <= dz ? Axis.Y : dx <= dz ? Axis.X : Axis.Z;
			double plane = axis.choose(x, y, z);
			if (fixedLength) {
				lastFace = axis;
				nodes[index] = projectLink(from, p, axis, plane);
			} else {
				nodes[index] = p.with(axis, plane);
			}
			contact[index] = true;
		}
		if (lastFace != null && blocks.size() > 1) {
			resolveCorner(index, lastFace, blocks);
		}
	}

	// 在碰撞面与定长球的交圆上取与原方向最近的点。
	private static Vec3 projectLink(Vec3 from, Vec3 point, Axis axis, double plane) {
		double height = plane - from.get(axis);
		double radius = Math.sqrt(Math.max(0, LINK_LENGTH * LINK_LENGTH - height * height));
		Vec3 tangent = point.subtract(from).with(axis, 0).normalize();
		if (tangent.lengthSqr() == 0) {
			tangent = axis == Axis.X ? new Vec3(0, 0, 1) : new Vec3(1, 0, 0);
		}
		return from.add(tangent.scale(radius)).with(axis, plane);
	}

	// 最后一次定长投影可能重新进入已处理的墙面。沿两平面的交线求定长球交点。
	private void resolveCorner(int index, Axis face, List<AABB> blocks) {
		Vec3 p = nodes[index];
		Vec3 from = nodes[index - 1];
		for (AABB box : blocks) {
			if (!inside(p, box)) {
				continue;
			}

			Vec3 best = null;
			for (Axis axis : Axis.values()) {
				if (axis == face) {
					continue;
				}
				double plane = face(p.get(axis), from.get(axis), box.min(axis), box.max(axis));
				Vec3 hit = edgePoint(from, p, face, axis, plane, blocks);
				if (hit != null && (best == null || hit.distanceToSqr(p) < best.distanceToSqr(p))) {
					best = hit;
				}
			}
			if (best != null) {
				nodes[index] = best;
				return;
			}
		}
	}

	private static Vec3 edgePoint(Vec3 from, Vec3 p, Axis first, Axis second, double plane, List<AABB> blocks) {
		Axis free = first != Axis.X && second != Axis.X ? Axis.X
				: first != Axis.Y && second != Axis.Y ? Axis.Y : Axis.Z;
		Vec3 base = p.with(second, plane).with(free, from.get(free));
		double remaining = LINK_LENGTH * LINK_LENGTH - base.distanceToSqr(from);
		if (remaining < 0) {
			return null;
		}

		double offset = Math.copySign(Math.sqrt(remaining), p.get(free) - from.get(free));
		Vec3 near = base.with(free, from.get(free) + offset);
		Vec3 far = base.with(free, from.get(free) - offset);
		if (clear(near, blocks)) {
			return near;
		}
		return clear(far, blocks) ? far : null;
	}

	private static boolean clear(Vec3 point, List<AABB> blocks) {
		for (AABB obstacle : blocks) {
			if (inside(point, obstacle)) {
				return false;
			}
		}
		return true;
	}

	private static boolean inside(Vec3 point, AABB box) {
		return point.x > box.minX && point.x < box.maxX && point.y > box.minY && point.y < box.maxY
				&& point.z > box.minZ && point.z < box.maxZ;
	}

	private static double face(double pos, double from, double min, double max) {
		return from <= min || from < max && pos - min < max - pos ? min : max;
	}

	public Vec3 link(int section, float partialTick) {
		Vec3 delta = node(section + 1, partialTick).subtract(node(section, partialTick));
		return delta.lengthSqr() < 1E-12 ? nodes[section + 1].subtract(nodes[section]) : delta;
	}

	public Quaternionf rotation(Vec3 link) {
		// Keep the placement's twist around the cord while following the simulated bend.
		var down = orientation.transform(0, -1, 0, new Vector3f());
		return new Quaternionf().rotationTo(down, link.toVector3f()).mul(orientation);
	}

	public Vec3 locator(int section, Vec3 local, float partialTick) {
		Vec3 link = link(section, partialTick);
		var offset = local.add(0, section * LINK_LENGTH - 1, 0).toVector3f();
		offset.y *= (float) (link.length() / LINK_LENGTH);
		return node(section, partialTick).add(new Vec3(rotation(link).transform(offset)));
	}
}
