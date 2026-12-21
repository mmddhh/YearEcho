package top.ctnstudio.yearecho.events;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.gameplay.festival.FestivalProgress;
import top.ctnstudio.yearecho.registry.YearEchoBlocks;
import top.ctnstudio.yearecho.registry.YearEchoItems;

@EventBusSubscriber(modid = YearEcho.MOD_ID)
public final class FestivalOfferingEvents {
	private static final int BLESSING_DURATION_TICKS = 200;

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void offerKitchenGodCandy(PlayerInteractEvent.RightClickBlock event) {
		if (event.getEntity().isSpectator() || !event.getItemStack().is(YearEchoItems.KITCHEN_GOD_CANDY.get())) {
			return;
		}
		var target = event.getLevel().getBlockState(event.getPos());
		if (!target.is(Blocks.SMOKER) && !target.is(YearEchoBlocks.KITCHEN_GOD_ALTAR.get())) {
			return;
		}
		event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide()));
		event.setCanceled(true);
		if (!(event.getEntity() instanceof ServerPlayer player)) {
			return;
		}
		if (FestivalProgress.hasCompleted(player, FestivalProgress.KITCHEN_GOD_BLESSING)) {
			player.displayClientMessage(Component.translatable("message.yearecho.offering.already_blessed"), true);
			return;
		}
		if (!FestivalProgress.hasCompleted(player, FestivalProgress.LABA_PREP)) {
			player.displayClientMessage(Component.translatable("message.yearecho.offering.prepare_first"), true);
			return;
		}
		FestivalProgress.trigger(player, "kitchen_god_blessing");
		if (FestivalProgress.hasCompleted(player, FestivalProgress.KITCHEN_GOD_BLESSING)) {
			if (!player.getAbilities().instabuild) {
				event.getItemStack().shrink(1);
			}
			player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, BLESSING_DURATION_TICKS));
			player.displayClientMessage(Component.translatable("message.yearecho.offering.blessed"), true);
		}
	}
}
