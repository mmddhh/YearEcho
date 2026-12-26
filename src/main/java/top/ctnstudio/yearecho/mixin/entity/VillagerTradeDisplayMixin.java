package top.ctnstudio.yearecho.mixin.entity;

import net.minecraft.world.entity.ai.behavior.ShowTradesToPlayer;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.ctnstudio.yearecho.common.item.instrument.InstrumentItem;

@Mixin(ShowTradesToPlayer.class)
public abstract class VillagerTradeDisplayMixin {
	// Trade previews can already be running when the player hands over an instrument.
	@Inject(method = "clearHeldItem", at = @At("HEAD"), cancellable = true)
	private static void yearEcho$keepInstrument(Villager villager, CallbackInfo callback) {
		if (villager.getMainHandItem().getItem() instanceof InstrumentItem) callback.cancel();
	}

	@Inject(method = "displayAsHeldItem", at = @At("HEAD"), cancellable = true)
	private static void yearEcho$skipDisplay(Villager villager, ItemStack item, CallbackInfo callback) {
		if (villager.getMainHandItem().getItem() instanceof InstrumentItem) callback.cancel();
	}
}
