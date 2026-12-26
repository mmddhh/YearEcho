package top.ctnstudio.yearecho.api.firework;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;

/** 烟花发射程序。引信和发射间隔以游戏刻为单位，发射序列只读。 */
public record FireworkProgram(int fuse, int interval, List<Shot> shots) {
	public static final int MAX_LENGTH = 2048;
	public static final int MAX_SHOTS = 8;
	public static final int DEFAULT_INTERVAL = 20;
	public static final int GOLD = 0xffc338;
	public static final int RED = 0xe52a24;

	/** 校验引信、间隔和发数并复制发射序列。 */
	public FireworkProgram(int fuse, int interval, List<Shot> shots) {
		this.fuse = check(fuse, 1, 200);
		this.interval = check(interval, 1, 40);
		check(shots.size(), 1, MAX_SHOTS);
		this.shots = List.copyOf(shots);
	}

	/** 解析完整的 v1 程序。输入为空、超长或字段无效时返回空值。 */
	public static @Nullable FireworkProgram decode(@Nullable String encoded) {
		if (encoded == null || encoded.length() > MAX_LENGTH || !encoded.startsWith("v1;")) {
			return null;
		}
		try {
			String[] fields = encoded.split(";", -1);
			if (fields.length < 4 || fields.length > MAX_SHOTS + 3) {
				return null;
			}
			List<Shot> shots = new ArrayList<>();
			for (int index = 3; index < fields.length; index++) {
				shots.add(Shot.decode(fields[index]));
			}
			return new FireworkProgram(number(fields[1]), number(fields[2]), shots);
		} catch (IllegalArgumentException invalid) {
			return null;
		}
	}

	private static int number(String text) {
		return Integer.parseInt(text);
	}

	private static int check(int value, int min, int max) {
		if (value < min || value > max) {
			throw new IllegalArgumentException("Firework value out of range");
		}
		return value;
	}

	/** 按从零开始的非负发射序号循环选取单发配置。 */
	public Shot shot(int index) {
		return shots.get(index % shots.size());
	}

	/** 将程序编码为物品数据与网络传输共用的 v1 文本。 */
	public String encode() {
		StringJoiner result = new StringJoiner(";");
		result.add("v1").add(Integer.toString(fuse)).add(Integer.toString(interval));
		for (Shot shot : shots) {
			result.add(shot.encode());
		}
		return result.toString();
	}

	/** 决定单发效果的触发时机。 */
	public enum Trigger {TIMER, APEX, IMPACT}

	/** 决定触发后执行的绽放动作。 */
	public enum Action {BLOOM, SPLIT, ECHO}

	/** 指定烟花粒子的空间分布。 */
	public enum Shape {
		SMALL_BALL, LARGE_BALL, STAR, CREEPER, BURST, PEONY, CHRYSANTHEMUM, WILLOW, GOLD_WILLOW,
		CROWN, PALM, BOUQUET, RING, STAR_RAIN, WATERFALL, DOUBLE_PEONY, PISTIL, COLOR_PEONY,
		GLITTER_WILLOW, CRACKLE, THOUSAND, FLOWER, CROSS, SATURN, HEART, SMILE, CUSTOM
	}

	/** 单发参数。颜色使用 RGB，渐变色为 -1 时禁用渐变，持续时间以游戏刻为单位。 */
	public record Shot(Shape shape, int primary, int secondary, int fade, boolean trail, boolean flicker,
	                   int flight, int speed, int size, int density, int duration, Trigger trigger, Action action,
	                   long pattern) {
		/** 检查颜色、飞行等级及效果参数的允许范围。 */
		public Shot {
			check(primary, 0, 0xffffff);
			check(secondary, 0, 0xffffff);
			check(fade, -1, 0xffffff);
			check(flight, 1, 3);
			check(speed, 2, 40);
			check(size, 2, 40);
			check(density, 12, 240);
			check(duration, 8, 80);
		}

		/** 创建节庆预设的单发参数。 */
		public static Shot festival() {
			return new Shot(Shape.LARGE_BALL, RED, GOLD, GOLD, true, false, 2, 10, 10, 96, 40,
					Trigger.TIMER, Action.BLOOM, 0x3c427e5a5a7e423cL);
		}

		/** 解析一条单发记录，字段无效时抛出 IllegalArgumentException。 */
		public static Shot decode(String text) {
			String[] fields = text.split(",", -1);
			if (fields.length != 14) {
				throw new IllegalArgumentException("Incomplete firework shot");
			}
			return new Shot(Shape.valueOf(fields[0]), number(fields[1]), number(fields[2]), number(fields[3]),
					check(number(fields[4]), 0, 1) == 1, check(number(fields[5]), 0, 1) == 1,
					number(fields[6]), number(fields[7]), number(fields[8]), number(fields[9]), number(fields[10]),
					Trigger.valueOf(fields[11]), Action.valueOf(fields[12]), Long.parseUnsignedLong(fields[13], 16));
		}

		/** 判断当前造型和参数能否使用原版绽放效果。 */
		public boolean usesVanillaBloom() {
			return switch (shape) {
				case SMALL_BALL, LARGE_BALL, STAR, CREEPER, BURST ->
						size == 10 && density == 96 && duration == 40 && action == Action.BLOOM;
				default -> false;
			};
		}

		/** 将单发配置编码为逗号分隔的记录。 */
		public String encode() {
			return shape.name() + "," + primary + "," + secondary + "," + fade + "," + (trail ? 1 : 0) + ","
					+ (flicker ? 1 : 0) + "," + flight + "," + speed + "," + size + "," + density + "," + duration
					+ "," + trigger.name() + "," + action.name() + "," + Long.toHexString(pattern);
		}
	}
}
