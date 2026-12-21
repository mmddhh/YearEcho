package top.ctnstudio.yearecho.client.granular;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import top.ctnstudio.yearecho.common.gameplay.granular.SweepArea;
import top.ctnstudio.yearecho.common.gameplay.granular.SweepPath;

import java.util.Arrays;

/**
 * 按各个碰撞面单独裁剪填充区域，圆形外边缘另行处理。
 */
final class SweepPreview {
	private static final int SEGMENTS = 96;
	private static final Vec3[] RIM = new Vec3[SEGMENTS + 1];

	static {
		for (int i = 0; i <= SEGMENTS; i++) {
			double angle = i * 2 * Math.PI / SEGMENTS;
			RIM[i] = new Vec3(Math.sin(angle), 0, -Math.cos(angle));
		}
	}

	private final PoseStack.Pose pose;
	private final VertexConsumer vertices;
	private final double radius;
	private final int color;
	private final double[] heights = new double[SEGMENTS];

	SweepPreview(PoseStack poses, VertexConsumer vertices, SweepArea area) {
		this.pose = poses.last();
		this.vertices = vertices;
		radius = area.radius;
		color = area.gather ? 0x60dfff : 0xffd166;
		Arrays.fill(heights, Double.NEGATIVE_INFINITY);
	}

	void draw(Level level, SweepArea area) {
		Vec3 offset = area.center.reverse();
		var bounds = new AABB(area.center, area.center).inflate(radius, SweepArea.MAX_HEIGHT + .001, radius);
		for (var shape : level.getBlockCollisions(null, bounds)) {
			shape.forAllBoxes((x0, y0, z0, x1, y1, z1) -> {
				Vec3 nearest = new Vec3(Math.clamp(area.center.x, x0, x1), y1, Math.clamp(area.center.z, z0, z1));
				if (area.strength(nearest) > 0) {
					surface(new AABB(x0, y1, z0, x1, y1, z1).move(offset));
				}
			});
		}
		rim();
	}

	void trail(Level level, SweepArea area, SweepPath path, double phase) {
		Vec3 previous = null;
		for (int i = 0; i <= 32; i++) {
			double t = i / 32.;
			Vec3 point = SweepPath.floor(level, path.point(t));
			if (point == null || area.strength(point) == 0) {
				previous = null;
				continue;
			}
			Vec3 next = point.subtract(area.center).add(0, .021, 0);
			if (previous != null && Math.abs(previous.y - next.y) < .08) {
				Vec3 dir = path.tangent(t);
				double fade = phase < t ? 0 : Math.max(0, 1 - (phase - t) * 3);
				Vec3 side = new Vec3(-dir.z, 0, dir.x).scale(.022 + .065 * fade);
				int tint = (int) (105 + 145 * fade) << 24 | color;
				quad(previous.subtract(side), previous.add(side), next.add(side), next.subtract(side), tint);
			}
			previous = next;
		}
	}

	void surface(AABB face) {
		double y = face.maxY + .012;
		double nearX = Math.clamp(0., face.minX, face.maxX);
		if (Math.abs(nearX) >= radius) {
			return;
		}
		double extent = Math.sqrt(radius * radius - nearX * nearX);
		double minZ = Math.max(-extent, face.minZ);
		double maxZ = Math.min(extent, face.maxZ);
		if (minZ >= maxZ) {
			return;
		}
		for (int i = 0; i < SEGMENTS; i++) {
			double x = (RIM[i].x + RIM[i + 1].x) * radius * .5;
			double z = (RIM[i].z + RIM[i + 1].z) * radius * .5;
			if (x >= face.minX && x <= face.maxX && z >= face.minZ && z <= face.maxZ) {
				heights[i] = Math.max(heights[i], y);
			}
		}
		for (int i = 0; i < SEGMENTS / 2; i++) {
			double z0 = Math.max(minZ, RIM[i].z * radius);
			double z1 = Math.min(maxZ, RIM[i + 1].z * radius);
			if (z0 >= z1) {
				continue;
			}
			double width0 = Math.sqrt(Math.max(0, radius * radius - z0 * z0));
			double width1 = Math.sqrt(Math.max(0, radius * radius - z1 * z1));
			int fill = 0x0a000000 | color;
			vertex(Math.clamp(-width0, face.minX, face.maxX), y, z0, fill);
			vertex(Math.clamp(-width1, face.minX, face.maxX), y, z1, fill);
			vertex(Math.clamp(width1, face.minX, face.maxX), y, z1, fill);
			vertex(Math.clamp(width0, face.minX, face.maxX), y, z0, fill);
		}
	}

	void rim() {
		for (int i = 0; i < SEGMENTS; i++) {
			boolean supported = Double.isFinite(heights[i]);
			double y = supported ? heights[i] + .002 : .014;
			int tint = (supported ? 0xe0000000 : 0x58000000) | color;
			Vec3 left = RIM[i], right = RIM[i + 1];
			vertex(left.x * radius, y, left.z * radius, tint);
			vertex(left.x * (radius - .025), y, left.z * (radius - .025), tint);
			vertex(right.x * (radius - .025), y, right.z * (radius - .025), tint);
			vertex(right.x * radius, y, right.z * radius, tint);
		}
	}

	private void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int tint) {
		vertex(a.x, a.y, a.z, tint);
		vertex(b.x, b.y, b.z, tint);
		vertex(c.x, c.y, c.z, tint);
		vertex(d.x, d.y, d.z, tint);
	}

	private void vertex(double x, double y, double z, int tint) {
		vertices.addVertex(pose, (float) x, (float) y, (float) z).setColor(tint);
	}
}
