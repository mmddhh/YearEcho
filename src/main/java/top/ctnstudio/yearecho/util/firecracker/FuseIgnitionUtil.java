package top.ctnstudio.yearecho.util.firecracker;

import net.minecraft.world.phys.AABB;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.world.item.decoration.IncenseItem;
import top.ctnstudio.yearecho.world.entity.firework.FirecrackerChainEntity;
import top.ctnstudio.yearecho.world.entity.firework.FireworkCarrierEntity;
import top.ctnstudio.yearecho.world.entity.projectile.firecracker.ThrownFirecracker;
import top.ctnstudio.yearecho.world.item.firework.LongFireworkTubeItem;
import top.ctnstudio.yearecho.common.firework.ShowItems;
import top.ctnstudio.yearecho.common.gameplay.firecracker.fuse.FuseState;
import top.ctnstudio.yearecho.world.item.firecracker.FirecrackerItem;
import top.ctnstudio.yearecho.world.item.firecracker.SnapCrackerItem;
import top.ctnstudio.yearecho.world.item.firecracker.SparklerItem;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import top.ctnstudio.yearecho.registry.YearEchoItemTags;
import top.ctnstudio.yearecho.registry.YearEchoItems;
import top.ctnstudio.yearecho.registry.YearEchoSounds;
import top.ctnstudio.yearecho.server.firecracker.PyroProgress;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;
import top.ctnstudio.yearecho.common.collision.OrientedBox;

@SuppressWarnings("deprecation")
public class FuseIgnitionUtil {
	public static boolean isInLavaHazard(ServerLevel server, Entity entity) {
		if (entity.isInLava()) {
			return true;
		}
		BlockPos feet = entity.blockPosition();
		if (server.hasChunkAt(feet) && server.getFluidState(feet).is(FluidTags.LAVA)) {
			return true;
		}
		BlockPos center = BlockPos.containing(entity.getBoundingBox().getCenter());
		return server.hasChunkAt(center) && server.getFluidState(center).is(FluidTags.LAVA);
	}

	public static boolean isTouchingFireHazard(ServerLevel server, Entity entity) {
		if (entity.isOnFire()) {
			return true;
		}
		BlockPos feet = entity.blockPosition();
		boolean incense = entity instanceof ThrownFirecracker || entity instanceof FireworkCarrierEntity
				|| entity instanceof FirecrackerChainEntity
				|| entity instanceof ItemEntity drop && FirecrackerItem.canLight(drop.getItem());
		if (isFireHazardBlock(server, feet, incense) || isFireHazardBlock(server, feet.below(), incense)) {
			return true;
		}
		BlockPos under = BlockPos.containing(entity.getX(), entity.getBoundingBox().minY - 0.05, entity.getZ());
		if (!under.equals(feet) && !under.equals(feet.below()) && isFireHazardBlock(server, under, incense)) {
			return true;
		}
		if (!incense) {
			return false;
		}
		var bounds = entity.getBoundingBox();
		if (bounds.minX >= feet.getX() && bounds.maxX <= feet.getX() + 1
				&& bounds.minZ >= feet.getZ() && bounds.maxZ <= feet.getZ() + 1
				&& bounds.minY >= feet.getY() && bounds.maxY <= feet.getY() + 1) {
			return false;
		}
		for (var pos : BlockPos.betweenClosed(BlockPos.containing(bounds.minX, bounds.minY, bounds.minZ),
				BlockPos.containing(bounds.maxX, bounds.maxY, bounds.maxZ))) {
			if (pos.equals(feet) || !server.hasChunkAt(pos)) {
				continue;
			}
			var state = server.getBlockState(pos);
			if (!IncenseItem.isSource(state)) {
				continue;
			}
			var shape = state.getShape(server, pos);
			if (!shape.isEmpty() && EntityContactBoxes.at(entity).intersects(OrientedBox.fromAabb(shape.bounds().move(pos)))) {
				return true;
			}
		}
		return false;
	}

	public static boolean sectionHazard(ServerLevel server, AABB bounds) {
		for (var pos : BlockPos.betweenClosed(BlockPos.containing(bounds.minX, bounds.minY - 0.01, bounds.minZ),
				BlockPos.containing(bounds.maxX, bounds.maxY, bounds.maxZ))) {
			if (server.hasChunkAt(pos) && (server.getFluidState(pos).is(FluidTags.LAVA)
					|| isFireHazardBlock(server, pos, true))) return true;
		}
		return false;
	}

	private static boolean isFireHazardBlock(ServerLevel server, BlockPos pos, boolean incense) {
		if (!server.hasChunkAt(pos)) {
			return false;
		}
		BlockState state = server.getBlockState(pos);
		if ((incense && IncenseItem.isSource(state)) || state.getBlock() instanceof BaseFireBlock) {
			return true;
		}
		return state.getBlock() instanceof CampfireBlock
				&& state.hasProperty(CampfireBlock.LIT)
				&& state.getValue(CampfireBlock.LIT);
	}

	public static @Nullable InteractionHand findIgnitionHand(Player player, InteractionHand itemHand) {
		InteractionHand ignitionHand = itemHand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
		return canIgnite(player.getItemInHand(itemHand), player.getItemInHand(ignitionHand)) ? ignitionHand : null;
	}

	public static boolean canIgnite(ItemStack target, ItemStack source) {
		if (target.getItem() instanceof SnapCrackerItem || ShowItems.isSpentTube(target)) {
			return false;
		}
		if (IncenseItem.isLit(source)) {
			return FirecrackerItem.canLight(target) || target.getItem() instanceof SparklerItem
					|| target.getItem() instanceof LongFireworkTubeItem || target.getItem() instanceof IncenseItem;
		}
		return isIgniter(source);
	}

	public static boolean isIgniter(ItemStack stack) {
		if (stack.getItem() instanceof IncenseItem) {
			return IncenseItem.isLit(stack);
		}
		return stack.is(YearEchoItemTags.IGNITERS);
	}

	public static void consumeLaunched(Player player, ItemStack stack) {
		if (!player.getAbilities().instabuild || stack.has(YearEchoDataComponents.FUSE.get())) {
			stack.shrink(1);
		}
	}

	public static void consumeIgniter(Player player, InteractionHand hand, ItemStack stack) {
		if (player.getAbilities().instabuild) {
			return;
		}
		if (stack.isDamageableItem() && stack.is(YearEchoItemTags.IGNITERS)) {
			EquipmentSlot slot = hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
			stack.hurtAndBreak(1, player, slot);
		} else {
			if (stack.is(Items.FIRE_CHARGE)) {
				stack.shrink(1);
			}
		}
	}

	public static boolean igniteInHand(
			ServerLevel server,
			Player player,
			InteractionHand hand,
			ItemStack stack,
			int duration) {
		ItemStack lit = stack.copyWithCount(1);
		FuseState fuse = stack.getItem() instanceof SparklerItem ? SparklerItem.resume(lit, server, player)
				: FuseState.ignite(server, player.getUUID(), duration);
		lit.set(YearEchoDataComponents.FUSE.get(), fuse);
		if (stack.getCount() > 1 && !canReturnRemainder(player.getInventory(), stack)) {
			if (lit.is(YearEchoItems.FIRECRACKER_CHAIN.get())) {
				FirecrackerChainEntity.burnSingle(server, player, hand, lit);
			} else {
				ItemEntity drop = new ItemEntity(server, player.getX(), player.getY(), player.getZ(), lit);
				drop.setDefaultPickUpDelay();
				if (!server.addFreshEntity(drop)) {
					return true;
				}
			}
			stack.shrink(1);
		} else {
			stack.shrink(1);
			player.setItemInHand(hand, lit);
			FirecrackerChainEntity.startHeld(server, player, lit);
			returnUnlitRemainder(player.getInventory(), stack);
		}
		if (FirecrackerItem.canLight(lit)) {
			PyroProgress.lit(server, player.getUUID());
		}
		YearEchoSounds.ignite(server, player);
		return false;
	}

	private static boolean canReturnRemainder(Inventory inventory, ItemStack stack) {
		if (inventory.getFreeSlot() >= 0) {
			return true;
		}
		int needed = stack.getCount() - 1;
		for (ItemStack target : inventory.items) {
			if (target != stack && ItemStack.isSameItemSameComponents(target, stack)) {
				needed -= Math.max(0, target.getMaxStackSize() - target.getCount());
			}
		}
		return needed <= 0;
	}

	private static void returnUnlitRemainder(Inventory inventory, ItemStack remainder) {
		for (ItemStack target : inventory.items) {
			if (remainder.isEmpty()) {
				return;
			}
			if (ItemStack.isSameItemSameComponents(target, remainder)) {
				int moved = Math.clamp(target.getMaxStackSize() - target.getCount(), 0, remainder.getCount());
				target.grow(moved);
				remainder.shrink(moved);
			}
		}
		int freeSlot = inventory.getFreeSlot();
		if (!remainder.isEmpty() && freeSlot >= 0) {
			inventory.setItem(freeSlot, remainder.copy());
			remainder.setCount(0);
		}
	}
}
