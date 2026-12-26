package top.ctnstudio.yearecho.util.server.firecracker;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.common.gameplay.firecracker.fuse.FuseState;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import top.ctnstudio.yearecho.registry.YearEchoItems;
import top.ctnstudio.yearecho.server.firecracker.FuseExposure;

public class FuseInventory {
	public static boolean has(ItemStack stack) {
		return stack.has(YearEchoDataComponents.FUSE.get());
	}

	public static @Nullable FuseState read(ItemStack stack) {
		return stack.get(YearEchoDataComponents.FUSE.get());
	}

	public static void write(ItemStack stack, FuseState fuse) {
		stack.set(YearEchoDataComponents.FUSE.get(), fuse);
	}

	public static void clear(ItemStack stack) {
		stack.remove(YearEchoDataComponents.FUSE.get());
	}

	public static boolean tickExposure(ServerLevel level, ServerPlayer player, int slot, ItemStack stack) {
		Inventory inventory = player.getInventory();
		boolean inHand = slot == inventory.selected || slot == Inventory.SLOT_OFFHAND;
		return inHand && !player.isSpectator() ? FuseExposure.tickStack(level, stack, player)
				: FuseExposure.clearEnvironmentExposure(stack);
	}

	public static boolean isChainSlot(ServerPlayer player, ItemStack stack) {
		return stack.is(YearEchoItems.FIRECRACKER_CHAIN.get());
	}
}
