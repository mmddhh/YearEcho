package top.ctnstudio.yearecho.util.collision;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import top.ctnstudio.yearecho.common.collision.OrientedBox;

/**
 * 两个凸盒部件在世界空间的接触区域。法线指向第一个盒子。
 */
public class ContactManifold {
	private static final double EPSILON = 1.0E-6;

	public static List<Vec3> points(OrientedBox first, OrientedBox second, Vec3 normal) {
		int a = alignedAxis(first, normal);
		int b = alignedAxis(second, normal);
		double alignmentA = Math.abs(axis(first, a).dot(normal));
		double alignmentB = Math.abs(axis(second, b).dot(normal));
		if (Math.max(alignmentA, alignmentB) < 1.0 - EPSILON) {
			return List.of(edgeContact(first, second, normal));
		}
		if (alignmentA >= alignmentB) {
			return clipFace(first, a, second, b, normal.scale(-1));
		}
		return clipFace(second, b, first, a, normal);
	}

	private static List<Vec3> clipFace(OrientedBox reference, int face, OrientedBox incident, int incoming, Vec3 outward) {
		Vec3 center = faceCenter(incident, incoming, outward.scale(-1));
		Vec3 u = extent(incident, (incoming + 1) % 3);
		Vec3 v = extent(incident, (incoming + 2) % 3);
		List<Vec3> polygon = List.of(center.add(u).add(v), center.subtract(u).add(v),
				center.subtract(u).subtract(v), center.add(u).subtract(v));
		for (int i = 0; i < 3; i++) {
			if (i == face) {
				continue;
			}
			Vec3 side = axis(reference, i);
			double half = half(reference, i);
			polygon = clip(polygon, reference.center(), side, half);
			polygon = clip(polygon, reference.center(), side.scale(-1), half);
		}
		Vec3 plane = faceCenter(reference, face, outward);
		List<Vec3> points = new ArrayList<>(polygon.size());
		for (Vec3 vertex : polygon) {
			double depth = plane.subtract(vertex).dot(outward);
			// 解算迭代中倾角发生微小变化时，保留已有的支撑多边形。
			if (depth >= -0.002) {
				points.add(vertex.add(outward.scale(depth * 0.5)));
			}
		}
		if (points.isEmpty()) {
			return List.of(incident.sharedContactPoint(reference, outward));
		}
		return points;
	}

	private static List<Vec3> clip(List<Vec3> polygon, Vec3 origin, Vec3 axis, double distance) {
		if (polygon.isEmpty()) {
			return polygon;
		}
		List<Vec3> result = new ArrayList<>(polygon.size() + 1);
		Vec3 previous = polygon.get(polygon.size() - 1);
		double from = previous.subtract(origin).dot(axis) - distance;
		for (Vec3 point : polygon) {
			double to = point.subtract(origin).dot(axis) - distance;
			if ((from < 0 && to > 0) || (from > 0 && to < 0)) {
				result.add(previous.lerp(point, from / (from - to)));
			}
			if (to <= 0) {
				result.add(point);
			}
			previous = point;
			from = to;
		}
		return result;
	}

	private static Vec3 edgeContact(OrientedBox first, OrientedBox second, Vec3 normal) {
		int a = edgeAxis(first, normal);
		int b = edgeAxis(second, normal);
		Vec3 p = edgeCenter(first, a, normal.scale(-1));
		Vec3 q = edgeCenter(second, b, normal);
		Vec3 u = axis(first, a);
		Vec3 v = axis(second, b);
		Vec3 delta = q.subtract(p);
		double dot = u.dot(v);
		double denominator = 1.0 - dot * dot;
		double alongU = denominator < EPSILON ? 0 : (delta.dot(u) - dot * delta.dot(v)) / denominator;
		alongU = clamp(alongU, half(first, a));
		double alongV = clamp(dot * alongU - delta.dot(v), half(second, b));
		alongU = clamp(delta.dot(u) + dot * alongV, half(first, a));
		return p.add(u.scale(alongU)).lerp(q.add(v.scale(alongV)), 0.5);
	}

	private static double clamp(double value, double half) {
		return Math.max(-half, Math.min(half, value));
	}

	private static Vec3 edgeCenter(OrientedBox box, int edge, Vec3 normal) {
		Vec3 center = box.center();
		for (int i = 0; i < 3; i++) {
			if (i != edge) {
				center = center.add(axis(box, i).scale(Math.copySign(half(box, i), axis(box, i).dot(normal))));
			}
		}
		return center;
	}

	private static int edgeAxis(OrientedBox box, Vec3 normal) {
		int edge = 0;
		for (int i = 1; i < 3; i++) {
			if (Math.abs(axis(box, i).dot(normal)) < Math.abs(axis(box, edge).dot(normal))) {
				edge = i;
			}
		}
		return edge;
	}

	private static int alignedAxis(OrientedBox box, Vec3 normal) {
		int face = 0;
		for (int i = 1; i < 3; i++) {
			if (Math.abs(axis(box, i).dot(normal)) > Math.abs(axis(box, face).dot(normal))) {
				face = i;
			}
		}
		return face;
	}

	private static Vec3 faceCenter(OrientedBox box, int face, Vec3 normal) {
		Vec3 axis = axis(box, face);
		return box.center().add(axis.scale(Math.copySign(half(box, face), axis.dot(normal))));
	}

	private static Vec3 extent(OrientedBox box, int index) {
		return axis(box, index).scale(half(box, index));
	}

	private static Vec3 axis(OrientedBox box, int index) {
		return index == 0 ? box.axisX() : index == 1 ? box.axisY() : box.axisZ();
	}

	private static double half(OrientedBox box, int index) {
		Vec3 half = box.halfExtents();
		return index == 0 ? half.x : index == 1 ? half.y : half.z;
	}
}
