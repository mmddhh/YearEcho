package top.ctnstudio.yearecho.util.client.creative;

import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.util.Mth;

public final class CreativeTabBannerUtil {
	public static final int COLUMNS = 9;
	public static final int VISIBLE_ROWS = 5;
	public static final int ROW_HEIGHT = 18;
	public static final int WIDTH = COLUMNS * ROW_HEIGHT;
	public static final int VISIBLE_SLOTS = COLUMNS * VISIBLE_ROWS;
	public static final int GRID_LEFT = 8;
	public static final int GRID_TOP = 17;

	public static int left(CreativeModeInventoryScreen screen) {
		return screen.getGuiLeft() + GRID_LEFT;
	}

	public static int top(CreativeModeInventoryScreen screen, int visibleRow) {
		return screen.getGuiTop() + GRID_TOP + visibleRow * ROW_HEIGHT;
	}

	public static int visibleSlotAt(CreativeModeInventoryScreen screen, double mouseX, double mouseY) {
		double x = mouseX - left(screen);
		double y = mouseY - top(screen, 0);
		if (x < 0 || x >= WIDTH || y < 0 || y >= VISIBLE_ROWS * ROW_HEIGHT) {
			return -1;
		}
		return (int) y / ROW_HEIGHT * COLUMNS + (int) x / ROW_HEIGHT;
	}

	public static int logicalRow(int firstRow, int visibleRow) {
		return firstRow + visibleRow;
	}

	public static int visibleRow(int visibleSlot) {
		return visibleSlot / COLUMNS;
	}

	public static int logicalSlot(int firstRow, int visibleSlot) {
		return firstRow * COLUMNS + visibleSlot;
	}

	public static int firstRow(float scroll, int maxFirstRow) {
		return Mth.clamp(Math.round(scroll * maxFirstRow), 0, maxFirstRow);
	}

	public static float scrollForRow(int firstRow, int maxFirstRow) {
		return maxFirstRow == 0 ? 0.0F : (float) Mth.clamp(firstRow, 0, maxFirstRow) / maxFirstRow;
	}
}
