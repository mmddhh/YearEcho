package top.ctnstudio.yearecho.util.firecracker;

import net.minecraft.world.item.ItemStack;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;

public final class FirecrackerAdhesion {
	public static final String NAME = "item.yearecho.sticky_firecracker";

	private FirecrackerAdhesion() {
	}

	public static boolean isSticky(ItemStack stack) {
		return Boolean.TRUE.equals(stack.get(YearEchoDataComponents.STICKY.get()));
	}

	public static ItemStack apply(ItemStack stack) {
		if (stack.isEmpty()) {
			return ItemStack.EMPTY;
		}
		ItemStack result = stack.copyWithCount(1);
		result.set(YearEchoDataComponents.STICKY.get(), true);
		return result;
	}
}
