package top.ctnstudio.yearecho.network.clientbound;

public enum BlastProfile {
	DEFAULT(3, .42, .42),
	STRING(3, .43, .43),
	SNAP(3, .43, .46),
	MATCH(3.4, .48, .55),
	STANDARD(3.75, .55, .66),
	LARGE(3.75, 1.10, 1.32);

	public final double radius, speed, grainSpeed;

	BlastProfile(double radius, double speed, double grainSpeed) {
		this.radius = radius;
		this.speed = speed;
		this.grainSpeed = grainSpeed;
	}

	public static BlastProfile forStyle(FirecrackerBurstPayload.Style style) {
		return switch (style) {
			case STRING_POP, STRING_FINALE -> STRING;
			case SNAP -> SNAP;
			case MATCH -> MATCH;
			case STANDARD, INSTANT, WATER, FIREWORK -> STANDARD;
			case LARGE -> LARGE;
			default -> DEFAULT;
		};
	}
}
