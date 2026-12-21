package top.ctnstudio.yearecho.util;

/**
 * 玩法逻辑用秒表示时间，只在与 Minecraft 交互时换算为游戏刻。
 */
public final class TimeUnits {
	public static final int TICKS_PER_SECOND = 20;

	private TimeUnits() {
	}

	public static int secondsToTicks(double seconds) {
		return Math.max(0, (int) Math.round(seconds * TICKS_PER_SECOND));
	}

	public static long secondsToTicksLong(double seconds) {
		return Math.max(0L, Math.round(seconds * TICKS_PER_SECOND));
	}

	public static double ticksToSeconds(long ticks) {
		return ticks / (double) TICKS_PER_SECOND;
	}
}
