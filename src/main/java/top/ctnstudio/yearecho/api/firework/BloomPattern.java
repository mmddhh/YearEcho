package top.ctnstudio.yearecho.api.firework;

import net.minecraft.world.phys.Vec3;
import top.ctnstudio.yearecho.api.firework.FireworkProgram.Shape;
import top.ctnstudio.yearecho.api.firework.FireworkProgram.Shot;

/** 工作台预览与世界特效共享的烟花图案采样。age 为从 0 到 1 的生命周期进度。 */
public class BloomPattern {
	private static final double TAU = Math.PI * 2.0;

	private static final int[] FACE_WIDTH = {0, 1, 1, 3, 3, 1, 1, 2, 2, 1, 1, 0};
	private static final int[] FACE_HEIGHT = {1, 1, 3, 3, 1, 1, 0, 0, -3, -3, -2, -2};

	/** 返回当前图案可采样的点数。 */
	public static int pointCount(Shot shot) {
		if (!shot.usesVanillaBloom()) {
			return shot.density();
		}
		return switch (shot.shape()) {
			case SMALL_BALL -> 98;
			case LARGE_BALL -> 386;
			case STAR -> 121;
			case CREEPER -> 265;
			case BURST -> 70;
			default -> shot.density();
		};
	}

	/** 按粒子索引和进度计算相对绽放中心的位移。 */
	public static Vec3 point(Shot shot, int index, double age) {
		double fraction = (index + 0.5) / shot.density();
		double angle = fraction * TAU;
		double spread = 1.0 - Math.pow(1.0 - age, 3);
		Vec3 sphere = sphere(index, shot.density());
		Vec3 ring = new Vec3(Math.cos(angle), Math.sin(angle), 0);
		double gravity = 0.18;
		Vec3 ray = sphere;
		switch (shot.shape()) {
			case SMALL_BALL, LARGE_BALL -> {
				int radius = shot.shape() == Shape.SMALL_BALL ? 2 : 4;
				ray = shell(index, pointCount(shot), radius).scale(radius * 0.25);
			}
			case STAR, CREEPER -> ray = outline(index, pointCount(shot), shot.shape() == Shape.STAR);
			case BURST ->
					ray = new Vec3(noise(index * 3) * 0.55, 0.5 + noise(index * 3 + 1) * 0.5, noise(index * 3 + 2) * 0.55);
			case PEONY -> ray = sphere.scale(0.82 + 0.18 * Math.cos(index * 7.1));
			case CHRYSANTHEMUM -> ray = sphere(index / 3, (shot.density() + 2) / 3).scale(1 - index % 3 * 0.09);
			case WILLOW, GOLD_WILLOW, GLITTER_WILLOW, CROWN -> {
				gravity = shot.shape() == Shape.CROWN ? 0.85 : 1.6;
				ray = new Vec3(sphere.x, 0.3 + Math.abs(sphere.y) * 0.7, sphere.z);
				if (shot.shape() == Shape.GOLD_WILLOW) {
					ray = ray.scale(1.25);
				}
			}
			case PALM -> {
				double leaf = TAU * (index % 9) / 9;
				ray = new Vec3(Math.cos(leaf) * fraction, 0.4 + Math.sin(fraction * 2.5), Math.sin(leaf) * fraction);
				gravity = 0.75;
			}
			case BOUQUET -> ray = new Vec3(sphere.x * 0.55, 0.6 + Math.abs(sphere.y), sphere.z * 0.55);
			case RING -> ray = ring;
			case STAR_RAIN -> {
				ray = new Vec3(sphere.x, sphere.y * 0.3, sphere.z);
				gravity = 0.9 + (index % 7) * 0.16;
			}
			case WATERFALL -> {
				ray = new Vec3(2 * fraction - 1, 0.2 * sphere.y, sphere.z * 0.07);
				gravity = 1.2 + 0.75 * Math.abs(sphere.z);
			}
			case DOUBLE_PEONY -> ray = sphere.scale(index % 2 == 0 ? 1 : 0.52);
			case PISTIL -> ray = sphere.scale(index % 3 == 0 ? 0.3 : 1.1);
			case COLOR_PEONY -> ray = sphere.scale(0.9 + 0.12 * Math.sin(4 * angle));
			case CRACKLE, THOUSAND, FLOWER, CROSS -> {
				int clusters = shot.shape() == Shape.THOUSAND ? 18 : shot.shape() == Shape.FLOWER ? 6 : 12;
				Vec3 branch = shot.shape() == Shape.CROSS ? cross(index / clusters) : sphere;
				double bloom = Math.max(0, age - 0.45) * (shot.shape() == Shape.CRACKLE ? 0.35 : 0.8);
				ray = sphere(index % clusters, clusters).scale(0.8).add(branch.scale(bloom));
			}
			case SATURN ->
					ray = index % 2 == 0 ? sphere.scale(0.55) : new Vec3(ring.x * 1.3, ring.x * 0.28 + ring.y * 0.25, ring.y);
			case HEART -> ray = new Vec3(Math.pow(Math.sin(angle), 3),
					(13 * Math.cos(angle) - 5 * Math.cos(2 * angle) - 2 * Math.cos(3 * angle) - Math.cos(4 * angle)) / 16, 0);
			case SMILE -> ray = index % 4 < 2 ? ring : index % 4 == 2 ? new Vec3((index % 8 < 4 ? -0.36 : 0.36), 0.3, 0)
					: new Vec3(ring.x * 0.63, -0.1 - Math.abs(ring.y) * 0.5, 0);
			case CUSTOM -> ray = glyph(shot.pattern(), index);
		}
		if (shot.usesVanillaBloom()) {
			double ticks = age * 54;
			double travel = (1 - Math.pow(0.91, ticks)) / 0.09;
			return ray.scale(travel * 0.5).add(0, -0.004 * (ticks - 0.91 * travel) / 0.09, 0);
		}
		if (shot.action() == FireworkProgram.Action.SPLIT) {
			ray = ray.scale(0.55).add(cross(index).scale(0.62));
		}
		if (shot.action() == FireworkProgram.Action.ECHO && index % 2 == 1) {
			spread = Math.max(0, (age - 0.35) / 0.65);
		}
		return ray.scale(spread * shot.size() * 0.6).add(0, -gravity * age * age * shot.size() * 0.6, 0);
	}

	/** 按粒子索引和渐变进度返回 RGB 颜色。 */
	public static int color(Shot shot, int index, double age) {
		int base = index % 2 == 0 ? shot.primary() : shot.secondary();
		if (shot.shape() == Shape.GOLD_WILLOW || shot.shape() == Shape.CROWN) {
			base = index % 2 == 0 ? FireworkProgram.GOLD : base;
		}
		int end = shot.fade() < 0 ? base : shot.fade();
		if (shot.shape() == Shape.COLOR_PEONY) {
			base = shot.primary();
			end = shot.secondary();
		}
		double blend = Math.min(1.0, Math.max(0, (age - 0.35) / 0.5));
		int color = 0;
		for (int shift = 0; shift <= 16; shift += 8) {
			color |= (int) (((base >> shift) & 255) * (1 - blend) + ((end >> shift) & 255) * blend) << shift;
		}
		return color;
	}

	/** 判断该点是否应在当前回声或闪烁阶段显示。 */
	public static boolean visible(Shot shot, int index, double age) {
		if (shot.action() == FireworkProgram.Action.ECHO && index % 2 == 1 && age < 0.35) {
			return false;
		}
		return !(shot.flicker() || shot.shape() == Shape.GLITTER_WILLOW) || age < 0.4 || (index + (int) (age * 24)) % 3 != 0;
	}

	private static Vec3 sphere(int index, int count) {
		double height = 1.0 - (index * 2 + 1.0) / count;
		double radius = Math.sqrt(Math.max(0, 1 - height * height));
		double angle = index * 2.399963229728653;
		return new Vec3(Math.cos(angle) * radius, height, Math.sin(angle) * radius);
	}

	private static Vec3 cross(int index) {
		return switch (index % 4) {
			case 0 -> new Vec3(1, 0, 0);
			case 1 -> new Vec3(-1, 0, 0);
			case 2 -> new Vec3(0, 1, 0);
			default -> new Vec3(0, -1, 0);
		};
	}

	private static double noise(int seed) {
		int bits = (seed + 17) * 0x9e3779b9;
		bits = (bits ^ (bits >>> 16)) * 0x85ebca6b;
		return (bits ^ (bits >>> 13)) / 2147483648.0;
	}

	private static Vec3 shell(int index, int count, int radius) {
		int width = 2 * radius + 1;
		int caps = 2 * width * width;
		int cell = (int) ((index + 0.5) * (24 * radius * radius + 2) / count);
		int side = (cell & 1) == 0 ? radius : -radius;
		int pair = cell / 2;
		Vec3 point;
		if (cell < caps) {
			point = new Vec3(pair % width - radius, side, pair / width - radius);
		} else {
			int stripe = (pair - width * width) % (4 * radius);
			int row = (pair - width * width) / (4 * radius) + 1 - radius;
			point = stripe < width ? new Vec3(side, row, stripe - radius) : new Vec3(stripe - width + 1 - radius, row, side);
		}
		return point.add(noise(index * 3) * 0.3, noise(index * 3 + 1) * 0.3, noise(index * 3 + 2) * 0.3).normalize();
	}

	private static Vec3 outline(int index, int count, boolean star) {
		if (index == 0) {
			return vertex(0, star);
		}
		int planes = count < 48 ? 1 : 3;
		int plane = (index - 1) % planes;
		int segments = star ? 5 : FACE_WIDTH.length - 1;
		int samples = (count - 2 - plane) / planes + 1;
		double cursor = ((index - 1) / planes + 1.0) * 2 * segments / samples;
		boolean mirrored = cursor > segments;
		if (mirrored) {
			cursor = 2 * segments - cursor;
		}
		int start = Math.min(segments - 1, (int) cursor);
		Vec3 point = vertex(start, star).lerp(vertex(start + 1, star), cursor - start);
		double angle = (plane - planes / 2) * Math.PI * (star ? 0.34 : 0.034);
		double horizontal = mirrored ? -point.x : point.x;
		return new Vec3(horizontal * Math.cos(angle), point.y, horizontal * Math.sin(angle));
	}

	private static Vec3 vertex(int index, boolean star) {
		if (!star) {
			return new Vec3(FACE_WIDTH[index] / 5.0, FACE_HEIGHT[index] / 5.0, 0);
		}
		double angle = index * Math.PI / 5.0;
		return new Vec3(Math.sin(angle), Math.cos(angle), 0).scale(index % 2 == 0 ? 1 : 0.40);
	}

	private static Vec3 glyph(long pattern, int index) {
		if (pattern == 0) {
			return Vec3.ZERO;
		}
		int skip = index % Long.bitCount(pattern);
		for (int bit = 0; bit < skip; bit++) {
			pattern &= pattern - 1;
		}
		int cell = Long.numberOfTrailingZeros(pattern);
		return new Vec3((cell % 8 - 3.5) / 3.5, (3.5 - cell / 8) / 3.5, 0);
	}
}
