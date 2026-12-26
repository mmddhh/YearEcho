package top.ctnstudio.yearecho.client.instrument;

import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.music.InstrumentType;
import top.ctnstudio.yearecho.common.item.instrument.EnsembleScoreItem;
import top.ctnstudio.yearecho.common.item.instrument.SheetMusicItem;
import top.ctnstudio.yearecho.common.music.EnsembleScore;
import top.ctnstudio.yearecho.network.instrument.EnsembleNetwork;
import top.ctnstudio.yearecho.network.instrument.ModNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public final class EnsembleScreen extends Screen {
	private record Cue(long time, int track, ModNetwork.Note note) {}
	private static final ResourceLocation PANEL = ResourceLocation.fromNamespaceAndPath(
			YearEcho.MOD_ID, "textures/gui/sheet_music_editor.png");
	private static final int WIDTH = 296;
	private static final int HEIGHT = 184;
	private final InteractionHand hand;
	private final ItemStack item;
	private final int slot;
	private final List<EnsembleScore.Track> tracks = new ArrayList<>();
	private CompoundTag lobby = new CompoundTag();
	private Component status = Component.empty();
	private int bpm = 120;
	private int meter = 4;
	private static final int PAGE_SIZE = 4;
	private int page;
	private boolean gMajor;
	private int selected = -1;
	private boolean dirty;
	private int polls;
	private int x;
	private int y;
	private final List<Cue> preview = new ArrayList<>();
	private final List<UUID> voices = new ArrayList<>();
	private long previewStart;
	private int cursor;

	private EnsembleScreen(InteractionHand hand, ItemStack item, int slot) {
		super(item == null ? text("lobby") : item.getHoverName());
		this.hand = hand;
		this.item = item;
		this.slot = slot;
		if (item != null) {
			EnsembleScore score = EnsembleScoreItem.read(item);
			bpm = score.bpm();
			gMajor = score.gMajor();
			meter = score.beatsPerBar();
			tracks.addAll(score.tracks());
			if (!tracks.isEmpty()) selected = 0;
		}
	}

	public static void open(InteractionHand hand) {
		var mc = Minecraft.getInstance();
		if (mc.player != null && !ClientEventHandler.isPerforming()) mc.setScreen(new EnsembleScreen(
				hand, mc.player.getItemInHand(hand), mc.player.getInventory().selected));
	}

	public static void openLobby() {
		var mc = Minecraft.getInstance();
		if (mc.player != null && !ClientEventHandler.isPerforming()) {
			mc.setScreen(new EnsembleScreen(null, null, -1));
			action("status", 0);
		}
	}

	public static void receive(CompoundTag data) {
		if (Minecraft.getInstance().screen instanceof EnsembleScreen screen && screen.hand == null
				&& !screen.lobby.equals(data)) {
			screen.lobby = data;
			screen.refresh();
		}
	}

	@Override protected void init() {
		x = (width - WIDTH) / 2;
		y = (height - HEIGHT) / 2;
		refresh();
	}

	private void refresh() {
		clearWidgets();
		if (hand == null) {
			lobbyButtons();
			return;
		}
		pageButtons(tracks.size());
		for (int i = firstRow(); i < lastRow(tracks.size()); i++) {
			int index = i;
			var track = tracks.get(i);
			button(15, 41 + (i - firstRow()) * 21, 266, Component.literal((selected == i ? "> " : "") + track.title()
					+ " · " + track.instrument().displayName().getString() + " · "
					+ (track.offset() / meter + 1) + "." + (track.offset() % meter + 1)),
					() -> { selected = index; refresh(); }, true);
		}
		button(15, 22, 24, Component.literal("-"), () -> tempo(-5), bpm > 40);
		button(84, 22, 24, Component.literal("+"), () -> tempo(5), bpm < 240);
		button(115, 22, 50, Component.literal(meter + "/4"), () -> {
			meter = meter == 4 ? 2 : meter + 1;
			changed();
		}, true);
		button(172, 22, 55, text(preview.isEmpty() ? "preview" : "stop"), this::preview, !tracks.isEmpty());
		button(232, 22, 49, text("host"), this::host, !dirty && !tracks.isEmpty());

		button(151, 148, 60, Component.literal(gMajor ? "1 = G" : "1 = C"), () -> {
			gMajor = !gMajor;
			changed();
		}, true);
		boolean hasTrack = selected >= 0;
		button(15, 128, 60, text("import"), this::importTrack, tracks.size() < EnsembleScore.MAX_TRACKS);
		button(80, 128, 45, text("edit"), this::editTrack, hasTrack);
		button(130, 128, 36, text("remove"), this::removeTrack, hasTrack);
		button(171, 128, 24, Component.literal("-"), () -> offset(-1), hasTrack);
		button(200, 128, 24, Component.literal("+"), () -> offset(1), hasTrack);
		button(231, 128, 50, text("save"), this::save, dirty);
	}

	private int firstRow() { return page * PAGE_SIZE; }
	private int lastRow(int size) { return Math.min(size, firstRow() + PAGE_SIZE); }

	private void pageButtons(int size) {
		int pages = Math.max(1, Math.ceilDiv(size, PAGE_SIZE));
		page = Math.min(page, pages - 1);
		if (pages == 1) return;
		button(15, 148, 57, Component.literal("<"), () -> changePage(-1), page > 0);
		button(77, 148, 57, Component.literal(">"), () -> changePage(1), page + 1 < pages);
	}

	private void changePage(int delta) {
		page += delta;
		if (hand != null) selected = firstRow();
		refresh();
	}

	boolean gMajor() { return gMajor; }

	private void lobbyButtons() {
		var parts = lobby.getList("tracks", Tag.TAG_COMPOUND);
		boolean playing = lobby.getBoolean("playing");
		pageButtons(parts.size());
		for (int i = firstRow(); i < lastRow(parts.size()); i++) {
			int index = i;
			CompoundTag part = parts.getCompound(i);
			InstrumentType type = InstrumentType.byPerformanceId(part.getInt("instrument"));
			if (type == null) continue;
			String player = part.getString("player");
			Component caption = Component.literal(part.getString("title") + " · " + type.displayName().getString()
					+ (player.isEmpty() ? "" : " · " + player + (part.getBoolean("ready") ? " ✓" : "")));
			button(15, 42 + (i - firstRow()) * 21, 266, caption, () -> action("claim", index), !playing && player.isEmpty());
		}
		boolean own = parts.stream().anyMatch(part -> ((CompoundTag) part).getBoolean("own"));
		button(15, 128, 57, text("ready"), () -> action("ready", 0), own && !playing);
		button(77, 128, 57, text("leave"), () -> action("leave", 0), own);
		if (lobby.getBoolean("host")) {
			button(151, 148, 130, text(lobby.getBoolean("fill") ? "fill_on" : "fill_off"),
					() -> action("fill", 0), !playing);
			button(163, 128, 56, text("start"), () -> action("start", 0), !playing);
			button(225, 128, 56, text("cancel"), () -> action("cancel", 0), true);
		}
	}

	private void importTrack() {
		if (minecraft.player == null) return;
		var sheet = minecraft.player.getItemInHand(hand == InteractionHand.MAIN_HAND
				? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
		var score = SheetMusicItem.read(sheet);
		if (!(sheet.getItem() instanceof SheetMusicItem) || !EnsembleScore.validSequence(score)) {
			status = text("import_hint");
			return;
		}
		String title = sheet.getHoverName().getString();
		tracks.add(new EnsembleScore.Track(title.substring(0, Math.min(title.length(), 40)), 0, score));
		selected = tracks.size() - 1;
		page = selected / PAGE_SIZE;
		changed();
	}

	private void editTrack() {
		int index = selected;
		var track = tracks.get(index);
		SheetMusicEditorScreen.openTrack(this, track.sequence(), score -> {
			if (!EnsembleScore.validSequence(score)) return false;
			tracks.set(index, new EnsembleScore.Track(track.title(), track.offset(), score));
			dirty = true;
			status = Component.empty();
			return true;
		});
	}

	private void changed() {
		stopPreview();
		dirty = true;
		status = Component.empty();
		refresh();
	}

	private void removeTrack() {
		tracks.remove(selected);
		selected = Math.min(selected, tracks.size() - 1);
		changed();
	}

	private void tempo(int change) {
		bpm = Math.clamp(bpm + change, 40, 240);
		changed();
	}

	private void offset(int change) {
		var track = tracks.get(selected);
		int step = Screen.hasShiftDown() ? meter : 1;
		int offset = Math.clamp(track.offset() + change * step, 0, EnsembleScore.MAX_OFFSET);
		tracks.set(selected, new EnsembleScore.Track(track.title(), offset, track.sequence()));
		changed();
	}

	private EnsembleScore currentScore() {
		return new EnsembleScore(bpm, meter, gMajor, List.copyOf(tracks));
	}

	private boolean valid() {
		if (EnsembleScore.read(currentScore().write()) != null) return true;
		status = text("too_long");
		return false;
	}

	private void save() {
		if (!valid() || !held()) return;
		CompoundTag data = new CompoundTag();
		data.putInt("slot", slot);
		data.put("score", currentScore().write());
		// Serverbound custom payloads have a 32 KiB limit, including the action envelope.
		try (var bytes = new java.io.ByteArrayOutputStream(); var output = new java.io.DataOutputStream(bytes)) {
			net.minecraft.nbt.NbtIo.write(data, output);
			if (bytes.size() > 32768 - 32) {
				status = text("too_large");
				return;
			}
		} catch (java.io.IOException exception) {
			status = text("too_large");
			return;
		}
		PacketDistributor.sendToServer(new EnsembleNetwork.Action("save", hand.ordinal(), data));
		minecraft.setScreen(null);
	}

	private void host() {
		if (!held()) return;
		openLobby();
		action("host", hand.ordinal());
	}

	private boolean held() {
		if (minecraft.player != null && item == minecraft.player.getItemInHand(hand)
				&& (hand == InteractionHand.OFF_HAND || minecraft.player.getInventory().selected == slot)) return true;
		status = text("changed");
		return false;
	}

	private void preview() {
		if (!preview.isEmpty()) {
			stopPreview();
		} else if (valid() && minecraft.player != null) {
			var score = currentScore();
			for (int i = 0; i < tracks.size(); i++) {
				var track = tracks.get(i);
				voices.add(UUID.randomUUID());
				for (var event : track.sequence().getEvents()) {
					if (event.getKey() != 0) preview.add(new Cue(score.time(track, event.getTimestamp()), i,
							new ModNetwork.Note(event.getInstrumentOrdinal(), event.getOctave(), event.getKey() - 1, event.isStart(), event.isShortBow())));
				}
			}
			preview.sort(Comparator.comparingLong(Cue::time));
			cursor = 0;
			previewStart = System.nanoTime();
		}
		refresh();
	}

	@Override public void tick() {
		if (hand == null && ++polls % 10 == 0) action("status", 0);
		if (preview.isEmpty() || minecraft.player == null) return;
		long elapsed = (System.nanoTime() - previewStart) / 1_000_000L;
		while (cursor < preview.size() && preview.get(cursor).time() <= elapsed) {
			Cue cue = preview.get(cursor++);
			PerformanceAudio.playAt(voices.get(cue.track()), minecraft.player.position(), null, cue.note(), gMajor);
		}
		if (cursor == preview.size()) {
			stopPreview();
			refresh();
		}
	}

	private void stopPreview() {
		voices.forEach(PerformanceAudio::stop);
		voices.clear();
		preview.clear();
	}

	@Override public void removed() { stopPreview(); }
	@Override public boolean isPauseScreen() { return false; }

	@Override public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		graphics.fill(0, 0, width, height, 0xA0140809);
		graphics.blit(PANEL, x, y, 0.0F, 0.0F, WIDTH, HEIGHT, WIDTH, HEIGHT);
	}

	@Override public void render(GuiGraphics graphics, int mx, int my, float delta) {
		super.render(graphics, mx, my, delta);
		if (hand != null && selected >= 0) {
			int maxBeat = Math.max(meter, tracks.stream().mapToInt(track -> track.offset()
					+ (int) Math.ceil(track.sequence().getTotalDurationMillis() / 500.0)).max().orElse(meter));
			for (int i = firstRow(); i < lastRow(tracks.size()); i++) {
				var track = tracks.get(i);
				int start = x + 15 + track.offset() * 266 / maxBeat;
				int end = x + 15 + (int) ((track.offset() + track.sequence().getTotalDurationMillis() / 500.0) * 266 / maxBeat);
				int line = y + 59 + (i - firstRow()) * 21;
				graphics.fill(x + 15, line, x + 281, line + 2, 0xFF6E3432);
				graphics.fill(start, line, Math.max(start + 1, end), line + 2, i == selected ? 0xFFF2B95F : 0xFFB5633F);
			}
		}
		graphics.drawCenteredString(font, title, x + WIDTH / 2, y + 10, 0xFFFFDD9C);
		if (hand != null) graphics.drawCenteredString(font, Integer.toString(bpm), x + 61, y + 27, 0xFFFFDD9C);
		Component hint = !status.getString().isEmpty() ? status
				: hand != null ? text("offset_hint") : lobby.getBoolean("playing") ? text("playing")
				: lobby.isEmpty() ? text("no_session") : text("claim_hint");
		graphics.drawCenteredString(font, hint, x + WIDTH / 2, y + 169, 0xFFFFDD9C);
	}

	private void button(int left, int top, int width, Component caption, Runnable click, boolean enabled) {
		var widget = new Button(x + left, y + top, width, 17, caption, ignored -> click.run(), narration -> narration.get()) {
			@Override protected void renderWidget(GuiGraphics graphics, int mx, int my, float partialTick) {
				int x = getX(), y = getY();
				graphics.fill(x, y, x + getWidth(), y + getHeight(), isHoveredOrFocused() ? 0xFFF2B95F : 0xFF9A5838);
				graphics.fill(x + 1, y + 1, x + getWidth() - 1, y + getHeight() - 1, active ? 0xFF672827 : 0xFF412526);
				graphics.enableScissor(x + 2, y + 1, x + getWidth() - 2, y + getHeight() - 1);
				graphics.drawCenteredString(font, getMessage(), x + getWidth() / 2, y + 5, active ? 0xFFFFDD9C : 0xFFE7B78D);
				graphics.disableScissor();
			}
		};
		widget.active = enabled;
		addRenderableWidget(widget);
	}

	private static void action(String action, int argument) {
		PacketDistributor.sendToServer(new EnsembleNetwork.Action(action, argument, new CompoundTag()));
	}

	private static Component text(String id) {
		return Component.translatable("ensemble.yearecho." + id);
	}
}
