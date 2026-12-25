package top.ctnstudio.yearecho.world.entity.physics;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import top.ctnstudio.yearecho.common.collision.OrientedBox;

class PropContacts {
	static final double BLOCK_MTV_SKIN = 1.0E-4;
	static final double UPWARD_NORMAL_RATIO = 0.5;

	static Vec3 limitLength(Vec3 vector, double maximum) {
		double lengthSqr = vector.lengthSqr();
		return lengthSqr > maximum * maximum ? vector.scale(maximum / Math.sqrt(lengthSqr)) : vector;
	}

	static boolean separateFootprints(AABB first, AABB second) {
		return !(first.maxX > second.minX)
				|| !(first.minX < second.maxX)
				|| !(first.maxZ > second.minZ)
				|| !(first.minZ < second.maxZ);
	}

	static double contactInverseInertia(OrientedBox box) {
		return 0.25 / Math.max(0.02, box.halfExtents().lengthSqr() / 3.0);
	}

	static double supportFraction(OrientedBox moving, OrientedBox support, Vec3 down, double referenceDrop) {
		double earliest = Double.POSITIVE_INFINITY;
		for (OrientedBox part : moving.parts()) {
			for (OrientedBox surface : support.parts()) {
				if (part.center().y - referenceDrop <= surface.center().y) {
					continue;
				}
				double hit = part.sweep(surface, down);
				if (hit <= 0.0 || hit > 1.0 || hit >= earliest) {
					continue;
				}
				Vec3 normal = part.move(down.scale(hit).add(0.0, -BLOCK_MTV_SKIN, 0.0)).minimumTranslationVector(surface);
				if (normal != null && normal.y > UPWARD_NORMAL_RATIO * normal.length()) {
					earliest = hit;
				}
			}
		}
		return earliest;
	}

	static Vec3 contactVelocity(Entity other) {
		if (!(other instanceof Player player)) {
			return other.getDeltaMovement();
		}

		Vec3 travel = player.position().subtract(player.xo, player.yo, player.zo);
		if (travel.lengthSqr() > 1.0) {
			return Vec3.ZERO;
		}
		return limitLength(travel, 0.38);
	}
}
