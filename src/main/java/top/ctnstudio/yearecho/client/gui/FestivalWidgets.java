package top.ctnstudio.yearecho.client.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import top.ctnstudio.yearecho.YearEcho;

public final class FestivalWidgets {
	public static final int INK = 0xFF404040;
	public static final int WHITE = 0xFFFFFFFF;
	private static final ResourceLocation ATLAS = YearEcho.id("textures/gui/festival_widgets.png");
	private static final ResourceLocation CONTAINER = ResourceLocation.withDefaultNamespace("textures/gui/container/generic_54.png");
	private static final ResourceLocation BUTTON = ResourceLocation.withDefaultNamespace("widget/button");
	private static final ResourceLocation BUTTON_HIGHLIGHTED = ResourceLocation.withDefaultNamespace("widget/button_highlighted");
	private static final ResourceLocation BUTTON_DISABLED = ResourceLocation.withDefaultNamespace("widget/button_disabled");
	private static final ResourceLocation SLIDER = ResourceLocation.withDefaultNamespace("widget/slider");
	private static final ResourceLocation SLIDER_HANDLE = ResourceLocation.withDefaultNamespace("widget/slider_handle");
	private static final ResourceLocation SLIDER_HANDLE_HIGHLIGHTED = ResourceLocation.withDefaultNamespace("widget/slider_handle_highlighted");

	public static void draw(GuiGraphics graphics, Tile tile, int left, int top, int width, int height) {
		if (width <= 0 || height <= 0) {
			return;
		}
		var sprite = switch (tile) {
			case BUTTON -> BUTTON;
			case SELECTED, CONFIRM, HOVER -> BUTTON_HIGHLIGHTED;
			case DISABLED -> BUTTON_DISABLED;
			case TRACK -> SLIDER;
			case KNOB -> SLIDER_HANDLE;
			case FOCUS -> SLIDER_HANDLE_HIGHLIGHTED;
			default -> null;
		};
		if (sprite != null) {
			graphics.blitSprite(sprite, left, top, width, height);
			return;
		}
		if (tile == Tile.JOIN || width < 9 || height < 9) {
			region(graphics, CONTAINER, left, top, width, height, 10, 20, 1, 1);
			return;
		}
		boolean panel = tile == Tile.PANEL;
		int edge = panel ? 4 : 1;
		for (int row = 0; row < 3; row++) {
			int destY = top + (row == 2 ? height - edge : row * edge);
			int sourceY = panel ? (row == 2 ? 218 : row * edge) : (row == 2 ? 34 : 17 + row);
			for (int col = 0; col < 3; col++) {
				int destX = left + (col == 2 ? width - edge : col * edge);
				int sourceX = panel ? (col == 2 ? 172 : col * edge) : (col == 2 ? 24 : 7 + col);
				region(graphics, CONTAINER, destX, destY, col == 1 ? width - 2 * edge : edge,
						row == 1 ? height - 2 * edge : edge, sourceX, sourceY, col == 1 ? 1 : edge, row == 1 ? 1 : edge);
			}
		}
	}

	public static void button(GuiGraphics graphics, int left, int top, int width, int height,
	                          boolean enabled, boolean selected, boolean hovered) {
		Tile skin = !enabled ? Tile.DISABLED : hovered ? Tile.HOVER : selected ? Tile.SELECTED : Tile.BUTTON;
		draw(graphics, skin, left, top, width, height);
	}

	public static void marker(GuiGraphics graphics, int left, int top, boolean closed) {
		region(graphics, ATLAS, left, top, 7, 7, closed ? 200 : 208, 20, 7, 7);
	}

	public static void sky(GuiGraphics graphics, int left, int top, int width, int height) {
		draw(graphics, Tile.PREVIEW, left, top, width, height);
		region(graphics, ATLAS, left + 2, top + 2, width - 4, height - 4, 0, 20, 128, 128);
	}

	public static void canvas(GuiGraphics graphics, int width, int height) {
		for (int top = 0; top < height; top += 64) {
			for (int left = 0; left < width; left += 64) {
				region(graphics, ATLAS, left, top, 64, 64, 132, 20, 64, 64);
			}
		}
	}

	private static void region(GuiGraphics graphics, ResourceLocation texture, int left, int top, int width, int height,
	                           int sourceX, int sourceY, int sourceWidth, int sourceHeight) {
		graphics.blit(texture, left, top, width, height, (float) sourceX, (float) sourceY, sourceWidth, sourceHeight, 256, 256);
	}

	public enum Tile {PANEL, BUTTON, HOVER, SELECTED, DISABLED, SLOT, PREVIEW, TRACK, KNOB, CONFIRM, FOCUS, JOIN}
}
