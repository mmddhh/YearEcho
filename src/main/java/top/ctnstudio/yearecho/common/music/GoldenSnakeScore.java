package top.ctnstudio.yearecho.common.music;

import java.util.List;

/** Eight-part reduction of the supplied Jianpu, pp. 21–30. Music: Nie Er. Orchestration: Li Heng. */
public final class GoldenSnakeScore {
	// Each row is one 2/4 bar. Columns: flute, suona, erhu, plucked strings, bass, large gong, small gong, cymbals.
	// Each token divides a bar evenly. 1–7 are scale degrees, a–g lower, A–G upper, 0 rests, - extends.
	private static final String BARS = """
			1   0        0        0        0        0     22   0      22
			2   0        0        0        0        0     22   0      22
			3   0        0        0        0        0     2020 0      2202
			4   00f1     00f1     00f1     00f1     00f1  2000 0      2000
			5   561-     561-     561-     565-     561-  0    0      0
			6   5643     5643     5643     5643     52    0    0      0
			7   2-25     2-25     2-25     2-25     52    0    0      0
			8   5243     5243     5243     5243     12    0    0      0
			9   2-124-4- 2-124-4- 2-124-4- 2-124-4- 54    0    0      0
			10  f124     f124     f124     f124     2-21  0    0      0
			11  21f15--- 2f5-     2f5-     2f5-     765-  0    0      0
			12  665-     665-     665-     665-     665-  0    0      0
			13  0        0        0        0        0     2022 0      2-112-2-
			14  0        0        0        0        0     0020 0200   11112---
			15  5544     0        0        e212     24    0    1111   0
			16  5522     0        0        e212     62    0    1111   0
			17  2544     0        0        f212     26    0    1111   0
			18  f12-     0        0        f212     42    0    1111   0
			19  4224     0        2        6666     62    0    1111   0
			20  5-56     0        -        2222     52    0    1111   0
			21  A-6A     0        5        3333     15    0    1111   0
			22  A65-     0        -        1111     15    0    1111   0
			23  5654     0        2        5555     25    0    1111   0
			24  2-25     0        -        gggg     25    0    1111   0
			25  5243     0        4        222g     25    0    1111   0
			26  2-124-4- 0        -        6666     62    0    1111   0
			27  f124     0        21f1     2121     22    0    1111   0
			28  21f15--- 0        2f5-     f15-     615-  0    1111   0
			29  665-     0        665-     665-     665-  0    1110   0
			30  0        5--65-6- 0        0        0     0    0      0
			31  0        545-     0        0        0     0    0      0
			32  ABAB     0        1212     5555     1515  2000 0202   2--11212
			33  56A-     0        561-     555-     321-  2020 0200   2220
			34  0        5656     0        0        0     0    0      0
			35  0        A65-     0        0        0     0    0      0
			36  ABAB     0        1212     5555     1515  2000 0202   2--11212
			37  56A-     0        561-     555-     321-  2020 0200   2220
			38  0        5654     0        0        0     0    0      0
			39  00AB     5-00     0012     0012     0054  0020 0002   0022
			40  56A-     0        561-     561-     321-  0020 0200   1220
			41  0        565-     0        0        0     0    0      0
			42  ABA-     0        121-     121-     321-  2020 0200   2220
			43  0        565-     0        0        0     0    0      0
			44  ABA-     0        121-     121-     321-  2020 0200   2220
			45  5511     0        1        5511     51    0    0      0
			46  5511     0        -        5511     51    0    0      0
			47  5515     5515     5515     1155     51    0    0      0
			48  1515     1515     1515     1155     51    0    0      0
			49  AA       AA       55       55       15    0    0      22
			50  AA       AA       55       55       15    0    0      22
			51  A000     5000     5000     5000     1000  2000 0002   2-112-2-
			52  0        0        0        0        0     2020 0200   11112---
			53  5544     2222     5544     55554444 5522  0    1111   11
			54  5522     2222     5522     55552222 1122  0    1111   11
			55  2544     2211     2544     22554444 5522  0    1111   11
			56  f122     2222     f122     ff112222 1122  0    1111   11
			57  4224     4224     4224     44222244 2266  0    1111   11
			58  5556     5-56     5556     55555566 5522  0    1111   11
			59  AA6A     A-6A     AA6A     1111     1155  0    1111   11
			60  A655     A65-     A655     3311     3311  0    1111   11
			61  5654     5654     5654     5522     5522  0    1111   11
			62  2225     2-25     2225     gg55     7755  0    1111   11
			63  5243     5243     5243     22gg     2277  0    1111   11
			64  2-124-4- 2-124-4- 2-124-4- 5522     5522  0    1111   11
			65  f124     f124     f124     4422     4422  0    1111   11
			66  21f15--- 2f5-     2f5-     2f5-     245-  0    1111   11
			67  665-     665-     665-     665-     665-  0    2220   2220
			68  0        0        0        0        0     2022 0      2-112-2-
			69  0        0        0        0        0     0020 0200   11112---
			70  465-     465-     465-     465-     265-  0    2220   0020
			71  -        -        -        -        -     0    2      2
			72  6650     6650     6650     6650     6650  2020 0200   2220
			""";

	private static final List<String[]> MEASURES = BARS.lines().map(line -> line.strip().split("\\s+")).toList();

	public static EnsembleScore create() {
		return new EnsembleScore(132, 2, true, List.of(
				part(1, "笛子", InstrumentType.DIZI), part(2, "唢呐", InstrumentType.SUONA),
				part(3, "二胡", InstrumentType.ERHU), part(4, "弹拨", InstrumentType.GUZHENG),
				part(5, "低音", InstrumentType.GUZHENG), part(6, "大锣", InstrumentType.DALUO),
				part(7, "小锣", InstrumentType.XIAOLUO), part(8, "对镲", InstrumentType.NAOBO)));
	}

	private static EnsembleScore.Track part(int column, String name, InstrumentType instrument) {
		StringBuilder grid = new StringBuilder();
		// First ending: 66–69. Return to bar 15, then take 70–72 on the second pass.
		appendBars(grid, column, 1, 69);
		appendBars(grid, column, 15, 65);
		appendBars(grid, column, 70, 72);
		MusicSequence sequence = new MusicSequence();
		int id = instrument.performanceId();
		sequence.setInstrumentOrdinal(id);
		sequence.setExplicitRests(true);
		for (int start = 0; start < grid.length();) {
			char symbol = grid.charAt(start);
			int end = start + 1;
			while (end < grid.length() && grid.charAt(end) == '-') end++;
			int octave = column == 5 || instrument.getOctaveCount() == 1 ? 0 : 1;
			int key = Character.digit(symbol, 10);
			if (Character.isLetter(symbol)) {
				octave = Character.isUpperCase(symbol) ? 2 : 0;
				key = Character.toLowerCase(symbol) - 'a' + 1;
			}
			if (key != 0 && !instrument.isKeyValid(octave, key - 1)) throw new IllegalStateException(name + ": " + symbol);
			boolean shortBow = instrument == InstrumentType.ERHU && key != 0 && end - start <= 2;
			sequence.addEvent(new NoteEvent(start * 125L, octave, key, true, id, shortBow));
			sequence.addEvent(new NoteEvent(end * 125L, octave, key, false, id));
			start = end;
		}
		return new EnsembleScore.Track(name, 0, sequence);
	}

	private static void appendBars(StringBuilder grid, int column, int first, int last) {
		for (int bar = first; bar <= last; bar++) {
			String[] row = MEASURES.get(bar - 1);
			if (row.length != 9 || Integer.parseInt(row[0]) != bar || 8 % row[column].length() != 0) {
				throw new IllegalStateException("Invalid score at bar " + bar);
			}
			String pattern = row[column];
			String extension = "-".repeat(8 / pattern.length() - 1);
			for (char symbol : pattern.toCharArray()) grid.append(symbol).append(extension);
		}
	}

	private GoldenSnakeScore() {}
}
