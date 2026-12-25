package top.ctnstudio.yearecho.client.render.granular;

import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import top.ctnstudio.yearecho.client.render.granular.GrainEnvironment.Box;
import top.ctnstudio.yearecho.common.gameplay.granular.SweepPath;

import java.util.ArrayList;
import java.util.List;

class DustpanContacts {
	private final List<Box> pans = new ArrayList<>();

	void clear() {
		pans.clear();
	}

	boolean isEmpty() {
		return pans.isEmpty();
	}

	boolean contains(Vec3 point) {
		for (var pan : pans) {
			if (point.distanceToSqr(pan.center()) > 1) {
				continue;
			}
			var local = pan.rotation().transformInverse(point.subtract(pan.center()).toVector3f());
			var h = pan.half();
			if (Math.abs(local.x) <= h.x && Math.abs(local.y) <= h.y && Math.abs(local.z) <= h.z) {
				return true;
			}
		}
		return false;
	}

	void add(List<Box> boxes, Vec3 center, Quaternionf rotation) {
		var pan = new Box(center, new Vec3(.39, .135, .33), rotation, Vec3.ZERO, GrainEnvironment.DUSTPAN);
		pans.add(pan);
		boxes.add(pan);
		for (var part : SweepPath.PAN_WALLS) {
			Vec3 local = new Vec3(part.x(), part.y(), part.z()).scale(1. / 16);
			Vec3 at = center.add(new Vec3(rotation.transform(local.toVector3f())));
			boxes.add(new Box(at, new Vec3(part.width(), part.height(), part.depth()).scale(1. / 16), rotation, Vec3.ZERO, GrainEnvironment.VESSEL));
		}
	}
}
