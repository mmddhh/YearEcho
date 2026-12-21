package top.ctnstudio.yearecho.util.entity;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import top.ctnstudio.yearecho.util.collision.OrientedBox;

public final class BasinHeadLandingUtil {
	private static final double FACE_DEPTH = 0.04;
	private static final double CONTACT_EPSILON = 1.0E-6;
	private static final double HEAD_EDGE_MARGIN = 1.0E-4;

	public static boolean crossesHeadFromAbove(
			OrientedBox basinStart, OrientedBox basinEnd,
			OrientedBox playerStart, OrientedBox playerEnd) {
		double descent = basinStart.center().y - basinEnd.center().y;
		double targetDescent = playerStart.center().y - playerEnd.center().y;
		if (descent <= CONTACT_EPSILON || descent <= targetDescent + CONTACT_EPSILON) {
			return false;
		}
		OrientedBox bottomStart = faceLayer(basinStart, false);
		OrientedBox bottomEnd = faceLayer(basinEnd, false);
		double firstContact = bottomStart.sweep(bottomEnd, playerStart, playerEnd);
		if (!Double.isFinite(firstContact) || firstContact <= CONTACT_EPSILON) {
			return false;
		}
		OrientedBox headStart = faceLayer(playerStart, true, 0.0);
		OrientedBox headEnd = faceLayer(playerEnd, true, 0.0);
		if (bottomStart.sweep(bottomEnd, headStart, headEnd) > firstContact + CONTACT_EPSILON) {
			return false;
		}
		Vec3 belowTop = new Vec3(0.0, -HEAD_EDGE_MARGIN, 0.0);
		double belowContact = bottomStart.sweep(bottomEnd, shifted(playerStart, belowTop), shifted(playerEnd, belowTop));
		return belowContact > firstContact + CONTACT_EPSILON
				&& Double.isFinite(bottomStart.sweep(bottomEnd, faceLayer(playerStart, true, HEAD_EDGE_MARGIN),
				faceLayer(playerEnd, true, HEAD_EDGE_MARGIN)));
	}

	public static OrientedBox faceLayer(OrientedBox box, boolean top) {
		return faceLayer(box, top, CONTACT_EPSILON);
	}

	private static OrientedBox faceLayer(OrientedBox box, boolean top, double edgeMargin) {
		Vec3 half = box.halfExtents();
		double depth = Math.min(half.y, FACE_DEPTH);
		double direction = top == (box.axisY().y >= 0.0) ? 1.0 : -1.0;
		return new OrientedBox(box.center().add(box.axisY().scale(direction * (half.y - depth))),
				new Vec3(Math.max(CONTACT_EPSILON, half.x - edgeMargin), depth,
						Math.max(CONTACT_EPSILON, half.z - edgeMargin)), box.axisX(), box.axisY(), box.axisZ());
	}

	public static OrientedBox riderZone(OrientedBox basin, double widthMargin, double rise) {
		Vec3 up = upAxis(basin);
		Vec3 half = basin.halfExtents();
		return new OrientedBox(basin.center().add(up.scale(half.y + (rise - FACE_DEPTH) * 0.5)),
				new Vec3(half.x + widthMargin, (rise + FACE_DEPTH) * 0.5, half.z + widthMargin),
				basin.axisX(), basin.axisY(), basin.axisZ());
	}

	public static Vec3 topCenter(OrientedBox box) {
		return box.center().add(upAxis(box).scale(box.halfExtents().y));
	}

	public static Vec3 bottomCenter(OrientedBox box) {
		return box.center().subtract(upAxis(box).scale(box.halfExtents().y));
	}

	public static Vec3 upAxis(OrientedBox box) {
		return box.axisY().y >= 0.0 ? box.axisY() : box.axisY().scale(-1.0);
	}

	public static boolean standsAbove(OrientedBox zone, OrientedBox candidate) {
		return zone.intersects(faceLayer(candidate, false));
	}

	public static AABB sweptBounds(OrientedBox start, OrientedBox end) {
		return new AABB(start.center(), end.center()).inflate(Math.max(start.halfExtents().length(), end.halfExtents().length()));
	}

	public static OrientedBox shifted(OrientedBox box, Vec3 offset) {
		return new OrientedBox(box.center().add(offset), box.halfExtents(), box.axisX(), box.axisY(), box.axisZ());
	}
}
