package top.ctnstudio.yearecho.server.physics;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import top.ctnstudio.yearecho.world.entity.physics.PhysicsPropEntity;
import top.ctnstudio.yearecho.world.entity.physics.PropRopeSolver;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class PropIslands {
	private static final int CELL_SIZE = 8;
	private final int[] parents;
	private final Long2IntOpenHashMap cells = new Long2IntOpenHashMap();

	private int components;

	private PropIslands(int count) {
		parents = new int[count];
		components = count;
		cells.defaultReturnValue(-1);
	}

	public static void step(ServerLevel level, List<PhysicsPropEntity> bodies, Map<PhysicsPropEntity, ?> sleeping) {
		if (!hasActiveBody(bodies)) {
			return;
		}
		if (bodies.size() == 1) {
			PropRopeSolver.step(level, bodies);
			return;
		}
		PropIslands islands = new PropIslands(bodies.size());
		islands.connect(bodies, sleeping);
		if (islands.components == 1) {
			PropRopeSolver.step(level, bodies);
			return;
		}

		Map<Integer, List<PhysicsPropEntity>> groups = new LinkedHashMap<>();
		for (int index = 0; index < bodies.size(); index++) {
			groups.computeIfAbsent(islands.root(index), ignored -> new ArrayList<>()).add(bodies.get(index));
		}
		for (List<PhysicsPropEntity> group : groups.values()) {
			if (hasActiveBody(group)) {
				PropRopeSolver.step(level, group);
			}
		}
	}

	private static boolean hasActiveBody(List<PhysicsPropEntity> bodies) {
		for (PhysicsPropEntity body : bodies) {
			if (!body.isPhysicsSleeping()) {
				return true;
			}
		}
		return false;
	}

	private <Group> void connect(List<PhysicsPropEntity> bodies, Map<PhysicsPropEntity, Group> sleeping) {
		boolean hasAnchors = false;
		Map<Group, Integer> groupIndices = new IdentityHashMap<>();
		for (int index = 0; index < bodies.size(); index++) {
			PhysicsPropEntity body = bodies.get(index);
			parents[index] = index;
			hasAnchors |= body.ropeAnchorId() != null;
			Group group = sleeping.get(body);
			if (group != null) {
				Integer sibling = groupIndices.putIfAbsent(group, index);
				if (sibling != null) {
					join(index, sibling);
				}
			}
			AABB extent = body.getBoundingBox();
			AABB area = body.isPhysicsSleeping() ? extent : extent.inflate(Math.min(PropRopeSolver.MAX_SPEED, body.estimatedTravel())
					+ extent.getSize() + 0.25);
			connectCells(index, area);
		}
		if (!hasAnchors || components == 1) {
			return;
		}

		Map<UUID, Integer> indices = new HashMap<>(bodies.size());
		for (int index = 0; index < bodies.size(); index++) {
			indices.put(bodies.get(index).getUUID(), index);
		}
		for (int index = 0; index < bodies.size(); index++) {
			Integer anchor = indices.get(bodies.get(index).ropeAnchorId());
			if (anchor != null) {
				join(index, anchor);
			}
		}
	}

	private void connectCells(int index, AABB area) {
		int minX = Mth.floor(area.minX / CELL_SIZE);
		int minY = Mth.floor(area.minY / CELL_SIZE);
		int minZ = Mth.floor(area.minZ / CELL_SIZE);
		int maxX = Mth.floor(area.maxX / CELL_SIZE);
		int maxY = Mth.floor(area.maxY / CELL_SIZE);
		int maxZ = Mth.floor(area.maxZ / CELL_SIZE);
		for (int cellX = minX; cellX <= maxX; cellX++) {
			for (int cellY = minY; cellY <= maxY; cellY++) {
				for (int cellZ = minZ; cellZ <= maxZ; cellZ++) {
					long key = SectionPos.asLong(cellX, cellY, cellZ);
					join(index, cells.putIfAbsent(key, index));
				}
			}
		}
	}

	private void join(int index, int other) {
		if (other < 0 || components == 1) {
			return;
		}

		int first = root(index);
		int second = root(other);
		if (first == second) {
			return;
		}

		parents[first] = second;
		components--;
	}

	private int root(int index) {
		while (parents[index] != index) {
			parents[index] = parents[parents[index]];
			index = parents[index];
		}
		return index;
	}
}
