package top.ctnstudio.yearecho.common.gameplay.placement;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import top.ctnstudio.yearecho.common.collision.OrientedBox;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

class PlacementSearch {
	static final double SEPARATION = 0.0001;
	private static final double SEARCH_STEP = 0.125;
	private static final int SEARCH_STEPS = 6;
	private static final List<Vec3> FACE_OFFSETS = faceOffsets();
	static final double RADIUS = SEARCH_STEP * SEARCH_STEPS;

	private static List<Vec3> faceOffsets() {
		List<Vec3> offsets = new ArrayList<>();
		for (int horizontal = -SEARCH_STEPS; horizontal <= SEARCH_STEPS; horizontal++) {
			for (int vertical = -SEARCH_STEPS; vertical <= SEARCH_STEPS; vertical++) {
				int squared = horizontal * horizontal + vertical * vertical;
				if (squared > 0 && squared <= SEARCH_STEPS * SEARCH_STEPS) {
					offsets.add(new Vec3(horizontal * SEARCH_STEP, vertical * SEARCH_STEP, 0));
				}
			}
		}
		offsets.sort(Comparator.comparingDouble(Vec3::lengthSqr));
		return List.copyOf(offsets);
	}

	static List<Vec3> candidateOffsets(
			OrientedBox body,
			List<Obstacle> obstacles,
			Vec3 normal, Vec3 tangent, Vec3 bitangent) {
		Set<Double> horizontal = new LinkedHashSet<>();
		Set<Double> vertical = new LinkedHashSet<>();
		horizontal.add(0.0);
		vertical.add(0.0);
		double normalRadius = body.projectedRadius(normal);
		double tangentRadius = body.projectedRadius(tangent);
		double bitangentRadius = body.projectedRadius(bitangent);
		for (Obstacle entry : obstacles) {
			OrientedBox obstacle = entry.shape;
			Vec3 delta = obstacle.center().subtract(body.center());
			if (Math.abs(delta.dot(normal)) >= normalRadius + obstacle.projectedRadius(normal)) {
				continue;
			}
			addEdges(horizontal, delta.dot(tangent), tangentRadius + obstacle.projectedRadius(tangent));
			addEdges(vertical, delta.dot(bitangent), bitangentRadius + obstacle.projectedRadius(bitangent));
		}
		if (horizontal.size() == 1 && vertical.size() == 1) {
			return FACE_OFFSETS;
		}

		List<Vec3> offsets = new ArrayList<>(FACE_OFFSETS);
		double radius = RADIUS;
		for (double across : horizontal) {
			for (double along : vertical) {
				double distance = across * across + along * along;
				if (distance > 0.0 && distance <= radius * radius) {
					offsets.add(new Vec3(across, along, 0));
				}
			}
		}
		offsets.sort(Comparator.comparingDouble(Vec3::lengthSqr));
		return offsets;
	}

	private static void addEdges(Set<Double> offsets, double center, double radius) {
		double lower = center - radius - SEPARATION;
		double upper = center + radius + SEPARATION;
		if (Math.abs(lower) <= RADIUS) {
			offsets.add(lower);
		}
		if (Math.abs(upper) <= RADIUS) {
			offsets.add(upper);
		}
	}

	static Quaternionf orientation(Vec3 normal, Vec3 point, Player player, boolean basin, Vec3 eye, boolean hanging) {
		boolean wall = Math.abs(normal.y) < 0.5;
		Vec3 heading = Vec3.directionFromRotation(0.0F, player.getYRot());
		Vec3 up = normal;
		Vec3 front = wall ? PropPlacement.WORLD_UP : heading;
		if (player.isShiftKeyDown() && !basin) {
			Vec3 toPlayer = eye.subtract(point);
			up = toPlayer.lengthSqr() < 1.0E-10 ? normal : toPlayer.normalize();
			front = Math.abs(up.y) < 0.99 ? PropPlacement.WORLD_UP : heading;
		} else {
			if (hanging || player.isShiftKeyDown() && wall) {
				up = PropPlacement.WORLD_UP;
				front = wall ? normal : heading;
			} else {
			if (player.isShiftKeyDown()) {
					up = normal.scale(-1.0);
				}
		}
		}
		front = front.subtract(up.scale(front.dot(up))).normalize();
		return new Quaternionf().lookAlong(front.scale(-1.0).toVector3f(), up.toVector3f()).conjugate();
	}

	record Obstacle(OrientedBox shape, AABB bounds) {
	}
}
