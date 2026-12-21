package top.ctnstudio.yearecho.client.creative;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;

import static top.ctnstudio.yearecho.util.client.creative.CreativeTabBannerUtil.GRID_LEFT;
import static top.ctnstudio.yearecho.util.client.creative.CreativeTabBannerUtil.GRID_TOP;
import static top.ctnstudio.yearecho.util.client.creative.CreativeTabBannerUtil.ROW_HEIGHT;
import static top.ctnstudio.yearecho.util.client.creative.CreativeTabBannerUtil.VISIBLE_ROWS;
import static top.ctnstudio.yearecho.util.client.creative.CreativeTabBannerUtil.WIDTH;
import static top.ctnstudio.yearecho.util.client.creative.CreativeTabBannerUtil.left;
import static top.ctnstudio.yearecho.util.client.creative.CreativeTabBannerUtil.top;

public final class CreativeTabScreenRenderer {
	public static void render(CreativeModeInventoryScreen screen, CreativeTabScreenState.Access access, GuiGraphics graphics) {
		var state = access.yearEcho$creativeState();
		if (state.banners.isEmpty()) {
			return;
		}
		int first = state.firstRow(access.yearEcho$scroll());
		int height = CreativeTabScreenState.BANNER_ROWS * ROW_HEIGHT;
		var font = Minecraft.getInstance().font;
		// 在 1.21.1 中，即使在容器前景的姿态变换下，裁剪区域也使用屏幕绝对坐标。
		graphics.enableScissor(left(screen), top(screen, 0), left(screen) + WIDTH, top(screen, VISIBLE_ROWS));
		try {
			for (var banner : state.banners) {
				int row = banner.row() - first;
				if (row <= -CreativeTabScreenState.BANNER_ROWS || row >= VISIBLE_ROWS) {
					continue;
				}
				int y = GRID_TOP + row * ROW_HEIGHT;
				graphics.blit(banner.group().sprite(), GRID_LEFT, y, 0, 0, WIDTH, height, WIDTH, height);
				var title = banner.group().title();
				float scale = Math.min(1.0F, 78.0F / Math.max(1, font.width(title)));
				var pose = graphics.pose();
				pose.pushPose();
				pose.translate(GRID_LEFT + WIDTH / 2, y + height / 2, 0);
				pose.scale(scale, scale, 1);
				graphics.drawCenteredString(font, title, 0, -font.lineHeight / 2, 0xffffedbd);
				pose.popPose();
			}
		} finally {
			graphics.disableScissor();
		}
	}
}
