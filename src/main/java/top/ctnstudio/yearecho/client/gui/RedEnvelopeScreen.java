package top.ctnstudio.yearecho.client.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.inventory.RedEnvelopeMenu;
import top.ctnstudio.yearecho.network.serverbound.SealEnvelopePayload;

public final class RedEnvelopeScreen extends AbstractContainerScreen<RedEnvelopeMenu> {
	private EditBox wish;
	private Button seal;

	public RedEnvelopeScreen(RedEnvelopeMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title);
	}

	@Override
	protected void init() {
		super.init();
		Component hint = Component.translatable("screen.yearecho.envelope.wish");
		String previous = wish == null ? "" : wish.getValue();
		wish = addRenderableWidget(new EditBox(font, leftPos + 9, topPos + 22, 158, 18, hint));
		wish.setMaxLength(RedEnvelopeMenu.MAX_WISH);
		wish.setHint(hint);
		wish.setValue(previous);
		seal = addRenderableWidget(Button.builder(Component.translatable("screen.yearecho.envelope.seal"),
						button -> PacketDistributor.sendToServer(new SealEnvelopePayload(menu.containerId, wish.getValue())))
				.bounds(leftPos + 99, topPos + 47, 68, 20).build());
		seal.active = menu.getSlot(0).hasItem();
	}

	@Override
	protected void containerTick() {
		seal.active = menu.getSlot(0).hasItem();
	}

	@Override
	public boolean keyPressed(int key, int scan, int modifiers) {
		if (wish.isFocused() && key != GLFW.GLFW_KEY_ESCAPE) {
			wish.keyPressed(key, scan, modifiers);
			return true;
		}
		return super.keyPressed(key, scan, modifiers);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		renderTooltip(graphics, mouseX, mouseY);
	}

	@Override
	protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
		graphics.blit(YearEcho.id("textures/gui/red_envelope.png"), leftPos, topPos, 0, 0, 176, 166, 176, 166);
		for (var slot : menu.slots) {
			int x = leftPos + slot.x;
			int y = topPos + slot.y;
			graphics.fill(x - 1, y - 1, x + 17, y + 17, 0xff8b4829);
			graphics.fill(x, y, x + 16, y + 16, 0xffffe5ae);
		}
		graphics.drawString(font, Component.translatable("screen.yearecho.envelope.gift"),
				leftPos + 37, topPos + 53, 0xff622510, false);
	}
}
