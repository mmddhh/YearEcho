package top.ctnstudio.yearecho.client.render.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import top.ctnstudio.yearecho.client.decoration.BasinHeadwear;

public final class BasinOverlay {
	private static final ResourceLocation PUMPKIN_BLUR = ResourceLocation.withDefaultNamespace("textures/misc/pumpkinblur.png");

	public static int solidHeight(BasinHeadwear headwear, int screenHeight) {
		return Math.round(screenHeight * (headwear == BasinHeadwear.BUCKET ? 0.40F : 0.26F));
	}

	public static int fadeHeight(int screenHeight) {
		return Math.round(screenHeight * 0.20F);
	}

	public static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
		Minecraft minecraft = Minecraft.getInstance();
		var player = minecraft.player;
		if (player == null || minecraft.screen != null || minecraft.getCameraEntity() != player
				|| !minecraft.options.getCameraType().isFirstPerson()) {
			return;
		}
		BasinHeadwear headwear = BasinHeadwear.of(player.getItemBySlot(EquipmentSlot.HEAD));
		if (headwear == null) {
			return;
		}
		int width = graphics.guiWidth();
		int solid = solidHeight(headwear, graphics.guiHeight());
		int fade = fadeHeight(graphics.guiHeight());
		graphics.fill(0, 0, width, solid, 0xFF000000);
		RenderSystem.disableDepthTest();
		RenderSystem.depthMask(false);
		RenderSystem.enableBlend();
		try {
			graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
			graphics.blit(PUMPKIN_BLUR, 0, solid, width, fade, 79.0F, 13.0F, 4, 40, 256, 256);
		} finally {
			RenderSystem.disableBlend();
			RenderSystem.depthMask(true);
			RenderSystem.enableDepthTest();
		}
	}
}
