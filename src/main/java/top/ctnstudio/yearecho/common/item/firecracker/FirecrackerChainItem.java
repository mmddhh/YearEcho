package top.ctnstudio.yearecho.common.item.firecracker;

import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import top.ctnstudio.yearecho.common.entity.firework.FirecrackerChainEntity;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;

public final class FirecrackerChainItem extends FirecrackerPropItem {
	public FirecrackerChainItem(Properties properties) {
		super(properties);
	}

	public static int capacity() {
		return FirecrackerChainEntity.STRING_CRACKER_COUNT;
	}

	public static int remaining(ItemStack stack) {
		return Math.clamp(stack.getOrDefault(YearEchoDataComponents.FIRECRACKER_CHAIN_REMAINING, capacity()), 1, capacity());
	}

	public static int popped(ItemStack stack) {
		return capacity() - remaining(stack);
	}

	public static void setRemaining(ItemStack stack, int count) {
		// 完整挂鞭省略剩余响数组件，使其能与新制的挂鞭堆叠。
		if (count >= capacity()) {
			stack.remove(YearEchoDataComponents.FIRECRACKER_CHAIN_REMAINING);
			return;
		}
		stack.set(YearEchoDataComponents.FIRECRACKER_CHAIN_REMAINING, Math.max(1, count));
	}

	@Override
	public boolean isBarVisible(ItemStack stack) {
		return remaining(stack) < capacity() && !stack.has(YearEchoDataComponents.FUSE);
	}

	@Override
	public int getBarWidth(ItemStack stack) {
		return Math.max(1, Math.round(13F * remaining(stack) / capacity()));
	}

	@Override
	public int getBarColor(ItemStack stack) {
		return Mth.hsvToRgb(remaining(stack) / (3F * capacity()), 1, 1);
	}

	@Override
	public boolean shouldCauseReequipAnimation(ItemStack previous, ItemStack current, boolean changedSlot) {
		if (!changedSlot && previous.is(this) && current.is(this) && remaining(previous) != remaining(current)) {
			return false;
		}
		return super.shouldCauseReequipAnimation(previous, current, changedSlot);
	}
}
