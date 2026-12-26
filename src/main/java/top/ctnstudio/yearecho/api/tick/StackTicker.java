package top.ctnstudio.yearecho.api.tick;

import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

import java.util.function.Consumer;

/** 把物品更新逻辑应用到容器、菜单光标或掉落物。 */
@FunctionalInterface
public interface StackTicker {
	/** 通过 replace 写回替代物品，返回本次处理是否生效。 */
	boolean tick(ItemStack current, Consumer<ItemStack> replace);

	/** 更新容器槽位，替换时通知容器数据已变化。 */
	default boolean tickSlot(Container inventory, int slot) {
		return tick(inventory.getItem(slot), replacement -> {
			inventory.setItem(slot, replacement);
			inventory.setChanged();
		});
	}

	/** 更新菜单光标正在携带的物品。 */
	default boolean tickCarried(AbstractContainerMenu menu) {
		return tick(menu.getCarried(), menu::setCarried);
	}

	/** 跳过已移除的掉落物，替换为空栈时移除实体。 */
	default boolean tickDrop(ItemEntity drop) {
		return !drop.isRemoved() && tick(drop.getItem(), replacement -> {
			if (replacement.isEmpty()) {
				drop.discard();
			} else {
				drop.setItem(replacement);
			}
		});
	}
}
