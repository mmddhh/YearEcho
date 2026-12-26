package top.ctnstudio.yearecho.common.music;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;

public class MusicSequence {
	private static final int SHORT_BOW = 1 << 30; // Above the 600,000 ms timestamp range.
	private final List<NoteEvent> events = new ArrayList<>();
	private long totalDurationMillis = 0;
	private int instrumentOrdinal = 0;
	private boolean explicitRests;

	public void addEvent(NoteEvent event) {
		events.add(event);
		if (event.getTimestamp() > totalDurationMillis) {
			totalDurationMillis = event.getTimestamp();
		}
	}

	public List<NoteEvent> getEvents() { return events; }
	public long getTotalDurationMillis() { return totalDurationMillis; }
	public int getInstrumentOrdinal() { return instrumentOrdinal; }
	public void setInstrumentOrdinal(int ordinal) { this.instrumentOrdinal = ordinal; }

	public boolean hasExplicitRests() { return explicitRests; }
	public void setExplicitRests(boolean value) { explicitRests = value; }

	public int getTotalDurationTicks() {
		return (int) (totalDurationMillis / 50);
	}

	public int getNoteCount() {
		return (int) events.stream().filter(event -> event.isStart() && event.getKey() != 0).count();
	}

	public CompoundTag writeToNBT() {
		CompoundTag root = new CompoundTag();
		// Six low bits hold the octave, key (zero is a rest) and press/release flag.
		int[] packed = new int[events.size()];
		for (int i = 0; i < packed.length; i++) {
			NoteEvent event = events.get(i);
			packed[i] = (event.isShortBow() ? SHORT_BOW : 0) | (int) event.getTimestamp() << 6 | event.getOctave() << 4
					| event.getKey() << 1 | (event.isStart() ? 1 : 0);
		}
		root.putIntArray("events", packed);
		root.putInt("instrument", instrumentOrdinal);
		if (explicitRests) root.putBoolean("explicit_rests", true);
		return root;
	}

	public static MusicSequence fromNBT(CompoundTag tag) {
		if (tag == null || !tag.contains("events", Tag.TAG_INT_ARRAY)) return null;
		int[] packed = tag.getIntArray("events");
		if (packed.length > 2048) return null;
		MusicSequence seq = new MusicSequence();
		seq.instrumentOrdinal = tag.getInt("instrument");
		InstrumentType type = InstrumentType.byPerformanceId(seq.instrumentOrdinal);
		if (type == null) return null;
		seq.explicitRests = tag.getBoolean("explicit_rests");
		for (int event : packed) {
			boolean shortBow = (event & SHORT_BOW) != 0;
			if (shortBow && type != InstrumentType.ERHU) return null;
			int time = (event & ~SHORT_BOW) >>> 6;
			int octave = event >>> 4 & 3;
			int key = event >>> 1 & 7;
			if (time < seq.totalDurationMillis || time > 600_000 || octave >= type.getOctaveCount()) return null;
			if (key == 0 ? !seq.explicitRests : !type.isKeyValid(octave, key - 1)) return null;
			seq.addEvent(new NoteEvent(time, octave, key, (event & 1) != 0, seq.instrumentOrdinal, shortBow));
		}
		return seq;
	}
}
