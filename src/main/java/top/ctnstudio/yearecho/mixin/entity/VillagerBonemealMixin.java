package top.ctnstudio.yearecho.mixin.entity;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.UseBonemeal;
import net.minecraft.world.entity.npc.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.ctnstudio.yearecho.common.item.instrument.InstrumentItem;

@Mixin(UseBonemeal.class)
public abstract class VillagerBonemealMixin {
	@Inject(method = "checkExtraStartConditions(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/npc/Villager;)Z",
			at = @At("HEAD"), cancellable = true)
	private void yearEcho$keepInstrument(ServerLevel level, Villager villager, CallbackInfoReturnable<Boolean> callback) {
		if (villager.getMainHandItem().getItem() instanceof InstrumentItem) callback.setReturnValue(false);
	}
}
