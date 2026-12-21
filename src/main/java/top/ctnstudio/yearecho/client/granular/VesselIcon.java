package top.ctnstudio.yearecho.client.granular;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.IItemDecorator;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainSnapshot;
import top.ctnstudio.yearecho.registry.YearEchoItems;

import java.util.LinkedHashMap;

/**
 * 缓存容器内物料的截面。把手和边沿由底层物品模型绘制。
 */
public final class VesselIcon implements IItemDecorator {
	private final LinkedHashMap<GrainSnapshot, int[]> icons = new LinkedHashMap<>(64, .75f, true);

	private static int[] bake(GrainSnapshot cargo) {
		int total = cargo.total();
		int[] result = new int[8 * Math.clamp((total + 95) / 96, 1, 5)];
		int offset = 0, covered = 0;
		for (var bin : cargo.bins()) {
			covered += bin.amount();
			int color = bin.paper() ? 0xd62b20 : bin.state().getMapColor(Minecraft.getInstance().level, BlockPos.ZERO).col;
			int end = Math.round((float) covered * result.length / total);
			while (offset < end) {
				int pixel = offset / 8 * 8 + (offset * 5 & 7);
				result[pixel] = 0xff000000 | color;
				offset++;
			}
		}
		return result;
	}

	@Override
	public boolean render(GuiGraphics graphics, Font font, ItemStack stack, int x, int y) {
		if (!GrainSnapshot.hasLoad(stack) || Minecraft.getInstance().level == null) {
			return false;
		}
		GrainSnapshot cargo = GrainSnapshot.read(stack);
		if (cargo.empty()) {
			return false;
		}
		int[] pixels = icons.computeIfAbsent(cargo, VesselIcon::bake);
		if (icons.size() > 128) {
			icons.pollFirstEntry();
		}
		int bottom = y + (stack.is(YearEchoItems.DUSTPAN.get()) ? 11 : 10);
		graphics.pose().pushPose();
		graphics.pose().translate(0, 0, 210);
		for (int i = 0; i < pixels.length; i++) {
			int u = x + 4 + i % 8, v = bottom - i / 8;
			graphics.fill(u, v, u + 1, v + 1, pixels[i]);
		}
		graphics.pose().popPose();
		return false;
	}
}
