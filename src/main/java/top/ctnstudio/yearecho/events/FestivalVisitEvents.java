package top.ctnstudio.yearecho.events;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ai.gossip.GossipType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.entity.festival.FestivalChild;
import top.ctnstudio.yearecho.common.gameplay.festival.FestivalProgress;
import top.ctnstudio.yearecho.common.gameplay.festival.FestivalTrade;
import top.ctnstudio.yearecho.common.item.festival.RedEnvelopeItem;
import top.ctnstudio.yearecho.registry.YearEchoItems;

@EventBusSubscriber(modid = YearEcho.MOD_ID)
public final class FestivalVisitEvents {
	@SubscribeEvent
	public static void visit(PlayerInteractEvent.EntityInteract event) {
		if (!(event.getTarget() instanceof Villager villager) || villager.isBaby() || !villager.isAlive()
				|| event.getEntity().isSpectator() || !event.getItemStack().is(YearEchoItems.RED_ENVELOPE.get())
				|| !RedEnvelopeItem.sealed(event.getItemStack())) {
			return;
		}
		event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide()));
		event.setCanceled(true);
		if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive() || villager.isTrading()
				|| villager.isSleeping() || RedEnvelopeItem.gift(event.getItemStack()).isEmpty()) {
			return;
		}
		var data = player.getPersistentData();
		var saved = data.getCompound(Player.PERSISTED_NBT_TAG);
		long now = player.level().getGameTime();
		if (saved.getLong(FestivalTrade.DISCOUNT_UNTIL) > now) {
			player.sendSystemMessage(Component.translatable("message.yearecho.envelope.visited"));
			return;
		}
		saved.putLong(FestivalTrade.DISCOUNT_UNTIL, now + 24000L);
		data.put(Player.PERSISTED_NBT_TAG, saved);
		event.getItemStack().shrink(1);
		villager.getGossips().add(player.getUUID(), GossipType.MINOR_POSITIVE, 25);
		player.getInventory().placeItemBackInInventory(new ItemStack(YearEchoItems.COPPER_COIN.get(), 3));
		player.sendSystemMessage(Component.translatable("message.yearecho.envelope.thanks"));
		FestivalProgress.trigger(player, "red_envelope_visit");
		FestivalChild.visit(villager);
	}
}
