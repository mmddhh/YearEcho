package top.ctnstudio.yearecho.client.render.granular;


class GrainLayout {
	static final int STRIDE = 36;
	static final int PAGE = 128;
	static final int STATE_BYTES = 112;
	static final int MAX_GROUPS = 60000;
	static final double STEP = 1.0 / 120.0;

	static int hardwareLimit(long blockLimit) {
		return (int) Math.min(4_194_304, (blockLimit - 32768) / STATE_BYTES);
	}

	static int pageLimit(long blockLimit, int capacity) {
		return (int) Math.min(blockLimit / STATE_BYTES / PAGE, (capacity + PAGE - 1) / PAGE + MAX_GROUPS);
	}
}
