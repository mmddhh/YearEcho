package top.ctnstudio.yearecho.network.instrument;

import top.ctnstudio.yearecho.common.item.instrument.InstrumentItem;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

public final class VillagerInstruments {
	public static void interact(PlayerInteractEvent.EntityInteract event) {
		if (!(event.getTarget() instanceof Villager villager) || !villager.isAlive()) return;
		var player = event.getEntity();
		ItemStack held = event.getItemStack();
		ItemStack equipped = villager.getMainHandItem();
		boolean give = equipped.isEmpty() && held.getItem() instanceof InstrumentItem;
		boolean take = player.isShiftKeyDown() && held.isEmpty() && equipped.getItem() instanceof InstrumentItem;
		if (!give && !take) return;

		var level = player.level();
		if (!level.isClientSide()) {
			if (give) {
				villager.setItemSlot(EquipmentSlot.MAINHAND, held.copyWithCount(1));
				villager.setDropChance(EquipmentSlot.MAINHAND, 2.0F);
				if (!player.getAbilities().instabuild) held.shrink(1);
			} else {
				villager.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
				villager.setDropChance(EquipmentSlot.MAINHAND, 0.085F);
				player.getInventory().add(equipped);
				if (!equipped.isEmpty()) player.drop(equipped, false);
			}
		}
		event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide()));
		event.setCanceled(true);
	}
}
