package top.ctnstudio.yearecho.common.music;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;

public record EnsembleScore(int bpm, int beatsPerBar, boolean gMajor, List<Track> tracks) {
	public static final int MAX_TRACKS = 8;

	public EnsembleScore(int bpm, int beatsPerBar, List<Track> tracks) {
		this(bpm, beatsPerBar, false, tracks);
	}
	public static final int MAX_OFFSET = 128;
	public static final long MAX_TIME = 600_000;
	public record Track(String title, int offset, MusicSequence sequence) {
		public InstrumentType instrument() {
			return InstrumentType.byPerformanceId(sequence.getInstrumentOrdinal());
		}
	}

	public long time(Track track, long sourceMillis) {
		// The single-score editor has a fixed 500 ms quarter note.
		return Math.round((track.offset() + sourceMillis / 500.0) * 60_000.0 / bpm);
	}

	public CompoundTag write() {
		CompoundTag tag = new CompoundTag();
		tag.putInt("bpm", bpm);
		tag.putInt("meter", beatsPerBar);
		if (gMajor) tag.putBoolean("g_major", true);
		ListTag parts = new ListTag();
		for (Track track : tracks) {
			CompoundTag part = new CompoundTag();
			part.putString("title", track.title());
			part.putInt("offset", track.offset());
			part.put("score", track.sequence().writeToNBT());
			parts.add(part);
		}
		tag.put("tracks", parts);
		return tag;
	}

	public static EnsembleScore read(CompoundTag tag) {
		if (tag == null) return new EnsembleScore(120, 4, List.of());
		int bpm = tag.getInt("bpm");
		int meter = tag.getInt("meter");
		var parts = tag.getList("tracks", Tag.TAG_COMPOUND);
		if (bpm < 40 || bpm > 240 || (meter != 2 && meter != 3 && meter != 4) || parts.size() > MAX_TRACKS) return null;
		List<Track> tracks = new ArrayList<>();
		for (int i = 0; i < parts.size(); i++) {
			CompoundTag part = parts.getCompound(i);
			int offset = part.getInt("offset");
			String title = part.getString("title");
			if (offset < 0 || offset > MAX_OFFSET || title.length() > 80) return null;
			var score = MusicSequence.fromNBT(part.getCompound("score"));
			if (!validSequence(score) || (offset + score.getTotalDurationMillis() / 500.0) * 60_000.0 / bpm > MAX_TIME) return null;
			tracks.add(new Track(title, offset, score));
		}
		return new EnsembleScore(bpm, meter, tag.getBoolean("g_major"), List.copyOf(tracks));
	}

	public static boolean validSequence(MusicSequence sequence) {
		if (sequence == null || !sequence.hasExplicitRests() || sequence.getEvents().size() > 2048
				|| sequence.getNoteCount() == 0) return false;
		int id = sequence.getInstrumentOrdinal();
		InstrumentType type = InstrumentType.byPerformanceId(id);
		if (type == null) return false;
		long previous = 0;
		for (NoteEvent event : sequence.getEvents()) {
			if (event.getInstrumentOrdinal() != id || event.getTimestamp() < previous || event.getTimestamp() > MAX_TIME
					|| event.getOctave() < 0 || event.getOctave() >= type.getOctaveCount()
					|| (event.getKey() != 0 && !type.isKeyValid(event.getOctave(), event.getKey() - 1))) return false;
			previous = event.getTimestamp();
		}
		return previous == sequence.getTotalDurationMillis();
	}
}
