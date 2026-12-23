package top.ctnstudio.yearecho.client.gui.hud;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.world.entity.firework.RocketChairEngine;
import top.ctnstudio.yearecho.world.entity.firework.RocketChairEntity;

public class RocketChairHud {
	private static final ResourceLocation OAK = YearEcho.id("textures/gui/rocket_chair_oak.png");
	private static final ResourceLocation BAMBOO = YearEcho.id("textures/gui/rocket_chair_bamboo.png");

	public static void render(GuiGraphics graphics, DeltaTracker delta) {
		var mc = Minecraft.getInstance();
		if (mc.options.hideGui || mc.player == null || !(mc.player.getVehicle() instanceof RocketChairEntity chair)) return;

		var texture = chair.bamboo() ? BAMBOO : OAK;
		int cx = graphics.guiWidth() / 2;
		int top = graphics.guiHeight() - 68;
		float heat = chair.heat();
		int right = cx + 97 + (heat >= 80 ? (chair.tickCount % 2 == 0 ? 1 : -1) : 0);
		boolean flash = (chair.tickCount & 2) == 0;
		gauge(graphics, texture, cx - 115, top, chair.fuel(), false, flash);
		gauge(graphics, texture, right, top, heat, true, flash);
		graphics.drawCenteredString(mc.font, "+" + Math.round(chair.boost() * 100) + "%", right + 9, top - 10, 0xfff5c5);
	}

	private static void gauge(GuiGraphics g, ResourceLocation texture, int x, int y, float percent, boolean heat, boolean flash) {
		boolean warning = heat ? percent >= 80 : percent <= 10;
		if (warning && flash) {
			g.setColor(1, 0.26F, 0.26F, 1);
		}
		g.blit(texture, x, y, heat ? 18 : 0, 0, 18, 64, 64, 64);
		int barX = x + 4;
		int bottom = y + 58;
		int width = 10;
		int height = 52;
		if (heat) {
			int limitY = bottom - Math.round(height * RocketChairEngine.CRUISE_HEAT / 100F);
			g.blit(texture, x + 3, limitY - 3, 36, 52, 12, 6, 64, 64);
		}
		int filled = Math.round(height * percent / 100);
		if (filled > 0) {
			int rows = Math.min(51, filled);
			g.blit(texture, barX, bottom - filled, width, filled, heat ? 46F : 36F, 51F - rows, width, rows, 64, 64);
		}
		if (warning && flash) {
			g.setColor(1, 1, 1, 1);
		}
		if (warning) {
			g.blit(texture, x + 5, y + 9, 56, heat ? 8 : 0, 8, 8, 64, 64);
		}
	}
}
