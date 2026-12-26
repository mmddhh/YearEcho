package top.ctnstudio.yearecho.client.instrument;

import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.music.InstrumentType;
import top.ctnstudio.yearecho.common.item.instrument.SheetMusicItem;
import top.ctnstudio.yearecho.common.music.MusicSequence;
import top.ctnstudio.yearecho.common.music.NoteEvent;
import top.ctnstudio.yearecho.network.instrument.ModNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

public final class SheetMusicEditorScreen extends Screen {
	private static final ResourceLocation PANEL = ResourceLocation.fromNamespaceAndPath(
			YearEcho.MOD_ID, "textures/gui/sheet_music_editor.png");
	private static final int WIDTH = 296;
	private static final int HEIGHT = 184;
	private static final int PER_PAGE = 30;
	private static final int BEAT = 500;
	private static final int MAX_TIME = 600_000;
	private static final int MAX_NOTES = ModNetwork.MAX_EVENTS / 2;
	private static final int GOLD = 0xFFFFDD9C;
	private static final int MUTED = 0xFFE7B78D;

	private record Symbol(long start, long duration, int octave, int key, boolean shortBow) {
		Symbol(long start, long duration, int octave, int key) {
			this(start, duration, octave, key, false);
		}
		long end() { return start + duration; }
		Symbol shift(long delta) { return new Symbol(start + delta, duration, octave, key, shortBow); }
	}

	private final InteractionHand hand;
	private final int slot;
	private final ItemStack openedStack;
	private final List<Symbol> symbols = new ArrayList<>();
	private InstrumentType instrument;
	private int selection;
	private int page;
	private int octave;
	private long length = BEAT;
	private boolean insert;
	private boolean dirty;
	private final boolean readOnly;
	private final Screen parent;
	private final java.util.function.Predicate<MusicSequence> trackSave;

	private Component status = Component.empty();
	private final UUID previewVoice = UUID.randomUUID();
	private MusicSequence preview;
	private int previewIndex;
	private long previewStart;
	private int left;
	private int top;

	private SheetMusicEditorScreen(InteractionHand hand, int slot, ItemStack stack) {
		this(hand, slot, stack, SheetMusicItem.read(stack), null, null);
	}

	private SheetMusicEditorScreen(InteractionHand hand, int slot, ItemStack stack,
								   MusicSequence sequence, Screen parent, java.util.function.Predicate<MusicSequence> trackSave) {
		super(text("title"));
		this.hand = hand;
		this.parent = parent;
		this.trackSave = trackSave;
		this.slot = slot;
		this.openedStack = stack;
		readOnly = trackSave == null && !SheetMusicItem.canRecord(stack);

		instrument = sequence == null ? InstrumentType.GUZHENG
				: InstrumentType.byPerformanceId(sequence.getInstrumentOrdinal());
		if (instrument == null) instrument = InstrumentType.GUZHENG;
		octave = Math.min(1, instrument.getOctaveCount() - 1);
		if (sequence != null) load(sequence);
		select(0);
	}

	public static void openTrack(Screen parent, MusicSequence sequence, java.util.function.Predicate<MusicSequence> save) {
		Minecraft.getInstance().setScreen(new SheetMusicEditorScreen(null, -1, ItemStack.EMPTY, sequence, parent, save));
	}

	@Override public void onClose() {
		minecraft.setScreen(parent);
	}

	public static void open(InteractionHand hand) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && !ClientEventHandler.isPerforming()) {
			mc.setScreen(new SheetMusicEditorScreen(hand, mc.player.getInventory().selected,
					mc.player.getItemInHand(hand)));
		}
	}

	// Pair recorded note starts and releases by pitch, preserving simultaneous notes and timing.
	private void load(MusicSequence sequence) {
		boolean explicitRests = sequence.hasExplicitRests();
		Map<Integer, ArrayDeque<NoteEvent>> active = new HashMap<>();
		List<Symbol> notes = new ArrayList<>();
		for (NoteEvent event : sequence.getEvents()) {
			int pitch = event.getOctave() * 8 + event.getKey();
			var queue = active.computeIfAbsent(pitch, unused -> new ArrayDeque<>());
			if (event.isStart()) {
				queue.add(event);
			} else if (!queue.isEmpty()) {
				NoteEvent start = queue.remove();
				notes.add(new Symbol(start.getTimestamp(), Math.max(1, event.getTimestamp() - start.getTimestamp()),
						start.getOctave(), start.getKey(), start.isShortBow()));
			}
		}
		for (var queue : active.values()) {
			for (NoteEvent event : queue) {
				notes.add(new Symbol(event.getTimestamp(),
						Math.max(1, sequence.getTotalDurationMillis() + BEAT - event.getTimestamp()),
						event.getOctave(), event.getKey(), event.isShortBow()));
			}
		}
		notes.sort(Comparator.comparingLong(Symbol::start));
		long end = 0;
		for (Symbol note : notes) {
			if (!explicitRests && note.start() > end) symbols.add(new Symbol(end, note.start() - end, 0, 0));
			symbols.add(note);
			end = Math.max(end, note.end());
		}
		if (!explicitRests && sequence.getTotalDurationMillis() > end) {
			symbols.add(new Symbol(end, sequence.getTotalDurationMillis() - end, 0, 0));
		}
	}

	@Override
	protected void init() {
		left = (width - WIDTH) / 2;
		top = (height - HEIGHT) / 2;
		refresh();
	}

	private void refresh() {
		clearWidgets();
		control(13, 22, 81, 15, instrument.displayName(), this::changeInstrument, () -> !readOnly);
		control(203, 22, 38, 15, text(preview == null ? "preview" : "stop"), this::togglePreview, () -> !symbols.isEmpty());
		control(245, 22, 38, 15, text("save"), this::save, () -> !readOnly && dirty);

		int visible = Math.min(PER_PAGE, symbols.size() - page * PER_PAGE + (readOnly ? 0 : 1));
		for (int i = 0; i < visible; i++) {
			int index = page * PER_PAGE + i;
			Symbol symbol = index < symbols.size() ? symbols.get(index) : null;
			Component label = Component.literal(symbol == null ? "+" : Integer.toString(symbol.key()));
			int x = 13 + i % 10 * 27;
			int y = 43 + i / 10 * 23;
			addRenderableWidget(new PixelButton(left + x, top + y, 25, 21, label,
					() -> { select(index); refresh(); }, index == selection, symbol));
		}

		control(13, 113, 28, 14, Component.literal("<"), () -> turnPage(-1), () -> page > 0);
		control(45, 113, 28, 14, Component.literal(">"), () -> turnPage(1), () -> page < lastPage());
		control(195, 113, 40, 14, text("insert"), () -> { insert = !insert; refresh(); },
				() -> !readOnly && selection < symbols.size(), insert);
		control(240, 113, 43, 14, text("delete"), this::delete, () -> !readOnly && selection < symbols.size());

		int octaves = instrument.getOctaveCount();
		for (int i = 0; i < octaves; i++) {
			int range = i;
			String label = octaves == 1 || i == 1 ? "mid" : i == 0 ? "low" : "high";
			control(13 + i * 29, 131, 27, 14, text(label), () -> setOctave(range),
					() -> !readOnly, octave == range);
		}
		long[] lengths = {BEAT / 4, BEAT / 2, BEAT, 2 * BEAT, 4 * BEAT};
		String[] captions = {"¼", "½", "1", "2", "4"};
		for (int i = 0; i < lengths.length; i++) {
			long duration = lengths[i];
			control(131 + i * 31, 131, 28, 14, Component.literal(captions[i]), () -> setLength(duration),
					() -> !readOnly, length == duration);
		}
		for (int i = 0; i <= 7; i++) {
			int key = (i + 1) % 8;
			control(13 + i * 34, 149, 32, 16, key == 0 ? text("rest") : Component.literal(Integer.toString(key)),
					() -> enter(key), () -> !readOnly && permitted(key, octave));
		}
	}

	private void control(int x, int y, int w, int h, Component label, Runnable action, BooleanSupplier enabled) {
		control(x, y, w, h, label, action, enabled, false);
	}

	private void control(int x, int y, int w, int h, Component label, Runnable action,
						 BooleanSupplier enabled, boolean selected) {
		var button = new PixelButton(left + x, top + y, w, h, label, action, selected, null);
		button.active = enabled.getAsBoolean();
		addRenderableWidget(button);
	}

	private boolean permitted(int key, int range) {
		return key == 0 || instrument.isKeyValid(range, key - 1);
	}

	private long timelineEnd() {
		return symbols.stream().mapToLong(Symbol::end).max().orElse(0);
	}

	private int lastPage() {
		return Math.max(0, (symbols.size() - (readOnly ? 1 : 0)) / PER_PAGE);
	}

	private void select(int index) {
		selection = Math.min(index, symbols.size());
		page = selection / PER_PAGE;
		insert = false;
		if (selection < symbols.size()) {
			Symbol symbol = symbols.get(selection);
			if (symbol.key() != 0) octave = Math.min(symbol.octave(), instrument.getOctaveCount() - 1);
			length = symbol.duration();
		}
	}

	private void turnPage(int direction) {
		page = Math.clamp(page + direction, 0, lastPage());
		select(page * PER_PAGE);
		refresh();
	}

	private void enter(int key) {
		if (readOnly || !permitted(key, octave)) return;
		if (selection == symbols.size() || insert) {
			if (symbols.size() >= MAX_NOTES || timelineEnd() + length > MAX_TIME) {
				status = text("limit");
				return;
			}
			long start = selection == symbols.size() ? timelineEnd() : symbols.get(selection).start();
			for (int i = selection; i < symbols.size(); i++) symbols.set(i, symbols.get(i).shift(length));
			symbols.add(selection, new Symbol(start, length, octave, key));
			select(selection + 1);
		} else {
			Symbol prior = symbols.get(selection);
			symbols.set(selection, new Symbol(prior.start(), prior.duration(), octave, key, prior.shortBow()));
		}
		changed();
	}

	private void delete() {
		Symbol removed = symbols.remove(selection);
		long nextStart = selection < symbols.size() ? symbols.get(selection).start() : removed.end();
		long gap = Math.min(removed.duration(), nextStart - removed.start());
		for (int i = selection; i < symbols.size(); i++) symbols.set(i, symbols.get(i).shift(-gap));
		select(selection);
		changed();
	}

	private void setOctave(int range) {
		octave = range;
		if (!insert && selection < symbols.size()) {
			Symbol note = symbols.get(selection);
			if (note.key() != 0 && permitted(note.key(), range) && note.octave() != range) {
				symbols.set(selection, new Symbol(note.start(), note.duration(), range, note.key(), note.shortBow()));
				changed();
				return;
			}
		}
		refresh();
	}

	private void setLength(long duration) {
		if (!insert && selection < symbols.size()) {
			Symbol note = symbols.get(selection);
			long delta = duration - note.duration();
			long newEnd = note.start() + duration;
			for (int i = selection + 1; i < symbols.size(); i++) {
				Symbol following = symbols.get(i);
				long end = following.end() + (following.start() >= note.end() ? delta : 0);
				newEnd = Math.max(newEnd, end);
			}
			if (newEnd > MAX_TIME) {
				status = text("limit");
				return;
			}
			symbols.set(selection, new Symbol(note.start(), duration, note.octave(), note.key(), note.shortBow()));
			for (int i = selection + 1; i < symbols.size(); i++) {
				Symbol following = symbols.get(i);
				if (following.start() >= note.end()) symbols.set(i, following.shift(delta));
			}
			Symbol resized = symbols.get(selection);
			symbols.sort(Comparator.comparingLong(Symbol::start));
			selection = symbols.indexOf(resized);
			page = selection / PER_PAGE;
			length = duration;
			changed();
			return;
		}
		length = duration;
		refresh();
	}

	private void changeInstrument() {
		InstrumentType[] choices = InstrumentType.values();
		instrument = choices[(instrument.ordinal() + 1) % choices.length];
		octave = Math.min(octave, instrument.getOctaveCount() - 1);
		changed();
	}

	private void changed() {
		stopPreview();
		dirty = true;
		status = Component.empty();
		refresh();
	}

	private MusicSequence buildSequence() {
		int id = instrument.performanceId();
		MusicSequence sequence = new MusicSequence();
		sequence.setInstrumentOrdinal(id);
		sequence.setExplicitRests(true);
		List<NoteEvent> events = new ArrayList<>();
		for (Symbol symbol : symbols) {
			int range = instrument.playbackOctave(symbol.octave());
			int key = instrument.playbackKey(symbol.key());
			events.add(new NoteEvent(symbol.start(), range, key, true, id, instrument == InstrumentType.ERHU && symbol.shortBow()));
			events.add(new NoteEvent(symbol.end(), range, key, false, id));
		}
		events.sort(Comparator.comparingLong(NoteEvent::getTimestamp).thenComparing(NoteEvent::isStart));
		events.forEach(sequence::addEvent);
		return sequence;
	}

	private boolean valid(boolean previewing) {
		if (symbols.size() > MAX_NOTES || timelineEnd() > MAX_TIME) {
			status = text("limit");
			return false;
		}
		if (!(previewing && instrument.getOctaveCount() == 1)
				&& symbols.stream().anyMatch(note -> !permitted(note.key(), note.octave()))) {
			status = text("invalid");
			return false;
		}
		return true;
	}

	private void save() {
		if (!valid(false) || minecraft.player == null) return;
		if (trackSave != null) {
			if (trackSave.test(buildSequence())) onClose();
			else status = text("invalid");
			return;
		}
		if (minecraft.player.getItemInHand(hand) != openedStack
				|| hand == InteractionHand.MAIN_HAND && minecraft.player.getInventory().selected != slot) {
			status = text("changed");
			return;
		}
		PacketDistributor.sendToServer(new ModNetwork.EditScore(hand, slot, buildSequence().writeToNBT()));
		onClose();
	}

	private void togglePreview() {
		if (preview != null) {
			stopPreview();
		} else if (valid(true)) {
			preview = buildSequence();
			previewStart = System.nanoTime();
			previewIndex = 0;
		}
		refresh();
	}

	private void stopPreview() {
		if (preview != null) {
			PerformanceAudio.stop(previewVoice);
		}
		preview = null;
	}

	@Override
	public void tick() {
		if (preview == null || minecraft.player == null) return;
		long elapsed = (System.nanoTime() - previewStart) / 1_000_000;
		var events = preview.getEvents();
		while (previewIndex < events.size() && events.get(previewIndex).getTimestamp() <= elapsed) {
			NoteEvent event = events.get(previewIndex++);
			if (event.getKey() != 0) PerformanceAudio.playAt(previewVoice, minecraft.player.position(), null, new ModNetwork.Note(
					event.getInstrumentOrdinal(), event.getOctave(), event.getKey() - 1, event.isStart(), event.isShortBow()),
					parent instanceof EnsembleScreen ensemble && ensemble.gMajor(), parent instanceof EnsembleScreen);
		}
		if (previewIndex == events.size()) {
			stopPreview();
			refresh();
		}
	}

	@Override public void removed() { stopPreview(); }
	@Override public boolean isPauseScreen() { return false; }
	@Override public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		graphics.fill(0, 0, width, height, 0xA0140809);
		graphics.blit(PANEL, left, top, 0.0F, 0.0F, WIDTH, HEIGHT, WIDTH, HEIGHT);
	}

	@Override
	public boolean keyPressed(int key, int scancode, int modifiers) {
		if (!readOnly && instrument == InstrumentType.ERHU && selection < symbols.size()
				&& ModKeyBindings.BOW.matches(key, scancode)) {
			Symbol note = symbols.get(selection);
			if (note.key() != 0) {
				symbols.set(selection, new Symbol(note.start(), note.duration(), note.octave(), note.key(), !note.shortBow()));
				changed();
			}
			return true;
		}
		if (!readOnly && key >= GLFW.GLFW_KEY_0 && key <= GLFW.GLFW_KEY_7) {
			enter(key - GLFW.GLFW_KEY_0);
			return true;
		}
		return super.keyPressed(key, scancode, modifiers);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		super.render(graphics, mouseX, mouseY, delta);
		graphics.drawCenteredString(font, title, left + WIDTH / 2, top + 12, GOLD);
		graphics.drawCenteredString(font, (page + 1) + " / " + (lastPage() + 1), left + 128, top + 116, MUTED);
		Component details = status;
		if (details.getString().isEmpty() && selection < symbols.size()) {
			Symbol symbol = symbols.get(selection);
			String beats = String.format(java.util.Locale.ROOT, "%.2f", symbol.duration() / (double) BEAT);
			details = Component.translatable("editor.yearecho.duration", beats);
			if (instrument == InstrumentType.ERHU && symbol.key() != 0) {
				details = details.copy().append(" ? ").append(Component.translatable(
						symbol.shortBow() ? "message.yearecho.bow_short" : "message.yearecho.bow_long",
						ModKeyBindings.BOW.getTranslatedKeyMessage()));
			}
		}
		graphics.drawCenteredString(font, details, left + WIDTH / 2, top + 168, MUTED);
	}

	private static Component text(String name) {
		return Component.translatable("editor.yearecho." + name);
	}

	private final class PixelButton extends Button {
		private final boolean selected;
		private final Symbol symbol;

		PixelButton(int x, int y, int w, int h, Component label, Runnable action, boolean selected, Symbol symbol) {
			super(x, y, w, h, label, ignored -> action.run(), DEFAULT_NARRATION);
			this.selected = selected;
			this.symbol = symbol;
		}

		@Override
		protected void renderWidget(GuiGraphics graphics, int mx, int my, float delta) {
			int x = getX(), y = getY(), w = getWidth(), h = getHeight();
			boolean highlighted = selected || isHoveredOrFocused();
			graphics.fill(x, y, x + w, y + h, highlighted ? 0xFFF2B95F : 0xFF9A5838);
			graphics.fill(x + 1, y + 1, x + w - 1, y + h - 1,
					!active ? 0xFF412526 : highlighted ? 0xFF9E372A : 0xFF672827);
			int color = !active ? 0xFFBF917D : symbol != null && !permitted(symbol.key(), symbol.octave())
					? 0xFFFF9278 : GOLD;
			graphics.drawCenteredString(font, getMessage(), x + w / 2, y + (h - 8) / 2, color);
			if (symbol != null && symbol.key() != 0 && instrument.getOctaveCount() > 1 && symbol.octave() != 1) {
				int markY = symbol.octave() == 0 ? y + 16 : y + 3;
				graphics.fill(x + w / 2, markY, x + w / 2 + 2, markY + 2, GOLD);
			}
		}
	}
}
