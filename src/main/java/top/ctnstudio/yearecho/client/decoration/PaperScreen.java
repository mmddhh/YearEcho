package top.ctnstudio.yearecho.client.decoration;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;
import top.ctnstudio.yearecho.client.gui.FestivalWidgets.Tile;
import top.ctnstudio.yearecho.client.gui.FestivalWidgets;
import top.ctnstudio.yearecho.common.decoration.Ink;
import top.ctnstudio.yearecho.world.block.decoration.PaperBlock;
import top.ctnstudio.yearecho.common.decoration.PaperPayload;
import top.ctnstudio.yearecho.common.decoration.PaperRun;
import top.ctnstudio.yearecho.common.decoration.PaperSurface;
import top.ctnstudio.yearecho.registry.YearEchoBlocks;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public class PaperScreen extends Screen {
	private static final String KEY = "screen.yearecho.paper.";
	private static final int TOP = 54;
	private static final int FOOT = 34;
	private static final int MAX_TEXT = 256;
	private static final int MAX_LINES = 24;
	private final BlockPos pos;
	private final PaperRun run;
	private final boolean horizontal;
	private final ResourceLocation[] paper;
	private final PixelCanvas canvas;
	private final PaperFonts fonts = new PaperFonts(Minecraft.getInstance().getResourceManager());
	private final InkTextures.Preview[] previews;
	private double left, top, scale, lastX, lastY;
	private int dragging = -1;
	private int brushWidth = Ink.DEFAULT_WIDTH;
	private boolean typing, choosing, sliding;
	private boolean rotating, pickingFile;
	private double rotationOffset;
	private int fontScroll;
	private int caret;
	private String notice;

	public PaperScreen(BlockPos pos, PaperRun run) {
		super(run.state.getBlock().getName());
		this.pos = pos;
		this.run = run;
		var tiles = run.tiles;
		this.horizontal = run.state.is(YearEchoBlocks.COUPLET_BANNER.get());
		canvas = new PixelCanvas(tiles, horizontal, run.state.is(YearEchoBlocks.DIAMOND_PAINTING.get()));
		previews = new InkTextures.Preview[tiles.size()];
		paper = new ResourceLocation[tiles.size()];
		for (int index = 0; index < paper.length; index++) {
			previews[index] = new InkTextures.Preview(index);
			BlockState state = run.state;
			if (state.hasProperty(PaperBlock.PART)) {
				state = state.setValue(PaperBlock.PART, PaperBlock.part(index > 0, index + 1 < paper.length));
			}
			paper[index] = InkTextures.paper(PaperSurface.texture(state));
		}
	}

	private static void blit(GuiGraphics graphics, ResourceLocation image, int left, int top, int width, int height) {
		graphics.blit(image, left, top, 0.0F, 0.0F, width, height, width, height);
	}

	@Override
	protected void init() {
		finishGesture();
		choosing = false;
		int columns = horizontal ? paper.length : 1;
		int rows = horizontal ? 1 : paper.length;
		scale = Math.min((width - 36.0) / columns, (height - TOP - FOOT - 10.0) / rows);
		left = (width - scale * columns) / 2;
		top = (height - scale * rows) / 2 + 10;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		FestivalWidgets.canvas(graphics, width, height);
		var pixels = canvas.tiles(fonts);
		graphics.enableScissor(0, TOP, width, height - FOOT);
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		for (int index = 0; index < paper.length; index++) {
			int column = horizontal ? index : 0;
			int row = horizontal ? 0 : index;
			int startX = (int) Math.round(left + column * scale);
			int startY = (int) Math.round(top + row * scale);
			int tileWidth = (int) Math.round(left + (column + 1) * scale) - startX;
			int tileHeight = (int) Math.round(top + (row + 1) * scale) - startY;
			if (startX + tileWidth < 0 || startX >= width || startY + tileHeight < TOP || startY >= height - FOOT) {
				continue;
			}
			blit(graphics, paper[index], startX, startY, tileWidth, tileHeight);
			blit(graphics, previews[index].update(pixels[index]), startX, startY, tileWidth, tileHeight);
		}
		if (typing && !canvas.layer().text.isEmpty()) {
			drawFrame(graphics, mouseX, mouseY);
		}
		RenderSystem.disableBlend();
		graphics.disableScissor();
		FestivalWidgets.draw(graphics, Tile.PANEL, 0, 0, width, TOP);
		FestivalWidgets.draw(graphics, Tile.PANEL, 0, height - FOOT, width, FOOT);
		graphics.drawString(font, title, 9, 10, FestivalWidgets.INK, false);
		button(graphics, 0, "undo", canvas.available(false), mouseX, mouseY);
		button(graphics, 1, "redo", canvas.available(true), mouseX, mouseY);
		button(graphics, 2, "clear", true, mouseX, mouseY);
		button(graphics, 3, "cancel", true, mouseX, mouseY);
		button(graphics, 4, "save", true, mouseX, mouseY);
		var layer = canvas.layer();
		FestivalWidgets.button(graphics, 6, 32, 48, 18, true, typing, mouseX >= 6 && mouseX < 54 && mouseY >= 32 && mouseY < 50);
		graphics.drawCenteredString(font, Component.translatable(KEY + (typing ? "paint" : "text")), 30, 37, FestivalWidgets.WHITE);
		int value = typing ? layer.opacity : brushWidth;
		int trackX = sliderLeft();
		int trackY = sliderTop();
		int thumb = trackX + 4 + Math.round(86 * (typing ? value / 100.0F : (value - 1.0F) / (Ink.MAX_WIDTH - 1)));
		var parameter = Component.translatable(KEY + (typing ? "opacity" : "width"), value);
		graphics.drawString(font, parameter, trackX - 6 - font.width(parameter), trackY + 3, FestivalWidgets.INK, false);
		FestivalWidgets.draw(graphics, Tile.TRACK, trackX, trackY, 94, 14);
		FestivalWidgets.draw(graphics, sliding ? Tile.FOCUS : Tile.KNOB, thumb - 3, trackY, 7, 14);
		if (typing) {
			int edge = inputLeft() - 84;
			FestivalWidgets.button(graphics, 58, 32, edge - 58, 18, true, choosing, mouseX >= 58 && mouseX < edge && mouseY >= 32 && mouseY < 50);
			graphics.drawString(font, font.plainSubstrByWidth(fonts.name(layer.font), edge - 74), 62, 37, FestivalWidgets.WHITE);
			graphics.drawString(font, choosing ? "^" : "v", edge - 10, 37, FestivalWidgets.WHITE);
			textButton(graphics, edge + 4, layer.vertical ? "vertical" : "horizontal", layer.vertical, mouseX, mouseY);
			textButton(graphics, edge + 44, "auto_wrap", layer.autoWrap, mouseX, mouseY);
			drawInput(graphics);
			graphics.drawString(font, layer.size + " px  " + (int) layer.rotation + "°", width - 92, height - 29, FestivalWidgets.INK, false);
			if (choosing) {
				int rows = fontRows();
				FestivalWidgets.draw(graphics, Tile.TRACK, 58, TOP, width - 116, (rows + 1) * 16);
				FestivalWidgets.draw(graphics, Tile.BUTTON, 58, TOP, width - 116, 16);
				graphics.drawString(font, Component.translatable(KEY + "local_font"), 63, TOP + 4, 0xFFE6E6E6);
				for (int row = 0; row < rows; row++) {
					int choice = fontScroll + row;
					int line = TOP + (row + 1) * 16;
					if (choice == layer.font || mouseY >= line && mouseY < line + 16) {
						FestivalWidgets.draw(graphics, Tile.HOVER, 58, line, width - 116, 16);
					}
					graphics.drawString(font, font.plainSubstrByWidth(fonts.name(choice), width - 128), 63, line + 4, FestivalWidgets.WHITE);
				}
			}
		}
		String hint = notice != null ? notice : choosing ? "import" : typing ? "text_help" : "help";
		var message = hint.equals("save_failed") ? Component.translatableWithFallback(KEY + hint,
				"Cannot save: check paper, brush and distance") : Component.translatable(KEY + hint);
		String instructions = font.plainSubstrByWidth(message.getString(), width - 14);
		graphics.drawString(font, instructions, (width - font.width(instructions)) / 2, height - 15, FestivalWidgets.INK, false);
	}

	private void textButton(GuiGraphics graphics, int x, String key, boolean active, int mouseX, int mouseY) {
		FestivalWidgets.button(graphics, x, 32, 36, 18, true, active, mouseX >= x && mouseX < x + 36 && mouseY >= 32 && mouseY < 50);
		graphics.drawCenteredString(font, Component.translatable(KEY + key), x + 18, 37, FestivalWidgets.WHITE);
	}

	private boolean compact() {
		return typing && width < 460;
	}

	private int sliderLeft() {
		return compact() ? 96 : width - 100;
	}

	private int sliderTop() {
		return compact() ? height - 32 : 34;
	}

	private int inputRight() {
		return compact() ? width - 6 : width - 196;
	}

	private int inputLeft() {
		return Math.min(214, inputRight() - 76);
	}

	private String visiblePrefix(String input) {
		return font.plainSubstrByWidth(input.substring(0, caret), inputRight() - 12 - inputLeft(), true);
	}

	private void drawInput(GuiGraphics graphics) {
		int start = inputLeft();
		int end = inputRight();
		FestivalWidgets.draw(graphics, Tile.TRACK, start, 32, end - start, 18);
		String input = canvas.layer().text.replace('\n', '↵');
		String before = visiblePrefix(input);
		int cursor = start + 4 + font.width(before);
		if (input.isEmpty()) {
			String hint = Component.translatable(KEY + "input").getString();
			graphics.drawString(font, font.plainSubstrByWidth(hint, end - start - 10), start + 6, 37, 0xFFAAAAAA);
		} else {
			String visible = font.plainSubstrByWidth(before + input.substring(caret), end - start - 8);
			graphics.drawString(font, visible, start + 4, 37, -1);
		}
		if (!choosing) {
			graphics.fill(cursor, 35, cursor + 1, 47, 0xFFE6E6E6);
		}
	}

	private void placeCaret(double mouseX) {
		String input = canvas.layer().text.replace('\n', '↵');
		int start = caret - visiblePrefix(input).length();
		int offset = Math.max(0, (int) mouseX - inputLeft() - 4);
		caret = start + font.plainSubstrByWidth(input.substring(start), offset).length();
	}

	private TextFrame frame() {
		return new TextFrame(canvas, left, top, scale, width, height - TOP - FOOT);
	}

	private void drawFrame(GuiGraphics graphics, int mouseX, int mouseY) {
		TextFrame frame = frame();
		int w = frame.halfWidth;
		int h = frame.halfHeight;
		int color = rotating || frame.corner(mouseX, mouseY) ? 0xFFFFFFFF : 0xFFE6E6E6;
		var pose = graphics.pose();
		pose.pushPose();
		pose.translate(frame.centerX, frame.centerY, 0);
		pose.mulPose(Axis.ZP.rotation((float) frame.radians));
		for (int side = -1; side <= 1; side += 2) {
			int x = side * w;
			graphics.fill(-w, side * h, w + 1, side * h + 1, color);
			graphics.fill(x, -h, x + 1, h + 1, color);
			for (int y = -h; y <= h; y += h * 2) {
				graphics.fill(x - 4, y - 4, x + 4, y + 4, 0xFF161616);
				graphics.fill(x - 3, y - 3, x + 3, y + 3, color);
			}
		}
		pose.popPose();
	}

	private int fontRows() {
		return Math.min(fonts.count(), Math.max(1, Math.min(8, (height - TOP - FOOT) / 16 - 1)));
	}

	private void chooseLocalFont() {
		if (pickingFile) {
			return;
		}
		pickingFile = true;
		String title = Component.translatable(KEY + "local_font").getString();
		Minecraft client = Minecraft.getInstance();
		CompletableFuture.supplyAsync(() -> {
			try (var memory = MemoryStack.stackPush()) {
				var patterns = memory.pointers(memory.UTF8("*.ttf"), memory.UTF8("*.otf"));
				String file = TinyFileDialogs.tinyfd_openFileDialog(title, "", patterns, "TTF / OTF", false);
				return file == null || file.isEmpty() ? null : Path.of(file);
			}
		}).whenCompleteAsync((file, error) -> {
			pickingFile = false;
			if (client.screen != this) {
				return;
			}
			if (error != null) {
				notice = "invalid_font";
			} else {
				if (file != null) {
					onFilesDrop(List.of(file));
				}
			}
		}, client);
	}

	@Override
	public void onFilesDrop(List<Path> files) {
		if (files.isEmpty()) {
			return;
		}
		finishGesture();
		fonts.discover();
		int index = fonts.importFile(files.get(0));
		if (index < 0) {
			notice = "invalid_font";
			return;
		}
		typing = true;
		selectFont(index);
	}

	private void selectFont(int index) {
		canvas.begin();
		canvas.layer().font = index;
		canvas.finish();
		choosing = false;
		notice = null;
	}

	@Override
	public void removed() {
		for (var preview : previews) {
			preview.release();
		}
		super.removed();
	}

	private int buttonLeft(int index) {
		return width - 6 - (5 - index) * 46;
	}

	private boolean over(int index, double mouseX, double mouseY) {
		return mouseY >= 5 && mouseY < 23 && mouseX >= buttonLeft(index) && mouseX < buttonLeft(index) + 43;
	}

	private void button(GuiGraphics graphics, int index, String key, boolean enabled, int mouseX, int mouseY) {
		int start = buttonLeft(index);
		FestivalWidgets.button(graphics, start, 5, 43, 18, enabled, index == 4, over(index, mouseX, mouseY));
		graphics.drawCenteredString(font, Component.translatable(KEY + key), start + 21, 10, enabled ? FestivalWidgets.WHITE : 0xFFA0A0A0);
	}

	private void action(int index) {
		notice = null;
		switch (index) {
			case 0, 1 -> canvas.history(index == 1);
			case 2 -> canvas.clear();
			case 3 -> onClose();
			case 4 -> {
				String data = canvas.save(fonts);
				if (!data.equals(String.join(".", run.tiles))) {
					var player = Minecraft.getInstance().player;
					if (player == null || PaperRun.editable(player, pos, run.revision()) == null
							|| Ink.tiles(data).size() != run.tiles.size()) {
						notice = "save_failed";
						return;
					}
					PacketDistributor.sendToServer(new PaperPayload(pos, run.revision(), data));
				}
				onClose();
			}
		}
		caret = canvas.layer().text.length();
	}

	private void slide(double mouseX) {
		double fraction = Math.max(0, Math.min(1, (mouseX - sliderLeft() - 4) / 86));
		if (typing) {
			canvas.layer().opacity = (int) Math.round(fraction * 100);
			canvas.changed();
		} else {
			brushWidth = 1 + (int) Math.round(fraction * (Ink.MAX_WIDTH - 1));
		}
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (dragging != -1 || sliding) {
			return false;
		}
		notice = null;
		if (choosing) {
			int row = (int) ((mouseY - TOP) / 16);
			if (button == 0 && mouseX >= 58 && mouseX < width - 58 && mouseY >= TOP && row <= fontRows()) {
				if (row == 0) {
					chooseLocalFont();
				} else {
					selectFont(fontScroll + row - 1);
				}
			}
			choosing = false;
			return true;
		}
		for (int index = 0; index < 5; index++) {
			if (button == 0 && over(index, mouseX, mouseY)) {
				action(index);
				return true;
			}
		}
		if (button == 0 && mouseX >= sliderLeft() && mouseX < sliderLeft() + 94
				&& mouseY >= sliderTop() && mouseY < sliderTop() + 14) {
			sliding = true;
			if (typing) {
				canvas.begin();
			}
			slide(mouseX);
			return true;
		}
		if (button == 0 && mouseY >= 30 && mouseY < TOP) {
			if (mouseX >= 6 && mouseX < 54) {
				typing = !typing;
				if (typing) {
					fonts.discover();
				}
			} else {
				if (typing && mouseX >= inputLeft() && mouseX < inputRight()) {
					placeCaret(mouseX);
				} else {
				if (typing && mouseX >= 58 && mouseX < inputLeft() - 84) {
						choosing = true;
						fontScroll = Math.min(canvas.layer().font, fonts.count() - fontRows());
					} else {
					if (typing && mouseY >= 32 && mouseY < 50) {
							var layer = canvas.layer();
							canvas.begin();
							if (mouseX >= inputLeft() - 80 && mouseX < inputLeft() - 44) {
								layer.vertical = !layer.vertical;
							} else {
								if (mouseX >= inputLeft() - 40 && mouseX < inputLeft() - 4) {
									layer.autoWrap = !layer.autoWrap;
								}
							}
							canvas.finish();
						}
				}
			}
			}
			return true;
		}
		if (button < 0 || button > 2 || mouseY < TOP || mouseY >= height - FOOT) {
			return false;
		}
		if (typing && button == 1) {
			return false;
		}
		if (typing && button == 0 && !canvas.layer().text.isEmpty()) {
			TextFrame frame = frame();
			rotating = frame.corner(mouseX, mouseY);
			if (rotating) {
				rotationOffset = canvas.layer().rotation - frame.angle(mouseX, mouseY);
			}
		}
		dragging = button;
		lastX = mouseX;
		lastY = mouseY;
		if (button != 2) {
			canvas.begin();
			if (!typing) {
				paint(mouseX, mouseY);
			}
		}
		return true;
	}

	private void paint(double mouseX, double mouseY) {
		double ratio = Ink.SIZE / scale;
		canvas.line((lastX - left) * ratio, (lastY - top) * ratio, (mouseX - left) * ratio,
				(mouseY - top) * ratio, dragging == 1 ? Math.max(5, brushWidth) : brushWidth, dragging == 1);
	}

	@Override
	public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
		if (sliding && button == 0) {
			slide(mouseX);
			return true;
		}
		if (dragging != button) {
			return false;
		}
		if (button == 2) {
			left += deltaX;
			top += deltaY;
		} else {
			if (typing) {
				var layer = canvas.layer();
				if (rotating) {
					TextFrame frame = frame();
					if (Math.hypot(mouseX - frame.centerX, mouseY - frame.centerY) < 3) {
						return true;
					}
					layer.rotation = (frame.angle(mouseX, mouseY) + rotationOffset) % 360;
				} else {
					layer.centerX += deltaX * Ink.SIZE / scale;
					layer.centerY += deltaY * Ink.SIZE / scale;
				}
				canvas.changed();
			} else {
				paint(mouseX, mouseY);
			}
		}
		lastX = mouseX;
		lastY = mouseY;
		return true;
	}

	@Override
	public boolean mouseReleased(double mouseX, double mouseY, int button) {
		if (sliding ? button != 0 : dragging != button) {
			return false;
		}
		finishGesture();
		return true;
	}

	private void finishGesture() {
		canvas.finish();
		sliding = false;
		rotating = false;
		dragging = -1;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (dragging != -1 || sliding) {
			return false;
		}
		if (choosing) {
			fontScroll = Math.max(0, Math.min(fonts.count() - fontRows(), fontScroll - (int) Math.signum(scrollY)));
		} else {
			if (typing) {
				canvas.begin();
				var layer = canvas.layer();
				int delta = (int) Math.signum(scrollY) * Math.max(1, layer.size / 10);
				layer.size = Math.min(256, Math.max(2, layer.size + delta));
				canvas.finish();
			} else {
				double next = Math.max(4, Math.min(1536, scale * Math.pow(1.2, scrollY)));
				left = mouseX - (mouseX - left) * next / scale;
				top = mouseY - (mouseY - top) * next / scale;
				scale = next;
			}
		}
		return true;
	}

	private boolean insert(String value) {
		if (!typing || choosing || dragging != -1 || sliding) {
			return false;
		}
		var layer = canvas.layer();
		String updated = layer.text.substring(0, caret) + value + layer.text.substring(caret);
		if (updated.length() > MAX_TEXT || updated.chars().filter(code -> code == 10).count() >= MAX_LINES) {
			notice = "limit";
			return true;
		}
		canvas.begin();
		layer.text = updated;
		caret += value.length();
		canvas.finish();
		notice = null;
		return true;
	}

	@Override
	public boolean charTyped(char character, int modifiers) {
		return !Character.isISOControl(character) && insert(String.valueOf(character));
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (dragging != -1 || sliding) {
			return true;
		}
		if (choosing && keyCode == GLFW.GLFW_KEY_ESCAPE) {
			choosing = false;
			return true;
		}
		if (typing && !choosing) {
			var layer = canvas.layer();
			if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
				return insert("\n");
			}
			if (keyCode == GLFW.GLFW_KEY_LEFT && caret > 0) {
				caret = layer.text.offsetByCodePoints(caret, -1);
				return true;
			}
			if (keyCode == GLFW.GLFW_KEY_RIGHT && caret < layer.text.length()) {
				caret = layer.text.offsetByCodePoints(caret, 1);
				return true;
			}
			if (keyCode == GLFW.GLFW_KEY_BACKSPACE && caret > 0 || keyCode == GLFW.GLFW_KEY_DELETE && caret < layer.text.length()) {
				int next = layer.text.offsetByCodePoints(caret, keyCode == GLFW.GLFW_KEY_BACKSPACE ? -1 : 1);
				canvas.begin();
				layer.text = layer.text.substring(0, Math.min(caret, next)) + layer.text.substring(Math.max(caret, next));
				caret = Math.min(caret, next);
				canvas.finish();
				return true;
			}
		}
		if ((modifiers & GLFW.GLFW_MOD_CONTROL) != 0 && (keyCode == GLFW.GLFW_KEY_Z || keyCode == GLFW.GLFW_KEY_Y)) {
			action(keyCode == GLFW.GLFW_KEY_Z ? 0 : 1);
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}
}
