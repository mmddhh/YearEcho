package top.ctnstudio.yearecho.mixin.client;

import top.ctnstudio.yearecho.client.instrument.ClientEventHandler;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
	@Shadow
	public Options options;

	@Redirect(method = "handleKeybinds", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/KeyMapping;consumeClick()Z"))
	private boolean yearEchoInstrument$handleHotbarKey(KeyMapping mapping) {
		if (ClientEventHandler.isPerforming()) {
			for (KeyMapping hotbarKey : options.keyHotbarSlots) {
				if (mapping == hotbarKey) {
					while (mapping.consumeClick()) {
						// Drain vanilla hotbar presses while the keys play notes.
					}
					return false;
				}
			}
		}
		return mapping.consumeClick();
	}
}
