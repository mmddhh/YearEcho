package top.ctnstudio.yearecho.network.instrument;

import top.ctnstudio.yearecho.common.item.instrument.InstrumentItem;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

public final class VillagerInstruments {
	public static void interactAt(PlayerInteractEvent.EntityInteractSpecific event) {
		if (event.getTarget() instanceof Villager villager && transfer(event.getEntity(), villager, event.getItemStack())) {
			event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide()));
			event.setCanceled(true);
		}
	}

	public static void interact(PlayerInteractEvent.EntityInteract event) {
		if (event.getTarget() instanceof Villager villager && transfer(event.getEntity(), villager, event.getItemStack())) {
			event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide()));
			event.setCanceled(true);
		}
	}

	private static boolean transfer(Player player, Villager villager, ItemStack held) {
		if (!villager.isAlive() || player.isSpectator()) return false;
		ItemStack equipped = villager.getMainHandItem();
		boolean give = equipped.isEmpty() && held.getItem() instanceof InstrumentItem;
		boolean take = player.isShiftKeyDown() && held.isEmpty() && equipped.getItem() instanceof InstrumentItem;
		if (!give && !take) return false;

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
		return true;
	}
}
