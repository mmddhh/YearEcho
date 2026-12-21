package top.ctnstudio.yearecho.common.item.firecracker;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;

public final class LargeFirecrackerItem extends Item {
	public LargeFirecrackerItem(Properties properties) {
		super(properties);
	}

	@Override
	public @NotNull InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		return FirecrackerItem.useInHand(level, player, hand);
	}

	@Override
	public boolean overrideOtherStackedOnMe(ItemStack stack, ItemStack other, Slot slot, ClickAction action,
	                                        Player player, SlotAccess access) {
		return FirecrackerItem.igniteStackInGui(stack, other, slot, action, player);
	}

	@Override
	public boolean overrideStackedOnOther(ItemStack stack, Slot slot, ClickAction action, Player player) {
		return FirecrackerItem.igniteStackInGui(stack, slot.getItem(), slot, action, player);
	}

	@Override
	public int getUseDuration(ItemStack stack, LivingEntity user) {
		return FirecrackerItem.USE_TICKS;
	}

	@Override
	public @NotNull UseAnim getUseAnimation(ItemStack stack) {
		return UseAnim.SPEAR;
	}

	@Override
	public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int timeLeft) {
		FirecrackerItem.releaseThrow(stack, level, user, timeLeft);
	}
}
