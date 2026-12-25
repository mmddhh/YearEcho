package top.ctnstudio.yearecho.world.entity.firecracker;

import top.ctnstudio.yearecho.api.physics.PhysicsWorld;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import top.ctnstudio.yearecho.world.entity.firecracker.BigRedPhysics.Grid;
import top.ctnstudio.yearecho.world.entity.firecracker.BigRedPhysics.Section;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class BigRedContacts {
	private static final double CELL = 0.34;
	private static final double RX = 0.23;
	private static final double RY = BigRedFirecracker.HEIGHT;
	private final Long2ObjectOpenHashMap<List<AABB>> active = new Long2ObjectOpenHashMap<>();
	private final Long2ObjectOpenHashMap<Entry> buckets = new Long2ObjectOpenHashMap<>();
	private final List<Entry> entries = new ArrayList<>();
	private final List<BigRedFirecracker> chains = new ArrayList<>();

	public void resolve(ServerLevel server, Set<Entity> segments) {
		for (Entity entity : segments) {
			if (entity instanceof BigRedFirecracker red && red.isAlive() && !red.isPhysicsSleeping()) {
				indexArea(red.getBoundingBox().inflate(0.35), true);
			}
		}
		if (active.isEmpty()) {
			return;
		}
		int count = 0;
		for (Entity entity : segments) {
			if (!(entity instanceof BigRedFirecracker red) || !red.isAlive()
					|| red.isPhysicsSleeping() && !indexArea(red.getBoundingBox(), false)) {
				continue;
			}
			chains.add(red);
			for (int i = 0; i < red.size(); i++) {
				if (count == entries.size()) {
					entries.add(new Entry());
				}
				Entry entry = entries.get(count++);
				entry.chain = red;
				entry.index = i;
			}
		}
		active.clear();
		Grid blocks = new Grid(area -> PhysicsWorld.blocks(server, null, area));
		for (int pass = 0; pass < 2; pass++) {
			for (int i = 0; i < count; i++) {
				insert(entries.get(i), blocks);
			}
			buckets.clear();
		}
		int cursor = 0;
		for (BigRedFirecracker chain : chains) {
			boolean touched = false;
			for (int i = 0; i < chain.size(); i++) {
				Entry entry = entries.get(cursor++);
				touched |= entry.touched;
				entry.touched = false;
				entry.chain = null;
				entry.next = null;
			}
			if (touched) {
				chain.wakePhysics();
				chain.finishContacts();
			}
		}
		chains.clear();
	}

	// 粗网格只索引活跃串，远处休眠串不展开到节。
	private boolean indexArea(AABB area, boolean add) {
		for (int x = Mth.floor(area.minX) >> 3; x <= Mth.floor(area.maxX) >> 3; x++) {
			for (int y = Mth.floor(area.minY) >> 3; y <= Mth.floor(area.maxY) >> 3; y++) {
				for (int z = Mth.floor(area.minZ) >> 3; z <= Mth.floor(area.maxZ) >> 3; z++) {
					long key = BlockPos.asLong(x, y, z);
					if (add) {
						active.computeIfAbsent(key, ignored -> new ArrayList<>()).add(area);
						continue;
					}
					if (intersectsActive(key, area)) {
						return true;
					}
				}
			}
		}
		return false;
	}

	private boolean intersectsActive(long key, AABB area) {
		var boxes = active.get(key);
		if (boxes == null) {
			return false;
		}

		for (AABB box : boxes) {
			if (box.intersects(area)) {
				return true;
			}
		}
		return false;
	}

	// 只与此前入桶的节配对，每轮每对至多处理一次。坐标按 25/14/25 位打包。
	private void insert(Entry a, Grid blocks) {
		Section node = a.chain.section(a.index);
		Vec3 p = node.pos;
		for (int x = cell(p.x - RX); x <= cell(p.x + RX); x++) {
			for (int y = cell(p.y - RY); y <= cell(p.y + RY); y++) {
				for (int z = cell(p.z - RX); z <= cell(p.z + RX); z++) {
					resolveBucket(a, node, blocks, key(x, y, z));
				}
			}
		}
		p = node.pos;
		a.next = buckets.put(key(cell(p.x), cell(p.y), cell(p.z)), a);
	}

	private void resolveBucket(Entry a, Section node, Grid blocks, long bucket) {
		for (Entry b = buckets.get(bucket); b != null; b = b.next) {
			if (a.chain == b.chain && Math.abs(a.index - b.index) < 3) {
				continue;
			}
			if (separate(node, b.chain.section(b.index), blocks)) {
				a.touched = b.touched = true;
			}
		}
	}

	private static int cell(double coordinate) {
		return Mth.floor(coordinate / CELL);
	}

	private static long key(int x, int y, int z) {
		return ((long) x << 39) | ((long) (z & 0x1ffffff) << 14) | (y & 0x3fff);
	}

	private static boolean separate(Section a, Section b, Grid blocks) {
		double x = (a.pos.x - b.pos.x) / RX;
		double y = (a.pos.y - b.pos.y) / RY;
		double z = (a.pos.z - b.pos.z) / RX;
		double d2 = x * x + y * y + z * z;
		if (d2 >= 0.99999 || a.pinned() && b.pinned()) {
			return false;
		}
		if (d2 < 1E-6) {
			x = z = 0;
			y = a.pinned() ? -0.001 : 0.001;
			d2 = 1E-6;
		}
		double scale = 1 / Math.sqrt(d2) - 1;
		Vec3 correction = new Vec3(x * RX, y * RY, z * RX).scale(scale);
		double weight = 0.5;
		if (a.pinned()) {
			weight = 0;
		} else {
			if (b.pinned()) {
				weight = 1;
			} else {
			if (y > 0 && b.grounded) {
					weight = 0.85;
				} else {
				if (y < 0 && a.grounded) {
						weight = 0.15;
					}
			}
		}
		}
		Vec3 normal = correction.normalize();
		if (!a.pinned()) {
			project(a, blocks, correction, weight, normal);
		}
		if (!b.pinned()) {
			project(b, blocks, correction, weight - 1, normal);
		}
		return true;
	}

	private static void project(Section node, Grid blocks, Vec3 correction, double weight, Vec3 normal) {
		double step = Math.min(Math.abs(weight), 0.09 / correction.length());
		node.project(blocks, correction.scale(Math.copySign(step, weight)));
		Vec3 velocity = node.pos.subtract(node.prevPos);
		double approach = velocity.dot(normal);
		Vec3 tangent = velocity.subtract(normal.scale(approach));
		node.prevPos = node.prevPos.add(tangent.scale(0.12));
		if (approach * weight < 0) {
			node.prevPos = node.prevPos.add(normal.scale(approach));
		}
	}

	private static class Entry {
		BigRedFirecracker chain;
		int index;
		Entry next;
		boolean touched;
	}
}
