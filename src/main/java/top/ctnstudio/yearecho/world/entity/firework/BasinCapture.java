package top.ctnstudio.yearecho.world.entity.firework;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import top.ctnstudio.yearecho.world.entity.firecracker.FlyingBasinEntity;
import top.ctnstudio.yearecho.server.physics.BasinContacts;
import top.ctnstudio.yearecho.server.physics.EntityMotion;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;
import top.ctnstudio.yearecho.common.collision.OrientedBox;
import top.ctnstudio.yearecho.util.entity.BasinHeadLandingUtil;
import java.util.LinkedHashSet;
import java.util.Map;

class BasinCapture {
	static final double CONTACT_MARGIN = 0.1;

	static boolean catchBasin(FireworkCarrierEntity carrier, ServerLevel server, OrientedBox topStart, OrientedBox topEnd) {
		AABB bounds = BasinHeadLandingUtil.sweptBounds(topStart, topEnd);
		var candidates = new LinkedHashSet<>(server.getEntitiesOfClass(FlyingBasinEntity.class,
				bounds.inflate(EntityContactBoxes.BROAD_PHASE_MARGIN)));
		if (topStart != topEnd) {
			candidates.addAll(BasinContacts.movingBasins(server, bounds));
		}
		return candidates.stream().filter(basin -> basin.isAlive() && basin.level() == server
						&& !basin.isPassenger() && !basin.isGlued() && !basin.isAirborne() && !basin.wasReleasedThisTick()
						&& !EntityMotion.isDiscontinuous(server, basin))
				.map(basin -> Map.entry(basin, catchTime(server, topStart, topEnd, bounds, basin)))
				.filter(candidate -> Double.isFinite(candidate.getValue()))
				.anyMatch(candidate -> carrier.attachBasin(candidate.getKey()));
	}

	private static double catchTime(
			ServerLevel server,
			OrientedBox topStart,
			OrientedBox topEnd,
			AABB bounds,
			FlyingBasinEntity basin) {
		OrientedBox basinEnd = EntityContactBoxes.at(basin);
		OrientedBox bottomEnd = BasinHeadLandingUtil.faceLayer(basinEnd, false);
		if (topStart == topEnd) {
			return topEnd.intersects(bottomEnd) ? 0.0 : Double.POSITIVE_INFINITY;
		}

		OrientedBox basinStart = BasinContacts.startBox(server, basin, basinEnd);
		if (basinStart == null) {
			return topEnd.intersects(bottomEnd) ? 1.0 : Double.POSITIVE_INFINITY;
		}

		OrientedBox bottomStart = BasinHeadLandingUtil.faceLayer(basinStart, false);
		Vec3 up = topStart.axisY();
		double startGap = bottomStart.center().subtract(topStart.center()).dot(up);
		double endGap = bottomEnd.center().subtract(topEnd.center()).dot(up);
		if (startGap < -CONTACT_MARGIN || endGap >= startGap
				|| !bounds.intersects(BasinHeadLandingUtil.sweptBounds(bottomStart, bottomEnd))) {
			return Double.POSITIVE_INFINITY;
		}

		return topStart.sweep(topEnd, bottomStart, bottomEnd);
	}
}
