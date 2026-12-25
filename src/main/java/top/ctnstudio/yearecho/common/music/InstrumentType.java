package top.ctnstudio.yearecho.common.music;

import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.util.Locale;
import java.util.function.Supplier;

public enum InstrumentType {
	GUZHENG(0, new int[]{0, 2, 4, 5, 7, 9, 11}, 3, false, () -> SoundEvents.NOTE_BLOCK_HARP.value()),
	DIZI(1, new int[]{0, 2, 4, 5, 7, 9, 11}, 3, true, () -> SoundEvents.NOTE_BLOCK_FLUTE.value()),
	SUONA(3, new int[]{0, 2, 4, 5, 7, 9, 11}, 2, true, () -> SoundEvents.NOTE_BLOCK_BIT.value()),
	DALUO(4, new int[]{0, 0}, 1, false, () -> SoundEvents.NOTE_BLOCK_BELL.value()),
	NAOBO(5, new int[]{0, 0}, 1, false, () -> SoundEvents.NOTE_BLOCK_HAT.value());

	private final int performanceId;
	private final int[] semitones;
	private final int octaves;
	private final boolean sustained;
	private final Supplier<SoundEvent> placeholder;

	InstrumentType(int performanceId, int[] semitones, int octaves, boolean sustained, Supplier<SoundEvent> placeholder) {
		this.performanceId = performanceId;
		this.semitones = semitones;
		this.octaves = octaves;
		this.sustained = sustained;
		this.placeholder = placeholder;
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

	public int getOctaveCount() { return octaves; }
	public boolean isSustained() { return sustained; }
	public SoundEvent placeholder() { return placeholder.get(); }

	public float pitch(int octave, int keyIndex) {
		if (octaves == 1) return 1.0F;
		int offset = semitones[keyIndex] + 12 * octave - (octaves == 3 ? 17 : 12);
		return (float) Math.pow(2, offset / 12.0);
	}

	public float volume(int keyIndex) {
		return octaves == 1 && keyIndex == 0 ? 0.55F : 1.0F;
	}
}
