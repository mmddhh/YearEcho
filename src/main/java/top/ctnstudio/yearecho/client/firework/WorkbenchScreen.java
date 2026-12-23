package top.ctnstudio.yearecho.client.firework;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import top.ctnstudio.yearecho.api.firework.BloomPattern;
import top.ctnstudio.yearecho.api.firework.FireworkProgram;
import top.ctnstudio.yearecho.api.firework.FireworkProgram.Shape;
import top.ctnstudio.yearecho.api.firework.FireworkProgram.Shot;
import top.ctnstudio.yearecho.client.gui.FestivalWidgets;
import top.ctnstudio.yearecho.client.gui.FestivalWidgets.Tile;
import top.ctnstudio.yearecho.common.firework.ShowEditing;
import top.ctnstudio.yearecho.common.firework.ShowItems;
import top.ctnstudio.yearecho.common.firework.ShowPayload;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class WorkbenchScreen extends Screen {
	private static final Path PRESET_PATH = Minecraft.getInstance().gameDirectory.toPath().resolve("config/yearecho/salvo.txt");
	private static final Shape[] PRESETS = {Shape.PEONY, Shape.GOLD_WILLOW, Shape.DOUBLE_PEONY, Shape.GLITTER_WILLOW, Shape.SATURN, Shape.HEART};
	private static final int[] PALETTE = {0xe12329, 0xffbe32, 0x1ba8ff, 0x58dfce, 0x9a72ff, 0xff4683};
	private static final int[] SWATCHES = {0xff4d45, 0xff982f, 0xffd740, 0xa3e151, 0x25bc8a, 0x4fd1f9,
			0x387bff, 0x7253eb, 0xbd63ff, 0xff75ba, 0xffffff, 0x9ea7ba};
	private final BlockPos pos;
	private final int revision;
	private final List<Shot> slots = new ArrayList<>();
	private final FireworkProgram initial;
	private final int[] values = new int[13];
	private final List<Control> controls = new ArrayList<>();
	private FireworkProgram saved;
	private int selected;
	private int colorTab;
	private int dragging = -1;
	private int fuse;
	private int interval;
	private long pattern;
	private Shot copy;
	private Shot preview;
	private int tab;
	private int shapePage;
	private int sliderStart;
	private int sliderWidth;
	private int mouseLeft;
	private int mouseTop;
	private int noticeTicks;
	private String notice = "";
	private String hint = "";
	private boolean drawing;
	private boolean erasing;
	private boolean frozen;
	private double stopped;
	private long start = System.nanoTime();

	private WorkbenchScreen(BlockPos pos, ItemStack stack) {
		super(Component.translatable("block.yearecho.firework_workbench"));
		this.pos = pos.immutable();
		revision = ShowEditing.revision(stack);
		var program = FireworkProgram.decode(ShowItems.data(stack));
		for (int slot = 0; slot < ShowItems.count(stack); slot++) {
			slots.add(program == null ? ShowItems.initial(stack) : program.shot(slot));
		}
		fuse = program == null ? (slots.size() == 8 ? 20 : slots.size() == 1 ? 1 : 16) : program.fuse();
		interval = program == null ? FireworkProgram.DEFAULT_INTERVAL : program.interval();
		initial = new FireworkProgram(fuse, interval, slots);
		load(slots.get(0));
		shapePage = values[0] / 15;
		try {
			if (Files.isRegularFile(PRESET_PATH) && Files.size(PRESET_PATH) <= FireworkProgram.MAX_LENGTH) {
				saved = FireworkProgram.decode(Files.readString(PRESET_PATH));
			}
		} catch (IOException failure) {
			reportPresetError();
		}
	}

	public static void open(BlockPos pos, ItemStack stack) {
		Minecraft.getInstance().setScreen(new WorkbenchScreen(pos, stack));
	}

	private static int min(int row) {
		return switch (row) {
			case 0, 1, 2 -> 0;
			case 4, 5 -> 2;
			case 6 -> 12;
			case 7 -> 8;
			default -> 1;
		};
	}

	private static int max(int row) {
		return switch (row) {
			case 0, 1, 2 -> 255;
			case 3 -> 3;
			case 6 -> 240;
			case 7 -> 80;
			case 8 -> 200;
			default -> 40;
		};
	}

	private void reportPresetError() {
		var player = Minecraft.getInstance().player;
		if (player != null) {
			player.sendSystemMessage(Component.translatable("show.yearecho.save_failed").withStyle(ChatFormatting.RED));
		}
	}

	private void store() {
		var program = new FireworkProgram(fuse, interval, slots);
		try {
			Files.createDirectories(PRESET_PATH.getParent());
			Files.writeString(PRESET_PATH, program.encode());
			saved = program;
			notifyUser("stored");
		} catch (IOException failure) {
			reportPresetError();
		}
	}

	private void load(Shot shot) {
		values[0] = shot.shape().ordinal();
		values[1] = shot.primary();
		values[2] = shot.secondary();
		values[3] = shot.fade();
		values[4] = shot.trail() ? 1 : 0;
		values[5] = shot.flicker() ? 1 : 0;
		values[6] = shot.flight();
		values[7] = shot.speed();
		values[8] = shot.size();
		values[9] = shot.density();
		values[10] = shot.duration();
		values[11] = shot.trigger().ordinal();
		values[12] = shot.action().ordinal();
		pattern = shot.pattern();
		preview = shot;
		slots.set(selected, shot);
	}

	private void update() {
		load(new Shot(Shape.values()[values[0]], values[1], values[2], values[3], values[4] == 1, values[5] == 1,
				values[6], values[7], values[8], values[9], values[10], FireworkProgram.Trigger.values()[values[11]],
				FireworkProgram.Action.values()[values[12]], pattern));
	}

	private String label(String key) {
		return Component.translatable("show.yearecho." + key).getString();
	}

	private String shape(Shape type) {
		return label("shape." + type.name().toLowerCase(Locale.ROOT));
	}

	private int panelWidth() {
		return Math.min(420, width - 6);
	}

	private int panelHeight() {
		return Math.min(280, height - 6);
	}

	private int left() {
		return (width - panelWidth()) / 2;
	}

	private int top() {
		return (height - panelHeight()) / 2;
	}

	private int divider() {
		return panelWidth() * 39 / 100;
	}

	private int bottom() {
		return panelHeight() - 52;
	}

	private int previewSize() {
		return Math.min(divider() - 11, bottom() - 52);
	}

	private int previewLeft() {
		return 7 + (divider() - 10 - previewSize()) / 2;
	}

	private int previewTop() {
		return 26 + (bottom() - 52 - previewSize()) / 2;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void tick() {
		if (noticeTicks > 0) {
			noticeTicks--;
		}
	}

	private void notifyUser(String key) {
		notice = label(key);
		noticeTicks = 50;
	}

	private void text(GuiGraphics graphics, String value, int across, int down, int span, int color, boolean centered) {
		String fit = font.plainSubstrByWidth(value, Math.max(0, span));
		int offset = centered ? (span - font.width(fit)) / 2 : 0;
		graphics.drawString(font, fit, left() + across + offset, top() + down, color, color == FestivalWidgets.WHITE);
	}

	private void tile(GuiGraphics graphics, Tile style, int across, int down, int span, int rows) {
		FestivalWidgets.draw(graphics, style, left() + across, top() + down, span, rows);
	}

	private void button(GuiGraphics graphics, int across, int down, int span, int rows, String title, boolean chosen, Runnable action) {
		var control = new Control(across, down, span, rows, -1, action);
		boolean hover = control.contains(mouseLeft, mouseTop);
		if (action != null) {
			controls.add(control);
		}
		if (hover && font.width(title) > span - 6) {
			hint = title;
		}
		FestivalWidgets.button(graphics, left() + across, top() + down, span, rows, action != null, chosen, hover);
		text(graphics, title, across + 3, down + (rows - 8) / 2, span - 6, action == null ? 0xffa0a0a0 : FestivalWidgets.WHITE, true);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		mouseLeft = mouseX - left();
		mouseTop = mouseY - top();
		controls.clear();
		hint = "";
		int span = panelWidth();
		int right = divider() + 4;
		int space = span - right - 7;
		graphics.fill(0, 0, width, height, 0x86000000);
		tile(graphics, Tile.PANEL, 0, 0, span, panelHeight());
		text(graphics, title.getString(), 9, 10, divider() - 8, FestivalWidgets.INK, false);
		String caption = label("shot") + " " + (selected + 1) + " / " + slots.size() + "   " + shape(preview.shape());
		text(graphics, noticeTicks > 0 ? notice : caption, right, 10, space - 22, FestivalWidgets.INK, false);
		button(graphics, span - 24, 5, 17, 16, "×", false, this::onClose);
		for (int index = 0; index < 4; index++) {
			int page = index;
			button(graphics, right + index * space / 4, 25, space / 4 - 1, 19, label("page" + index), tab == index, () -> {
				tab = page;
				shapePage = values[0] / 15;
			});
		}
		drawPreview(graphics);
		switch (tab) {
			case 0 -> shapes(graphics, right, space);
			case 1 -> colors(graphics, right, space);
			case 2 -> parameters(graphics, right, space);
			case 3 -> presets(graphics, right, space);
		}
		sequence(graphics);
		if (!hint.isEmpty()) {
			graphics.renderTooltip(font, Component.literal(hint), mouseX, mouseY);
		}
	}

	private double phase() {
		return frozen ? stopped : ((System.nanoTime() - start) / 50_000_000.0 % preview.duration()) / preview.duration();
	}

	private void drawPreview(GuiGraphics graphics) {
		int side = previewSize();
		int originX = left() + previewLeft();
		int originY = top() + previewTop();
		FestivalWidgets.sky(graphics, originX, originY, side, side);
		boolean grid = preview.shape() == Shape.CUSTOM && tab == 0;
		if (grid) {
			int step = (side - 8) / 8;
			int inset = (side - 8 * step) / 2;
			for (int bit = 0; bit < 64; bit++) {
				int east = originX + inset + bit % 8 * step;
				int south = originY + inset + bit / 8 * step;
				int tint = (pattern & 1L << bit) == 0 ? 0xff424954 : 0xff000000 | preview.primary();
				graphics.fill(east, south, east + step - 1, south + step - 1, tint);
			}
		} else {
			double time = phase();
			graphics.enableScissor(originX + 2, originY + 2, originX + side - 2, originY + side - 2);
			for (int index = 0; index < BloomPattern.pointCount(preview); index++) {
				if (!BloomPattern.visible(preview, index, time)) {
					continue;
				}
				for (int tail = preview.trail() ? 2 : 0; tail >= 0; tail--) {
					double moment = Math.max(0, time - tail * 0.04);
					var point = BloomPattern.point(preview, index, moment);
					double zoom = side / (20.0 + preview.size() * 1.6);
					int east = originX + side / 2 + (int) Math.round(point.x * zoom);
					int south = originY + side / 2 - (int) Math.round(point.y * zoom);
					int tint = BloomPattern.color(preview, index, moment);
					if (tail == 0) {
						graphics.fill(east - 1, south - 1, east + 2, south + 2, 0x44000000 | tint);
					}
					graphics.fill(east, south, east + 1, south + 1, (tail == 0 ? 0xff000000 : 0x80000000) | tint);
				}
			}
			graphics.disableScissor();
		}
		int span = divider() - 10;
		button(graphics, 7, bottom() - 23, span / 2 - 1, 18, label(grid ? "erase" : frozen ? "resume" : "pause"), false, () -> {
			if (grid) {
				pattern = 0;
				update();
			} else {
				if (frozen) {
					start = System.nanoTime() - (long) (stopped * preview.duration() * 50_000_000);
					frozen = false;
				} else {
					stopped = phase();
					frozen = true;
				}
			}
		});
		button(graphics, 7 + span / 2, bottom() - 23, span / 2, 18, label(grid ? "view" : "replay"), false, () -> {
			if (grid) {
				tab = 1;
			}
			start = System.nanoTime();
			frozen = false;
		});
	}

	private void shapes(GuiGraphics graphics, int right, int span) {
		int height = (bottom() - 69) / 5;
		for (int index = 0; index < 15; index++) {
			int choice = index + shapePage * 15;
			if (choice >= Shape.values().length) {
				break;
			}
			button(graphics, right + index % 3 * span / 3, 48 + index / 3 * height, span / 3 - 2, height - 2,
					shape(Shape.values()[choice]), values[0] == choice, () -> {
						values[0] = choice;
						update();
						start = System.nanoTime();
					});
		}
		button(graphics, right, bottom() - 21, 28, 16, "<", false, shapePage > 0 ? () -> shapePage-- : null);
		text(graphics, (shapePage + 1) + " / 2", right + 30, bottom() - 17, span - 60, FestivalWidgets.INK, true);
		button(graphics, right + span - 29, bottom() - 21, 28, 16, ">", false, shapePage == 0 ? () -> shapePage++ : null);
	}

	private void colors(GuiGraphics graphics, int right, int span) {
		for (int index = 0; index < 3; index++) {
			int choice = index;
			int column = right + index * span / 3;
			button(graphics, column, 48, span / 3 - 2, 19, label("color" + index), colorTab == index, () -> colorTab = choice);
			if (values[index + 1] >= 0) {
				graphics.fill(left() + column + 3, top() + 63, left() + column + span / 3 - 5, top() + 65, 0xff000000 | values[index + 1]);
			}
		}
		for (int index = 0; index < SWATCHES.length; index++) {
			int color = SWATCHES[index];
			int col = right + index * span / SWATCHES.length;
			int size = span / SWATCHES.length;
			var pick = new Control(col, 71, size, 15, -1, () -> {
				values[colorTab + 1] = color;
				update();
			});
			controls.add(pick);
			tile(graphics, pick.contains(mouseLeft, mouseTop) ? Tile.FOCUS : Tile.SLOT, col, 71, size, 15);
			graphics.fill(left() + col + 2, top() + 73, left() + col + size - 2, top() + 84, 0xff000000 | color);
		}
		int spacing = (bottom() - 116) / 3;
		for (int row = 0; row < 3; row++) {
			slider(graphics, right, 89 + row * spacing, span, row);
		}
		button(graphics, right, bottom() - 23, span / 2 - 1, 18, label("random"), false, () -> {
			values[colorTab + 1] = (int) (Math.random() * 0x1000000);
			update();
		});
		button(graphics, right + span / 2, bottom() - 23, span / 2 - 1, 18, label("fade"), values[3] >= 0, () -> {
			values[3] = values[3] < 0 ? values[2] : -1;
			update();
		});
	}

	private void parameters(GuiGraphics graphics, int right, int span) {
		int rows = slots.size() == 1 ? 6 : 7;
		int spacing = (bottom() - 86) / rows;
		for (int row = 0; row < rows; row++) {
			slider(graphics, right, 46 + row * spacing, span, row + 3);
		}
		for (int index = 0; index < 4; index++) {
			int key = index < 2 ? index + 4 : index + 9;
			String caption = label(switch (index) {
				case 0 -> "trail";
				case 1 -> "twinkle";
				case 2 -> "trigger" + values[key];
				default -> "action" + values[key];
			});
			button(graphics, right + index % 2 * span / 2, bottom() - 39 + index / 2 * 18, span / 2 - 2, 17,
					caption, index < 2 && values[key] == 1, () -> {
						values[key] = (values[key] + 1) % (key < 6 ? 2 : 3);
						update();
					});
		}
	}

	private void slider(GuiGraphics graphics, int right, int down, int span, int row) {
		int value = number(row);
		int nameWidth = row < 3 ? 12 : Math.min(64, span / 3);
		String title = row < 3 ? "RGB".substring(row, row + 1) : label("param" + row);
		String display = row == 4 || row == 5 ? String.format(Locale.ROOT, "%.1f", value / 10.0) : Integer.toString(value);
		text(graphics, title, right, down + 3, nameWidth, FestivalWidgets.INK, false);
		int track = right + nameWidth + 15;
		int length = span - nameWidth - 58;
		tile(graphics, Tile.TRACK, track, down, length, 13);
		int offset = (length - 7) * (value - min(row)) / (max(row) - min(row));
		tile(graphics, dragging == row ? Tile.FOCUS : Tile.KNOB, track + offset, down, 7, 13);
		text(graphics, display, right + span - 28, down + 3, 28, FestivalWidgets.INK, true);
		button(graphics, track - 15, down, 14, 13, "−", false, value > min(row) ? () -> slide(row, number(row) - 1) : null);
		button(graphics, track + length + 1, down, 14, 13, "+", false, value < max(row) ? () -> slide(row, number(row) + 1) : null);
		controls.add(new Control(track, down, length, 13, row, () -> {
			dragging = row;
			sliderStart = track + 3;
			sliderWidth = length - 7;
			drag(mouseLeft);
		}));
	}

	private void presets(GuiGraphics graphics, int right, int span) {
		int spacing = (bottom() - 80) / 3;
		for (int index = 0; index < PRESETS.length; index++) {
			int choice = index;
			int col = right + index % 2 * span / 2;
			int row = 49 + index / 2 * spacing;
			button(graphics, col, row, span / 2 - 2, spacing - 3, shape(PRESETS[index]), preview.shape() == PRESETS[index], () -> {
				load(Shot.festival());
				values[0] = PRESETS[choice].ordinal();
				values[1] = PALETTE[choice];
				values[2] = PALETTE[(choice + 1) % PALETTE.length];
				values[5] = choice == 3 ? 1 : 0;
				shapePage = values[0] / 15;
				update();
			});
			graphics.fill(left() + col + 4, top() + row + 4, left() + col + 8, top() + row + spacing - 7, 0xff000000 | PALETTE[index]);
		}
		button(graphics, right, bottom() - 26, span / 2 - 2, 21, label("store"), false, this::store);
		button(graphics, right + span / 2, bottom() - 26, span / 2 - 2, 21, label("recall"), false,
				saved == null ? null : () -> {
					restore(saved);
					notifyUser("loaded");
				});
	}

	private void restore(FireworkProgram program) {
		fuse = program.fuse();
		interval = program.interval();
		for (int index = 0; index < slots.size(); index++) {
			slots.set(index, program.shot(index));
		}
		load(slots.get(selected));
		shapePage = values[0] / 15;
	}

	private void sequence(GuiGraphics graphics) {
		int across = panelWidth() - 14;
		int slotWidth = Math.min(29, (across - 101) / 8);
		int row = bottom();
		for (int index = 0; index < slots.size(); index++) {
			int slot = index;
			int column = 7 + index * slotWidth;
			var shot = slots.get(index);
			button(graphics, column, row, slotWidth - 1, 21, Integer.toString(slot + 1), slot == selected, () -> {
				selected = slot;
				load(slots.get(slot));
				shapePage = values[0] / 15;
			});
			graphics.fill(left() + column + 3, top() + row + 16, left() + column + slotWidth - 4, top() + row + 19, 0xff000000 | shot.primary());
			if (mouseLeft >= column && mouseLeft < column + slotWidth && mouseTop >= row && mouseTop < row + 21) {
				hint = shape(shot.shape());
			}
		}
		button(graphics, across - 90, row, 47, 21, label("copy"), false, () -> {
			copy = preview;
			notifyUser("copied");
		});
		button(graphics, across - 41, row, 48, 21, label("paste"), false, copy == null ? null : () -> {
			load(copy);
			shapePage = values[0] / 15;
		});
		row += 24;
		int unit = across / 6;
		button(graphics, 7, row, unit - 2, 21, label("reset"), false, () -> restore(initial));
		if (slots.size() > 1) {
			button(graphics, 7 + unit, row, unit - 2, 21, "< " + label("move"), false, selected == 0 ? null : () -> move(-1));
			button(graphics, 7 + unit * 2, row, unit - 2, 21, label("move") + " >", false, selected == slots.size() - 1 ? null : () -> move(1));
			button(graphics, 7 + unit * 3, row, across - 4 * unit - 4, 21, label("all"), false, () -> {
				Collections.fill(slots, preview);
				notifyUser("filled");
			});
		}
		button(graphics, 7 + across - unit, row, unit, 21, label("apply"), true, this::apply);
	}

	private void move(int direction) {
		int target = selected + direction;
		Collections.swap(slots, selected, target);
		selected = target;
	}

	private void apply() {
		PacketDistributor.sendToServer(new ShowPayload(pos, revision, new FireworkProgram(fuse, interval, slots).encode()));
		onClose();
	}

	private int number(int row) {
		if (row < 3) {
			return (Math.max(0, values[colorTab + 1]) >> (16 - row * 8)) & 255;
		}
		return row == 8 ? fuse : row == 9 ? interval : values[row + 3];
	}

	private void slide(int row, int value) {
		value = Math.max(min(row), Math.min(max(row), value));
		if (row < 3) {
			int shift = 16 - row * 8;
			values[colorTab + 1] = (Math.max(0, values[colorTab + 1]) & ~(255 << shift)) | value << shift;
		} else {
			if (row == 8) {
				fuse = value;
			} else {
			if (row == 9) {
					interval = value;
				} else {
					values[row + 3] = value;
				}
		}
		}
		update();
	}

	private void drag(double across) {
		slide(dragging, min(dragging) + (int) Math.round((across - sliderStart) / sliderWidth * (max(dragging) - min(dragging))));
	}

	private boolean pixel(int across, int down) {
		if (tab != 0 || preview.shape() != Shape.CUSTOM) {
			return false;
		}
		int side = previewSize();
		int size = (side - 8) / 8;
		int inset = (side - size * 8) / 2;
		int east = across - previewLeft() - inset;
		int south = down - previewTop() - inset;
		if (east < 0 || south < 0 || east >= size * 8 || south >= size * 8) {
			return false;
		}
		long mask = 1L << (south / size * 8 + east / size);
		pattern = erasing ? pattern & ~mask : pattern | mask;
		update();
		return true;
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		mouseLeft = (int) mouseX - left();
		mouseTop = (int) mouseY - top();
		dragging = -1;
		erasing = button == 1;
		drawing = button <= 1 && pixel(mouseLeft, mouseTop);
		if (drawing) {
			return true;
		}
		if (button != 0) {
			return false;
		}
		for (Control control : controls) {
			if (control.contains(mouseLeft, mouseTop)) {
				control.action.run();
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
		if (drawing) {
			return pixel((int) mouseX - left(), (int) mouseY - top());
		}
		if (dragging < 0) {
			return false;
		}
		drag(mouseX - left());
		return true;
	}

	@Override
	public boolean mouseReleased(double mouseX, double mouseY, int button) {
		dragging = -1;
		drawing = false;
		return true;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		int across = (int) mouseX - left();
		int down = (int) mouseY - top();
		if (tab == 0 && across > divider() && across < panelWidth() && down >= 46 && down < bottom()) {
			shapePage = scrollY > 0 ? 0 : 1;
			return true;
		}
		for (var control : controls) {
			if (control.row >= 0 && control.contains(across, down)) {
				slide(control.row, number(control.row) + (scrollY > 0 ? 1 : -1));
				return true;
			}
		}
		return false;
	}

	private record Control(int left, int top, int width, int height, int row, Runnable action) {
		boolean contains(int across, int down) {
			return across >= left && across < left + width && down >= top && down < top + height;
		}
	}
}
