package top.ctnstudio.yearecho.common.inventory;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import top.ctnstudio.yearecho.common.item.festival.RedEnvelopeItem;
import top.ctnstudio.yearecho.registry.EnvelopeMenus;
import top.ctnstudio.yearecho.registry.YearEchoItems;

public class RedEnvelopeMenu extends AbstractContainerMenu {
	public static final int MAX_WISH = 64;
	private final SimpleContainer gift = new SimpleContainer(1);
	private final InteractionHand hand;
	private final ItemStack blank;

	public RedEnvelopeMenu(int id, Inventory inventory) {
		this(id, inventory, InteractionHand.MAIN_HAND);
	}

	public RedEnvelopeMenu(int id, Inventory inventory, InteractionHand hand) {
		super(EnvelopeMenus.RED_ENVELOPE.get(), id);
		this.hand = hand;
		blank = inventory.player.getItemInHand(hand);
		addSlot(new Slot(gift, 0, 14, 49) {
			@Override
			public boolean mayPlace(ItemStack stack) {
				return RedEnvelopeItem.accepts(stack);
			}
		});
		for (int row = 0; row < 4; row++) {
			for (int column = 0; column < 9; column++) {
				int slot = row == 3 ? column : 9 + row * 9 + column;
				addSlot(new Slot(inventory, slot, 8 + column * 18, row == 3 ? 142 : 84 + row * 18));
			}
		}
	}

	@Override
	public boolean stillValid(Player player) {
		return player.isAlive() && !player.isSpectator() && player.getItemInHand(hand) == blank
				&& blank.is(YearEchoItems.RED_ENVELOPE.get()) && !RedEnvelopeItem.sealed(blank);
	}

	public void seal(ServerPlayer player, String wish) {
		ItemStack contents = gift.getItem(0);
		if (player.containerMenu != this || !stillValid(player) || !RedEnvelopeItem.accepts(contents)
				|| wish.length() > MAX_WISH || wish.chars().anyMatch(c -> Character.isISOControl(c) || c == 167)) {
			return;
		}
		ItemStack sealed = RedEnvelopeItem.seal(blank, contents, wish.strip());
		gift.removeItemNoUpdate(0);
		// 即使背包已满，也要让礼物留在手中。
		player.setItemInHand(hand, sealed);
		blank.shrink(1);
		if (!blank.isEmpty()) {
			player.getInventory().placeItemBackInInventory(blank);
		}
		player.closeContainer();
	}

	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		Slot source = getSlot(index);
		ItemStack stack = source.getItem();
		if (stack.isEmpty() || stack == blank) {
			return ItemStack.EMPTY;
		}
		ItemStack before = stack.copy();
		if (index == 0) {
			if (!moveItemStackTo(stack, 1, slots.size(), true)) {
				return ItemStack.EMPTY;
			}
		} else {
			if (!RedEnvelopeItem.accepts(stack) || !moveItemStackTo(stack, 0, 1, false)) {
				return ItemStack.EMPTY;
			}
		}
		if (stack.isEmpty()) {
			source.set(ItemStack.EMPTY);
		} else {
			source.setChanged();
		}
		source.onTake(player, stack);
		return before;
	}

	@Override
	public void removed(Player player) {
		super.removed(player);
		if (player instanceof ServerPlayer) {
			clearContainer(player, gift);
		}
	}
}
