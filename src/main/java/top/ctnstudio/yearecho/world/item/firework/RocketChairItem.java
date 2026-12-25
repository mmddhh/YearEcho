package top.ctnstudio.yearecho.world.item.firework;

import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;
import top.ctnstudio.yearecho.world.entity.firework.RocketChairEngine;
import top.ctnstudio.yearecho.world.entity.firework.RocketChairEntity;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;

import java.util.List;

public class RocketChairItem extends Item implements GeoItem {
	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
	private final boolean bamboo;

	public RocketChairItem(boolean bamboo) {
		super(new Properties().stacksTo(1).component(YearEchoDataComponents.ROCKET_CHAIR_FUEL.get(), 0F));
		this.bamboo = bamboo;
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return cache;
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {}

	private static float fuel(ItemStack stack) {
		return stack.getOrDefault(YearEchoDataComponents.ROCKET_CHAIR_FUEL.get(), 0F);
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		var level = context.getLevel();
		var stack = context.getItemInHand();
		var point = context.getClickLocation();
		var chair = new RocketChairEntity(YearEchoEntityTypes.ROCKET_CHAIR.get(), level);
		chair.moveTo(point.x, point.y, point.z, context.getRotation(), 0);
		if (!level.noCollision(chair) || !level.isUnobstructed(chair)) return InteractionResult.FAIL;
		if (!level.isClientSide) {
			chair.place(bamboo, fuel(stack));
			if (!level.addFreshEntity(chair)) return InteractionResult.FAIL;
			stack.consume(1, context.getPlayer());
		}
		return InteractionResult.sidedSuccess(level.isClientSide);
	}

	@Override
	public boolean isBarVisible(ItemStack stack) {
		return fuel(stack) < 100;
	}

	@Override
	public int getBarWidth(ItemStack stack) {
		return Mth.ceil(13 * fuel(stack) / 100);
	}

	@Override
	public int getBarColor(ItemStack stack) {
		return 0xffbc39;
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
		lines.add(Component.translatable("tooltip.yearecho.rocket_chair.fuel", Mth.ceil(fuel(stack) * RocketChairEngine.CAPACITY_SECONDS / 100), RocketChairEngine.CAPACITY_SECONDS));
	}
}
