package top.ctnstudio.yearecho.client.render.granular;

public class GrainSimulationChecks {
	public static void run() {
		var detail = new GrainDetail();
		for (int frame = 0; frame < 8; frame++) {
			detail.observe(true, 0.03F);
		}
		check(detail.range(true, 24) == 10, "Slow frames");
		check(detail.range(false, 24) == 24, "Manual range");
		for (int frame = 0; frame < 90; frame++) {
			detail.observe(true, 0.016F);
		}
		check(detail.range(true, 24) == 12, "Fast frames");
		check(detail.range(true, 6) == 6, "Configured range cap");
		long bytes = 32768L + 1024L * GrainLayout.STATE_BYTES;
		check(GrainLayout.hardwareLimit(bytes) == 1024, "Reserved storage");
		check(GrainLayout.pageLimit(bytes, 1024) == bytes / GrainLayout.STATE_BYTES / GrainLayout.PAGE,
				"Page count exceeds buffer capacity");
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
