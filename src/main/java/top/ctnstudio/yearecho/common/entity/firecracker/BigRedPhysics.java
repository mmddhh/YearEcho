package top.ctnstudio.yearecho.common.entity.firecracker;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

public final class BigRedPhysics {
	private static final double RADIUS = BigRedFirecracker.HEIGHT / 2;
	private static final double GRAVITY = 0.045;
	private static final double AIR_DRAG = 0.97;
	private static final double GROUND_DRAG = 0.55;
	private static final double STATIC_FRICTION = 0.012;
	private static final int PASSES = 6;

	public static final class Section {
		Vec3 pos;
		Vec3 prevPos;
		Vec3 start;
		@Nullable BlockPos pinBlock;
		boolean waxed;
		boolean environmentExposed;
		int fuseTotalTicks;
		long fuseDeadline;
		@Nullable UUID burnOwner;
		private final List<VoxelShape> obstacles = new ArrayList<>();
		private boolean grounded;

		public Section(Vec3 position) {
			pos = prevPos = start = position;
		}

		public Vec3 position(float partial) {
			return prevPos.lerp(pos, partial);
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
			if (!pinned()) prevPos = prevPos.subtract(velocity);
		}

		AABB bounds() {
			return new AABB(pos, pos).inflate(RADIUS);
		}

		void project(Level level, Vec3 correction) {
			Vec3 before = pos;
			level.getBlockCollisions(null, bounds().expandTowards(correction)).forEach(obstacles::add);
			move(correction);
			obstacles.clear();
			// 位置修正不应被 Verlet 积分当成额外的速度。
			prevPos = prevPos.add(pos.subtract(before));
		}

		private void move(Vec3 delta) {
			if (obstacles.isEmpty()) {
				pos = pos.add(delta);
				return;
			}
			AABB box = bounds();
			double y = Shapes.collide(Axis.Y, box, obstacles, delta.y);
			if (y > delta.y) grounded = true;
			box = box.move(0, y, 0);
			double x = Shapes.collide(Axis.X, box, obstacles, delta.x);
			double z = Shapes.collide(Axis.Z, box.move(x, 0, 0), obstacles, delta.z);
			pos = pos.add(x, y, z);
		}

		private void separate(AABB block) {
			AABB box = bounds();
			if (!box.intersects(block)) return;
			double dx = nearest(block.minX - box.maxX, block.maxX - box.minX);
			double dy = nearest(block.minY - box.maxY, block.maxY - box.minY);
			double dz = nearest(block.minZ - box.maxZ, block.maxZ - box.minZ);
			if (Math.abs(dy) <= Math.min(Math.abs(dx), Math.abs(dz))) pos = pos.add(0, dy, 0);
			else if (Math.abs(dx) < Math.abs(dz)) pos = pos.add(dx, 0, 0);
			else pos = pos.add(0, 0, dz);
		}

		private static double nearest(double low, double high) {
			return -low < high ? low : high;
		}
	}

	@FunctionalInterface
	public interface Terrain {
		Iterable<VoxelShape> collisions(AABB area);
	}

	static Vec3 feedPoint(Level level, Vec3 from, Vec3 target) {
		var node = new Section(from);
		Vec3 delta = target.subtract(from).normalize().scale(BigRedFirecracker.SECTION_STEP);
		level.getBlockCollisions(null, node.bounds().expandTowards(delta)).forEach(node.obstacles::add);
		node.move(delta);
		return node.pos;
	}

	public static double advance(List<Section> nodes, Terrain terrain, @Nullable Vec3 hand) {
		for (var node : nodes) {
			node.start = node.pos;
			if (node.pinned()) continue;
			Vec3 velocity = node.pos.subtract(node.prevPos).scale(AIR_DRAG).add(0, -GRAVITY, 0);
			if (velocity.lengthSqr() > 0.25) velocity = velocity.normalize().scale(0.5);
			node.prevPos = node.pos;
			node.grounded = false;
			var box = node.bounds();
			for (var shape : terrain.collisions(box.inflate(0.75))) {
				node.obstacles.add(shape);
				if (shape.bounds().intersects(box)) shape.toAabbs().forEach(node::separate);
			}
			node.move(velocity);
		}
		for (int pass = 0; pass < PASSES; pass++) {
			var tail = nodes.getLast();
			if (hand != null && !tail.pinned()) {
				Vec3 pull = hand.subtract(tail.pos);
				double length = pull.length();
				if (length > BigRedFirecracker.SECTION_STEP) {
					tail.move(pull.scale(Math.min(0.08, length - BigRedFirecracker.SECTION_STEP) / length));
				}
			}
			for (int j = 1; j < nodes.size(); j++) {
				int i = pass % 2 == 0 ? nodes.size() - j : j;
				Section a = nodes.get(i - 1), b = nodes.get(i);
				Vec3 span = b.pos.subtract(a.pos);
				double length = span.length();
				Vec3 correction = length < 1E-7 ? new Vec3(-BigRedFirecracker.SECTION_STEP, 0, 0)
						: span.scale((length - BigRedFirecracker.SECTION_STEP) / length);
				if (correction.lengthSqr() < 1E-10) continue;
				if (!a.pinned()) a.move(correction.scale(b.pinned() ? 1 : 0.5));
				if (!b.pinned()) b.move(correction.scale(a.pinned() ? -1 : -0.5));
			}
		}
		// 最后一轮节距约束后收回松弛量，避免手不动时重力反复拉出新节。
		Section end = nodes.getLast();
		if (hand != null && !end.pinned()) {
			Vec3 delta = hand.subtract(end.pos);
			double distance = delta.length();
			if (distance > BigRedFirecracker.SECTION_STEP) {
				end.move(delta.scale((distance - BigRedFirecracker.SECTION_STEP) / distance));
			}
		}
		double motion = 0;
		for (var node : nodes) {
			node.obstacles.clear();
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
		Vec3 origin = nodes.getFirst().pos;
		tag.putDouble("X", origin.x);
		tag.putDouble("Y", origin.y);
		tag.putDouble("Z", origin.z);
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
		tag.putByteArray("D", Arrays.copyOf(bytes.array(), bytes.position()));
		return tag;
	}

	public static Vec3[] decode(CompoundTag tag) {
		var bytes = ByteBuffer.wrap(tag.getByteArray("D"));
		var points = new Vec3[Byte.toUnsignedInt(bytes.get())];
		points[0] = new Vec3(tag.getDouble("X"), tag.getDouble("Y"), tag.getDouble("Z"));
		for (int i = 1; i < points.length; i++) {
			int dx = bytes.get();
			Vec3 delta = dx == Byte.MIN_VALUE ? new Vec3(bytes.getShort(), bytes.getShort(), bytes.getShort())
					: new Vec3(dx, bytes.get(), bytes.get());
			points[i] = points[i - 1].add(delta.scale(1.0 / 256));
		}
		return points;
	}
}
