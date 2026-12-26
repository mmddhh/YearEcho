package top.ctnstudio.yearecho.world.entity.firecracker;

import top.ctnstudio.yearecho.api.physics.PhysicsTags;
import top.ctnstudio.yearecho.api.physics.PhysicsWorld;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

public class BigRedPhysics {
	private static final double RADIUS = BigRedFirecracker.HEIGHT / 2;
	private static final double GRAVITY = 0.045;
	private static final double AIR_DRAG = 0.97;
	private static final double GROUND_DRAG = 0.55;
	private static final double STATIC_FRICTION = 0.012;
	private static final int PASSES = 4;

	static Vec3 feedPoint(Level level, Vec3 from, Vec3 target) {
		var node = new Section(from);
		Vec3 delta = target.subtract(from).normalize().scale(BigRedFirecracker.SECTION_STEP);
		node.move(new Grid(area -> PhysicsWorld.blocks(level, null, area)), delta);
		return node.pos;
	}

	public static double advance(List<Section> nodes, Terrain terrain, @Nullable Vec3 hand) {
		Grid grid = new Grid(terrain);
		integrate(nodes, grid);
		for (int pass = 0; pass < PASSES; pass++) {
			var tail = nodes.get(nodes.size() - 1);
			if (hand != null && !tail.pinned()) {
				Vec3 pull = hand.subtract(tail.pos);
				double length = pull.length();
				if (length > BigRedFirecracker.SECTION_STEP) {
					tail.move(grid, pull.scale(Math.min(0.08, length - BigRedFirecracker.SECTION_STEP) / length));
				}
			}
			boolean corrected = constrainLinks(nodes, grid, pass % 2 == 0);
			if (!corrected && hand == null) {
				break;
			}
		}
		// 最后一轮节距约束后收回松弛量，避免手不动时重力反复拉出新节。
		Section end = nodes.get(nodes.size() - 1);
		if (hand != null && !end.pinned()) {
			Vec3 delta = hand.subtract(end.pos);
			double distance = delta.length();
			if (distance > BigRedFirecracker.SECTION_STEP) {
				end.move(grid, delta.scale((distance - BigRedFirecracker.SECTION_STEP) / distance));
			}
		}
		return finishMotion(nodes);
	}

	private static void integrate(List<Section> nodes, Grid grid) {
		for (var node : nodes) {
			node.start = node.pos;
			if (node.pinned()) {
				continue;
			}
			Vec3 velocity = node.pos.subtract(node.prevPos).scale(AIR_DRAG).add(0, -GRAVITY, 0);
			if (velocity.lengthSqr() > 0.25) {
				velocity = velocity.normalize().scale(0.5);
			}
			node.prevPos = node.pos;
			node.grounded = false;
			for (AABB block : grid.query(node.pos, Vec3.ZERO)) {
				node.separate(block);
			}
			node.move(grid, velocity);
		}
	}

	private static boolean constrainLinks(List<Section> nodes, Grid grid, boolean reverse) {
		boolean corrected = false;
		for (int j = 1; j < nodes.size(); j++) {
			int i = reverse ? nodes.size() - j : j;
			Section a = nodes.get(i - 1), b = nodes.get(i);
			if (a.pinned() && b.pinned()) {
				continue;
			}

			Vec3 span = b.pos.subtract(a.pos);
			double length = span.length();
			Vec3 correction = length < 1E-7 ? new Vec3(-BigRedFirecracker.SECTION_STEP, 0, 0)
					: span.scale((length - BigRedFirecracker.SECTION_STEP) / length);
			if (correction.lengthSqr() < 1E-10) {
				continue;
			}
			corrected = true;
			if (!a.pinned()) {
				a.move(grid, correction.scale(b.pinned() ? 1 : 0.5));
			}
			if (!b.pinned()) {
				b.move(grid, correction.scale(a.pinned() ? -1 : -0.5));
			}
		}
		return corrected;
	}

	private static double finishMotion(List<Section> nodes) {
		double motion = 0;
		for (var node : nodes) {
			Vec3 moved = node.pos.subtract(node.prevPos);
			motion += moved.lengthSqr();
			if (node.grounded) {
				double drag = moved.horizontalDistance() < STATIC_FRICTION ? 0 : GROUND_DRAG;
				node.prevPos = node.pos.subtract(moved.multiply(drag, 1, drag));
			}
		}
		return motion;
	}

	// 对绝对坐标取整再差分，避免长串累计量化误差。常规每节三个字节。
	public static CompoundTag encode(List<Section> nodes) {
		var tag = new CompoundTag();
		Vec3 origin = nodes.get(0).pos;
		PhysicsTags.writeDouble(tag, "X", origin.x);
		PhysicsTags.writeDouble(tag, "Y", origin.y);
		PhysicsTags.writeDouble(tag, "Z", origin.z);
		var bytes = ByteBuffer.allocate(1 + (nodes.size() - 1) * 7);
		bytes.put((byte) nodes.size());
		int x = 0, y = 0, z = 0;
		for (int i = 1; i < nodes.size(); i++) {
			Vec3 p = nodes.get(i).pos.subtract(origin).scale(256);
			int nx = (int) Math.round(p.x), ny = (int) Math.round(p.y), nz = (int) Math.round(p.z);
			int dx = nx - x, dy = ny - y, dz = nz - z;
			if (Math.max(Math.max(Math.abs(dx), Math.abs(dy)), Math.abs(dz)) < 128) {
				bytes.put((byte) dx).put((byte) dy).put((byte) dz);
			} else {
				bytes.put(Byte.MIN_VALUE).putShort((short) dx).putShort((short) dy).putShort((short) dz);
			}
			x = nx;
			y = ny;
			z = nz;
		}
		PhysicsTags.writeByteArray(tag, "D", Arrays.copyOf(bytes.array(), bytes.position()));
		return tag;
	}

	public static Vec3[] decode(CompoundTag tag) {
		var stream = new Positions(tag);
		var points = new Vec3[stream.count];
		for (int i = 0; i < points.length; i++) {
			points[i] = stream.next();
		}
		return points;
	}

	public static class Section {
		Vec3 pos;
		Vec3 prevPos;
		Vec3 start;

		private Vec3 renderFrom;
		private Vec3 renderTo;
		@Nullable BlockPos pinBlock;
		boolean waxed;
		boolean environmentExposed;
		int fuseTotalTicks;
		long fuseDeadline;
		@Nullable UUID burnOwner;
		boolean grounded;

		public Section(Vec3 position) {
			pos = prevPos = start = renderFrom = renderTo = position;
		}

		public Vec3 position(float partial) {
			return prevPos.lerp(pos, partial);
		}

		Vec3 renderPosition(float partial) {
			return renderFrom.lerp(renderTo, partial);
		}

		public void interpolate(Vector3d point, float fraction) {
			point.set(Mth.lerp(fraction, renderFrom.x, renderTo.x), Mth.lerp(fraction, renderFrom.y, renderTo.y),
					Mth.lerp(fraction, renderFrom.z, renderTo.z));
		}

		public boolean pinned() {
			return pinBlock != null;
		}

		public boolean burning() {
			return fuseTotalTicks > 0;
		}

		public float remaining(long now, float partial) {
			return burning() ? Math.max(0, fuseDeadline - now - partial) : 0;
		}

		public float fuseRatio(long now, float partial) {
			return burning() ? Math.min(1, remaining(now, partial) / fuseTotalTicks) : 1;
		}

		public void impulse(Vec3 velocity) {
			if (!pinned()) {
				prevPos = prevPos.subtract(velocity);
			}
		}

		AABB bounds() {
			return new AABB(pos, pos).inflate(RADIUS);
		}

		void project(Level level, Vec3 correction) {
			project(new Grid(area -> PhysicsWorld.blocks(level, null, area)), correction);
		}

		void project(Grid grid, Vec3 correction) {
			Vec3 before = pos;
			move(grid, correction);
			// 位置投影本身不产生 Verlet 速度。
			prevPos = prevPos.add(pos.x - before.x, pos.y - before.y, pos.z - before.z);
		}

		private void move(Grid grid, Vec3 delta) {
			var blocks = grid.query(pos, delta);
			double x = delta.x, y = delta.y, z = delta.z;
			for (int i = 0; i < blocks.size(); i++) {
				AABB b = blocks.get(i);
				if (overlaps(pos.x, b.minX, b.maxX) && overlaps(pos.z, b.minZ, b.maxZ)) {
					y = clip(pos.y, y, b.minY, b.maxY);
				}
			}
			if (y > delta.y) {
				grounded = true;
			}
			for (int i = 0; i < blocks.size(); i++) {
				AABB b = blocks.get(i);
				if (overlaps(pos.y + y, b.minY, b.maxY) && overlaps(pos.z, b.minZ, b.maxZ)) {
					x = clip(pos.x, x, b.minX, b.maxX);
				}
			}
			for (int i = 0; i < blocks.size(); i++) {
				AABB b = blocks.get(i);
				if (overlaps(pos.y + y, b.minY, b.maxY) && overlaps(pos.x + x, b.minX, b.maxX)) {
					z = clip(pos.z, z, b.minZ, b.maxZ);
				}
			}
			pos = pos.add(x, y, z);
		}

		private static boolean overlaps(double center, double min, double max) {
			return center + RADIUS > min + 1E-7 && center - RADIUS < max - 1E-7;
		}

		private static double clip(double center, double delta, double min, double max) {
			if (delta > 0 && center + RADIUS <= min + 1E-7) {
				return Math.min(delta, min - center - RADIUS);
			}
			if (delta < 0 && center - RADIUS >= max - 1E-7) {
				return Math.max(delta, max - center + RADIUS);
			}
			return delta;
		}

		private void separate(AABB block) {
			if (!block.intersects(pos.x - RADIUS, pos.y - RADIUS, pos.z - RADIUS,
					pos.x + RADIUS, pos.y + RADIUS, pos.z + RADIUS)) {
				return;
			}
			AABB box = bounds();
			double dx = nearest(block.minX - box.maxX, block.maxX - box.minX);
			double dy = nearest(block.minY - box.maxY, block.maxY - box.minY);
			double dz = nearest(block.minZ - box.maxZ, block.maxZ - box.minZ);
			if (Math.abs(dy) <= Math.min(Math.abs(dx), Math.abs(dz))) {
				pos = pos.add(0, dy, 0);
			} else {
				if (Math.abs(dx) < Math.abs(dz)) {
					pos = pos.add(dx, 0, 0);
				} else {
					pos = pos.add(0, 0, dz);
				}
			}
		}

		private static double nearest(double low, double high) {
			return -low < high ? low : high;
		}
	}

	// 快照保留在原节点上。仅在缺包时创建可复用的局部模拟，结果只写入渲染端点。
	static class Playback {
		private static final int PREDICTION_TICKS = 2;
		private static final int RETURN_TICKS = 3;
		private static final int SETTLED_TICK = PREDICTION_TICKS + RETURN_TICKS + 1;
		private static final double MIN_MOTION_SQUARED = 0.01 * 0.01;
		private static final double MAX_HAND_LEAD = 0.06;

		private final List<Section> window = new ArrayList<>();
		private int first;
		private int age;

		void received() {
			age = 0;
		}

		boolean active() {
			return age <= SETTLED_TICK;
		}

		void tick(List<Section> nodes, Terrain terrain, @Nullable Vec3 hand) {
			if (age > PREDICTION_TICKS) {
				reconcile(nodes);
				age++;
				return;
			}

			for (int i = 0; i < nodes.size(); i++) {
				Section node = nodes.get(i);
				node.renderFrom = node.renderTo;
				node.renderTo = node.pos;
			}
			if (age > 0) {
				predict(nodes, terrain);
			}
			if (hand != null) {
				followHand(nodes.get(nodes.size() - 1), hand, terrain);
			}
			age++;
		}

		private void predict(List<Section> nodes, Terrain terrain) {
			if (age == 1) {
				prepareWindow(nodes);
			}
			if (window.isEmpty()) {
				return;
			}

			advance(window, terrain, null);
			for (int i = 0; i < window.size(); i++) {
				nodes.get(first + i).renderTo = window.get(i).pos;
			}
		}

		private void prepareWindow(List<Section> nodes) {
			first = nodes.size();
			int last = -1;
			for (int i = 0; i < nodes.size(); i++) {
				Section node = nodes.get(i);
				if (!node.pinned() && node.pos.distanceToSqr(node.prevPos) > MIN_MOTION_SQUARED) {
					first = Math.min(first, i);
					last = i;
				}
			}
			if (last < 0) {
				window.clear();
				return;
			}

			// 保留约束传播所需的相邻炮节，截断处固定在快照上，避免预测把静止段拉开。
			first = Math.max(0, first - PASSES);
			last = Math.min(nodes.size() - 1, last + PASSES);
			resetWindow(nodes, last);
		}

		private void resetWindow(List<Section> nodes, int last) {
			int count = last - first + 1;
			if (window.size() > count) {
				window.subList(count, window.size()).clear();
			}
			for (int i = first; i <= last; i++) {
				Section source = nodes.get(i);
				if (i - first == window.size()) {
					window.add(new Section(source.pos));
				}
				Section copy = window.get(i - first);
				copy.pos = source.pos;
				copy.prevPos = source.prevPos;
				boolean boundary = (i == first && i > 0) || (i == last && i < nodes.size() - 1);
				copy.pinBlock = boundary ? BlockPos.containing(source.pos) : source.pinBlock;
			}
		}

		private void reconcile(List<Section> nodes) {
			int remaining = SETTLED_TICK - age;
			for (Section node : nodes) {
				node.renderFrom = node.renderTo;
				if (node.renderTo != node.pos) {
					node.renderTo = remaining > 1 ? node.renderTo.lerp(node.pos, 1.0 / remaining) : node.pos;
				}
			}
		}

		private void followHand(Section tail, Vec3 hand, Terrain terrain) {
			if (tail.pinned()) {
				return;
			}

			Vec3 pull = hand.subtract(tail.renderTo);
			double distance = pull.length();
			if (distance <= BigRedFirecracker.SECTION_STEP) {
				return;
			}

			var tip = new Section(tail.renderTo);
			double lead = Math.min(MAX_HAND_LEAD, distance - BigRedFirecracker.SECTION_STEP);
			tip.move(new Grid(terrain), pull.scale(lead / distance));
			tail.renderTo = tip.pos;
		}
	}

	@FunctionalInterface
	public interface Terrain {
		Iterable<VoxelShape> collisions(AABB area);
	}

	static class Grid {
		private final Terrain terrain;
		private final Long2ObjectOpenHashMap<List<AABB>> cells = new Long2ObjectOpenHashMap<>();
		private final List<AABB> hits = new ArrayList<>();

		Grid(Terrain terrain) {
			this.terrain = terrain;
		}

		// 按扫过的格子查询，拉拽和约束投影超出初始范围时也能碰到墙。
		List<AABB> query(Vec3 p, Vec3 delta) {
			hits.clear();
			int maxX = Mth.floor(p.x + RADIUS + Math.max(0, delta.x));
			int maxY = Mth.floor(p.y + RADIUS + Math.max(0, delta.y));
			int maxZ = Mth.floor(p.z + RADIUS + Math.max(0, delta.z));
			for (int x = Mth.floor(p.x - RADIUS + Math.min(0, delta.x)); x <= maxX; x++) {
				for (int y = Mth.floor(p.y - RADIUS + Math.min(0, delta.y)); y <= maxY; y++) {
					for (int z = Mth.floor(p.z - RADIUS + Math.min(0, delta.z)); z <= maxZ; z++) {
						List<AABB> boxes = cellBoxes(x, y, z);
						for (int i = 0; i < boxes.size(); i++) {
							hits.add(boxes.get(i));
						}
					}
				}
			}
			return hits;
		}

		private List<AABB> cellBoxes(int x, int y, int z) {
			long key = BlockPos.asLong(x, y, z);
			List<AABB> boxes = cells.get(key);
			if (boxes == null) {
				boxes = new ArrayList<>();
				for (VoxelShape shape : terrain.collisions(new AABB(x, y, z, x + 1, y + 1, z + 1))) {
					boxes.addAll(shape.toAabbs());
				}
				cells.put(key, boxes);
			}
			return boxes;
		}
	}

	static class Positions {
		private final ByteBuffer bytes;
		private double x, y, z;
		private int index;
		final int count;

		Positions(CompoundTag tag) {
			bytes = ByteBuffer.wrap(PhysicsTags.readByteArray(tag, "D"));
			count = Byte.toUnsignedInt(bytes.get());
			x = PhysicsTags.readDouble(tag, "X");
			y = PhysicsTags.readDouble(tag, "Y");
			z = PhysicsTags.readDouble(tag, "Z");
		}

		Vec3 next() {
			if (index++ > 0) {
				int dx = bytes.get();
				boolean wide = dx == Byte.MIN_VALUE;
				x += (wide ? bytes.getShort() : dx) / 256.0;
				y += (wide ? bytes.getShort() : bytes.get()) / 256.0;
				z += (wide ? bytes.getShort() : bytes.get()) / 256.0;
			}
			return new Vec3(x, y, z);
		}
	}
}
