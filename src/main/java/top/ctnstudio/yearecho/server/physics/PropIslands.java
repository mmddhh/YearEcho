package top.ctnstudio.yearecho.server.physics;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.common.entity.physics.PhysicsPropEntity;
import top.ctnstudio.yearecho.common.entity.physics.PropRopeSolver;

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
	private final Long2ObjectOpenHashMap<Integer> cells = new Long2ObjectOpenHashMap<>();

	private PropIslands(int count) {
		parents = new int[count];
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
		Map<UUID, Integer> indices = new HashMap<>();
		Map<Group, Integer> groupIndices = new IdentityHashMap<>();
		for (int index = 0; index < bodies.size(); index++) {
			PhysicsPropEntity body = bodies.get(index);
			parents[index] = index;
			indices.put(body.getUUID(), index);
			Group group = sleeping.get(body);
			if (group != null) {
				join(index, groupIndices.putIfAbsent(group, index));
			}
			AABB extent = body.getBoundingBox();
			AABB area = body.isPhysicsSleeping() ? extent : extent.inflate(Math.min(PropRopeSolver.MAX_SPEED, body.estimatedTravel())
					+ extent.getSize() + 0.25);
			connectCells(index, area);
		}
		for (int index = 0; index < bodies.size(); index++) {
			join(index, indices.get(bodies.get(index).ropeAnchorId()));
		}
	}

	private void connectCells(int index, AABB area) {
		int minX = Mth.floor(area.minX / CELL_SIZE);
		int minY = Mth.floor(area.minY / CELL_SIZE);
		int minZ = Mth.floor(area.minZ / CELL_SIZE);
		int maxX = Mth.floor(area.maxX / CELL_SIZE);
		int maxY = Mth.floor(area.maxY / CELL_SIZE);
		int maxZ = Mth.floor(area.maxZ / CELL_SIZE);
		Integer representative = index;
		for (int cellX = minX; cellX <= maxX; cellX++) {
			for (int cellY = minY; cellY <= maxY; cellY++) {
				for (int cellZ = minZ; cellZ <= maxZ; cellZ++) {
					long key = SectionPos.asLong(cellX, cellY, cellZ);
					join(index, cells.putIfAbsent(key, representative));
				}
			}
		}
	}

	private void join(int index, @Nullable Integer other) {
		if (other != null) {
			parents[root(index)] = root(other);
		}
	}

	private int root(int index) {
		while (parents[index] != index) {
			parents[index] = parents[parents[index]];
			index = parents[index];
		}
		return index;
	}
}
