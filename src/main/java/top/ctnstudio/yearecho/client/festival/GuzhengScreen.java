package top.ctnstudio.yearecho.client.festival;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.lwjgl.glfw.GLFW;
import top.ctnstudio.yearecho.world.menu.GuzhengMenu;

import java.util.HashSet;
import java.util.Set;

public class GuzhengScreen extends AbstractContainerScreen<GuzhengMenu> {
	private static final String PREFIX = "gui.yearecho.guzheng.";
	private final Set<Integer> held = new HashSet<>();

	public GuzhengScreen(GuzhengMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title);
		imageWidth = 260;
		imageHeight = 108;
	}

	@Override
	public boolean mouseClicked(double x, double y, int button) {
		if (button != GLFW.GLFW_MOUSE_BUTTON_RIGHT) return super.mouseClicked(x, y, button);
		onClose();
		return true;
	}

	private int octave() {
		if (held.contains(GLFW.GLFW_KEY_KP_ADD)) {
			return 2;
		}
		if (held.contains(GLFW.GLFW_KEY_KP_SUBTRACT)) {
			return 0;
		}
		return 1;
	}

	@Override
	public boolean keyPressed(int key, int scan, int modifiers) {
		boolean digit = key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_7;
		if (!digit && key != GLFW.GLFW_KEY_L && key != GLFW.GLFW_KEY_R
				&& key != GLFW.GLFW_KEY_KP_ADD && key != GLFW.GLFW_KEY_KP_SUBTRACT) {
			return super.keyPressed(key, scan, modifiers);
		}
		if (!held.add(key) || minecraft.gameMode == null) {
			return true;
		}
		if (digit) {
			int note = octave() * 7 + key - GLFW.GLFW_KEY_1;
			minecraft.gameMode.handleInventoryButtonClick(menu.containerId, note);
		} else {
			if (key == GLFW.GLFW_KEY_L || key == GLFW.GLFW_KEY_R) {
				int action = key == GLFW.GLFW_KEY_L ? GuzhengMenu.RECORD : GuzhengMenu.REPLAY;
				minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
			}
		}
		return true;
	}

	@Override
	public boolean keyReleased(int key, int scan, int modifiers) {
		return held.remove(key) || super.keyReleased(key, scan, modifiers);
	}

	@Override
	protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
	}

	@Override
	protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
		int center = imageWidth / 2;
		graphics.fill(0, 0, imageWidth, imageHeight, 0xF0381D19);
		graphics.fill(2, 2, imageWidth - 2, imageHeight - 2, 0xFF632C20);
		String status = menu.recording() ? "recording" : menu.playing() ? "playing" : "ready";
		graphics.drawCenteredString(font, Component.translatable(PREFIX + status, menu.count()), center, 9, 0xFFFFDE91);
		for (int i = 0; i < 7; i++) {
			int x = center + (i - 3) * 31;
			boolean down = held.contains(GLFW.GLFW_KEY_1 + i);
			graphics.fill(x - 13, 25, x + 13, 56, down ? 0xFFFFBF45 : 0xFFFFEAC3);
			graphics.drawCenteredString(font, Integer.toString(i + 1), x, 36, 0xFF46201A);
		}
		graphics.drawCenteredString(font, Component.translatable(PREFIX + "range", octave() + 3), center, 66, 0xFFFFEAC3);
		graphics.drawCenteredString(font, Component.translatable(PREFIX + "controls"), center, 86, 0xFFFFEAC3);
	}
}
