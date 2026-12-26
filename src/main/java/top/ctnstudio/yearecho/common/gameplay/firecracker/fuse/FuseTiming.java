package top.ctnstudio.yearecho.common.gameplay.firecracker.fuse;

import top.ctnstudio.yearecho.util.TimeUnits;

/** 所有物品引信使用主世界的绝对游戏刻。 */
public class FuseTiming {
	public static final double STANDARD_SECONDS = 5.0;
	public static final double MATCH_SECONDS = 1.0;
	public static final double BLAST_SECONDS = 0.05;
	public static final int BLAST_TICKS = TimeUnits.secondsToTicks(BLAST_SECONDS);

	public static int remaining(long deadline, long now, int duration) {
		if (deadline <= now) {
			return 0;
		}

		long ticks = deadline - now;
		return ticks < 0 ? duration : (int) Math.min(duration, ticks);
	}

	public static long deadline(long now, int duration, int remaining) {
		return now + Math.max(0, Math.min(duration, remaining));
	}

	public static boolean needsShorterFuse(long deadline, long now) {
		return deadline > now + BLAST_TICKS;
	}
}
