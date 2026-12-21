package top.ctnstudio.yearecho.client.render.item;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import top.ctnstudio.yearecho.common.item.firecracker.SparklerItem;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;

public class FirecrackerFuseBar {
	private static final int BAR_WIDTH = 13;

	public static void draw(GuiGraphics graphics, ItemStack stack, int x, int y) {
		var level = Minecraft.getInstance().level;
		var fuse = stack.get(YearEchoDataComponents.FUSE.get());
		if (level == null || (fuse == null && !stack.has(YearEchoDataComponents.SPARKLER_REMAINING.get()))) {
			return;
		}
		float fraction = stack.getItem() instanceof SparklerItem
				? SparklerItem.remaining(stack, level.getGameTime()) / (float) SparklerItem.BURN_DURATION
				: Mth.clamp(fuse.remaining(level.getGameTime()) / (float) fuse.duration(), 0, 1);
		int width = Math.round(BAR_WIDTH * fraction);
		graphics.fill(RenderType.guiOverlay(), x, y, x + BAR_WIDTH, y + 2, 201, 0xFF000000);
		if (width > 0) {
			int color = 0xFF000000 | Mth.hsvToRgb(fraction / 3.0F, 1.0F, 1.0F);
			graphics.fill(RenderType.guiOverlay(), x, y, x + width, y + 1, 202, color);
		}
	}
}
