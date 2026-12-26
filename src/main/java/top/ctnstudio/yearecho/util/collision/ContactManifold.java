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
	private static final double SUPPORT_TOLERANCE = 0.002;

	public static List<Vec3> points(OrientedBox first, OrientedBox second, Vec3 normal) {
		List<Vec3> result = new ArrayList<>();
		collect(first, second, normal, result, new ArrayList<>());
		return result;
	}

	/** 由求解批次持有两个独立的工作列表，每次覆盖上一次的接触点。 */
	public static void collect(OrientedBox first, OrientedBox second, Vec3 normal,
							   List<Vec3> vertices, List<Vec3> scratch) {
		vertices.clear();
		int a = alignedAxis(first, normal);
		int b = alignedAxis(second, normal);
		double alignmentA = Math.abs(axis(first, a).dot(normal));
		double alignmentB = Math.abs(axis(second, b).dot(normal));
		if (Math.max(alignmentA, alignmentB) < 1.0 - EPSILON) {
			vertices.add(edgeContact(first, second, normal));
			return;
		}
		if (alignmentA >= alignmentB) {
			clipFace(first, a, second, b, normal.scale(-1), vertices, scratch);
		} else {
			clipFace(second, b, first, a, normal, vertices, scratch);
		}
	}

	public static Vec3 centroid(List<Vec3> vertices) {
		if (vertices.size() == 1) {
			return vertices.get(0);
		}

		double x = 0, y = 0, z = 0;
		for (int i = 0; i < vertices.size(); i++) {
			Vec3 point = vertices.get(i);
			x += point.x;
			y += point.y;
			z += point.z;
		}
		double scale = 1.0 / vertices.size();
		return new Vec3(x * scale, y * scale, z * scale);
	}

	private static void clipFace(OrientedBox reference, int face, OrientedBox incident, int incoming, Vec3 outward,
								 List<Vec3> vertices, List<Vec3> scratch) {
		Vec3 center = faceCenter(incident, incoming, outward.scale(-1));
		Vec3 u = extent(incident, (incoming + 1) % 3);
		Vec3 v = extent(incident, (incoming + 2) % 3);
		Vec3 plus = center.add(u);
		Vec3 minus = center.subtract(u);
		vertices.add(plus.add(v));
		vertices.add(minus.add(v));
		vertices.add(minus.subtract(v));
		vertices.add(plus.subtract(v));

		for (int i = 0; i < 3; i++) {
			if (i == face) {
				continue;
			}

			Vec3 side = axis(reference, i);
			double half = half(reference, i);
			clip(vertices, scratch, reference.center(), side, half);
			clip(scratch, vertices, reference.center(), side.scale(-1), half);
			if (vertices.isEmpty()) {
				break;
			}
		}
		projectFace(vertices, faceCenter(reference, face, outward), outward);
		if (vertices.isEmpty()) {
			vertices.add(incident.sharedContactPoint(reference, outward));
		}
	}

	private static void clip(List<Vec3> polygon, List<Vec3> result, Vec3 origin, Vec3 axis, double distance) {
		result.clear();
		if (polygon.isEmpty()) {
			return;
		}

		Vec3 previous = polygon.get(polygon.size() - 1);
		double from = projection(previous, origin, axis) - distance;
		for (int i = 0; i < polygon.size(); i++) {
			Vec3 point = polygon.get(i);
			double to = projection(point, origin, axis) - distance;
			if ((from < 0 && to > 0) || (from > 0 && to < 0)) {
				result.add(previous.lerp(point, from / (from - to)));
			}
			if (to <= 0) {
				result.add(point);
			}
			previous = point;
			from = to;
		}
	}

	private static void projectFace(List<Vec3> vertices, Vec3 plane, Vec3 outward) {
		int kept = 0;
		for (int i = 0; i < vertices.size(); i++) {
			Vec3 vertex = vertices.get(i);
			double depth = projection(plane, vertex, outward);
			// 微小倾角变化时保留支撑多边形，维持原有顶点顺序。
			if (depth >= -SUPPORT_TOLERANCE) {
				vertices.set(kept++, vertex.add(outward.scale(depth * 0.5)));
			}
		}
		while (vertices.size() > kept) {
			vertices.remove(vertices.size() - 1);
		}
	}

	private static double projection(Vec3 point, Vec3 origin, Vec3 axis) {
		return (point.x - origin.x) * axis.x + (point.y - origin.y) * axis.y + (point.z - origin.z) * axis.z;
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
