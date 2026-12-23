package top.ctnstudio.yearecho.common.item.festival;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import top.ctnstudio.yearecho.common.gameplay.festival.FestivalProgress;
import top.ctnstudio.yearecho.registry.YearEchoItems;

public class ReunionFoodItem extends Item {
	public ReunionFoodItem(Properties properties) {
		super(properties);
	}

	private static void giveFortune(ServerPlayer player) {
		Item prize;
		MobEffectInstance blessing;
		switch (player.getRandom().nextInt(3)) {
			case 0 -> {
				prize = YearEchoItems.COPPER_COIN.get();
				blessing = new MobEffectInstance(MobEffects.LUCK, 1200);
			}
			case 1 -> {
				prize = YearEchoItems.CANDY.get();
				blessing = new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 600);
			}
			default -> {
				prize = YearEchoItems.RED_DATE.get();
				blessing = new MobEffectInstance(MobEffects.REGENERATION, 200);
			}
		}
		player.addEffect(blessing);
		player.displayClientMessage(Component.translatable("message.yearecho.dumpling.fortune",
				prize.getDefaultInstance().getHoverName(), Component.translatable(blessing.getDescriptionId())), true);
	}

	@Override
	public UseAnim getUseAnimation(ItemStack stack) {
		return this == YearEchoItems.GINGER_COLA.get() ? UseAnim.DRINK : super.getUseAnimation(stack);
	}

	@Override
	public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
		ItemStack remaining = super.finishUsingItem(stack, level, user);
		if (user instanceof ServerPlayer player) {
			if (this == YearEchoItems.DUMPLING.get()) {
				giveFortune(player);
				FestivalProgress.trigger(player, "dumpling_luck");
			} else {
				if (this == YearEchoItems.TANGYUAN.get() || this == YearEchoItems.YUANXIAO.get()) {
					FestivalProgress.trigger(player, "eat_yuanxiao");
				}
			}
		}
		return remaining;
	}
}
