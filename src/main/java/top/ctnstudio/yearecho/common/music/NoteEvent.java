package top.ctnstudio.yearecho.common.music;


public class NoteEvent {
	private final long timestamp;
	private final int octave;
	private final int key; // 1-7
	private final boolean start;
	private final boolean shortBow;
	private final int instrumentOrdinal;

	public NoteEvent(long timestamp, int octave, int key, boolean start, int instrumentOrdinal) {
		this(timestamp, octave, key, start, instrumentOrdinal, false);
	}

	public NoteEvent(long timestamp, int octave, int key, boolean start, int instrumentOrdinal, boolean shortBow) {
		this.shortBow = shortBow;
		this.timestamp = timestamp;
		this.octave = octave;
		this.key = key;
		this.start = start;
		this.instrumentOrdinal = instrumentOrdinal;
	}

	public long getTimestamp() { return timestamp; }
	public int getOctave() { return octave; }
	public int getKey() { return key; }
	public boolean isShortBow() { return shortBow; }
	public boolean isStart() { return start; }
	public int getInstrumentOrdinal() { return instrumentOrdinal; }

}
