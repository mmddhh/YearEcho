package top.ctnstudio.yearecho.common.music;

import net.minecraft.network.chat.Component;

import java.util.Locale;

public enum InstrumentType {
	GUZHENG(0, new int[]{0, 2, 4, 5, 7, 9, 11}, 3, false),
	DIZI(1, new int[]{0, 2, 4, 5, 7, 9, 11}, 3, true),
	SUONA(3, new int[]{0, 2, 4, 5, 7, 9, 11}, 3, true),
	DALUO(4, new int[]{0, 0}, 1, false),
	NAOBO(5, new int[]{0, 0}, 1, false),
	ERHU(6, new int[]{0, 2, 4, 5, 7, 9, 11}, 3, true),
	XIAOLUO(7, new int[]{0, 0}, 1, false);

	private final int performanceId;
	private final int[] semitones;
	private final int octaves;
	private final boolean sustained;

	InstrumentType(int performanceId, int[] semitones, int octaves, boolean sustained) {
		this.performanceId = performanceId;
		this.semitones = semitones;
		this.octaves = octaves;
		this.sustained = sustained;
	}

	// These IDs are stored in sheet music and sent over the network. ID 2 was retired.
	public int performanceId() { return performanceId; }

	public static InstrumentType byPerformanceId(int id) {
		for (InstrumentType type : values()) {
			if (type.performanceId == id) return type;
		}
		return null;
	}

	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	public Component displayName() {
		return Component.translatable("item.yearecho." + id());
	}

	public boolean isKeyValid(int octave, int keyIndex) {
		return octave >= 0 && octave < octaves && keyIndex >= 0
				&& keyIndex < semitones.length && semitones[keyIndex] >= 0;
	}

	public int playbackOctave(int octave) {
		return octaves == 1 ? 0 : octave;
	}

	// Percussion uses two strikes. Keep rests and existing strike numbers intact.
	public int playbackKey(int key) {
		if (octaves != 1 || key <= 2) return key;
		return key <= 4 ? 1 : 2;
	}

	public int getOctaveCount() { return octaves; }
	public boolean isSustained() { return sustained; }
	public boolean holdsUntilNextNote() { return this == DIZI || this == SUONA; }

	public float volume(int keyIndex, boolean ensemble) {
		// Melodic samples have 1.19x gain baked in to avoid the client volume cap.
		if (octaves > 1) return ensemble ? 1.0F : 1.0F / 1.19F;
		float strike = keyIndex == 0 ? 0.55F : 1.0F;
		if (!ensemble) return strike;
		return strike * switch (this) {
			case DALUO -> 0.55F;
			case XIAOLUO -> 0.45F;
			case NAOBO -> 0.40F;
			default -> 1.0F;
		};
	}
}
