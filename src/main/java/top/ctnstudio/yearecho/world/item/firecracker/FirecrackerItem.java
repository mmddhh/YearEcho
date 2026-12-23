package top.ctnstudio.yearecho.world.item.firecracker;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.NotNull;
import top.ctnstudio.yearecho.world.item.decoration.IncenseItem;
import top.ctnstudio.yearecho.world.entity.firework.FirecrackerChainEntity;
import top.ctnstudio.yearecho.world.entity.projectile.firecracker.ThrownFirecracker;
import top.ctnstudio.yearecho.common.gameplay.firecracker.fuse.FuseState;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;
import top.ctnstudio.yearecho.registry.YearEchoItems;
import top.ctnstudio.yearecho.registry.YearEchoSounds;
import top.ctnstudio.yearecho.server.firecracker.FirecrackerScheduler;
import top.ctnstudio.yearecho.server.firecracker.PyroProgress;
import top.ctnstudio.yearecho.util.TimeUnits;
import top.ctnstudio.yearecho.util.firecracker.FirecrackerAdhesion;
import top.ctnstudio.yearecho.util.firecracker.FirecrackerTrajectoryUtil;
import top.ctnstudio.yearecho.util.firecracker.FuseIgnitionUtil;

@SuppressWarnings("deprecation")
public class FirecrackerItem extends FirecrackerPropItem {
	public static final double FULL_CHARGE_SECONDS = 1.0;
	public static final int FULL_CHARGE_TICKS = TimeUnits.secondsToTicks(FULL_CHARGE_SECONDS);
	static final double USE_SECONDS = 3600.0;
	static final int USE_TICKS = TimeUnits.secondsToTicks(USE_SECONDS);

	public FirecrackerItem(Item.Properties properties) {
		super(properties);
	}

	public static boolean isMatchCracker(ItemStack stack) {
		return stack.is(YearEchoItems.FIRECRACKER_MATCH.get());
	}

	public static boolean isThrowable(ItemStack stack) {
		return stack.getItem() instanceof FirecrackerItem || stack.is(YearEchoItems.FIRECRACKER_LARGE.get());
	}

	/**
	 * 已点燃的物品栈也包含在内，确保引信特效与到期结算识别同一组物品。
	 */
	public static boolean canLight(ItemStack stack) {
		return isThrowable(stack) || stack.is(YearEchoItems.FIRECRACKER_CHAIN.get());
	}

	public static EntityType<ThrownFirecracker> projectileType(ItemStack stack) {
		return stack.is(YearEchoItems.FIRECRACKER_LARGE.get())
				? YearEchoEntityTypes.FIRECRACKER_LARGE.get() : YearEchoEntityTypes.FIRECRACKER_NORMAL.get();
	}

	public static boolean igniteStack(ItemStack stack, Player player) {
		if (!canLight(stack) || stack.has(YearEchoDataComponents.FUSE.get())) {
			return false;
		}
		int duration = isMatchCracker(stack) ? FuseState.MATCH_CRACKER_DURATION : FuseState.STANDARD_DURATION;
		if (player.level() instanceof ServerLevel server) {
			stack.set(YearEchoDataComponents.FUSE.get(), FuseState.ignite(server, player.getUUID(), duration));
			FirecrackerChainEntity.startHeld(server, player, stack);
			YearEchoSounds.ignite(server, player);
			PyroProgress.lit(server, player.getUUID());
		} else {
			if (player.getAbilities().instabuild) {
				stack.set(YearEchoDataComponents.FUSE.get(), FuseState.igniteAt(player.level().getGameTime(), player.getUUID(), duration));
				player.playSound(YearEchoSounds.IGNITE.get(), 0.85F, 1.0F);
			}
		}
		return true;
	}

	static boolean igniteStackInGui(ItemStack stack, ItemStack source, Slot slot, ClickAction action, Player player) {
		if (action != ClickAction.SECONDARY || !FuseIgnitionUtil.canIgnite(stack, source)
				|| !slot.allowModification(player) || !igniteStack(stack, player)) {
			return false;
		}
		if (player.level() instanceof ServerLevel server) {
			if (slot.getItem() == stack && (slot.container instanceof BlockEntity || slot.container instanceof CompoundContainer)) {
				PyroProgress.containerRoute(server, stack);
			}
			if (IncenseItem.isLit(source)) {
				IncenseItem.litCracker(player);
			}
			consumeGuiIgniter(player, source);
			notifyGuiContainer(server, slot.container, player);
			player.containerMenu.broadcastChanges();
		}
		slot.setChanged();
		return true;
	}

	private static void notifyGuiContainer(ServerLevel server, Container container, Player player) {
		if (container instanceof BlockEntity blockEntity) {
			FirecrackerScheduler.containerChanged(server, blockEntity.getBlockPos(), blockEntity);
			return;
		}
		if (container instanceof CompoundContainer compound) {
			BlockPos origin = player.blockPosition();
			for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-6, -6, -6), origin.offset(6, 6, 6))) {
				if (!server.hasChunkAt(pos)) {
					continue;
				}
				BlockEntity blockEntity = server.getBlockEntity(pos);
				if (blockEntity instanceof Container candidate && compound.contains(candidate)) {
					FirecrackerScheduler.containerChanged(server, blockEntity.getBlockPos(), blockEntity);
				}
			}
		}
	}

	private static void consumeGuiIgniter(Player player, ItemStack igniter) {
		if (player.getAbilities().instabuild) {
			return;
		}
		if (igniter.is(Items.FIRE_CHARGE)) {
			igniter.shrink(1);
		} else {
			if (!IncenseItem.isLit(igniter) && igniter.isDamageableItem()) {
				int nextDamage = igniter.getDamageValue() + 1;
				if (nextDamage >= igniter.getMaxDamage()) {
					igniter.shrink(1);
				} else {
					igniter.setDamageValue(nextDamage);
				}
			}
		}
	}

	public static float throwSpeed(int chargeTicks) {
		return FirecrackerTrajectoryUtil.throwSpeed(chargeTicks);
	}

	static InteractionResultHolder<ItemStack> useInHand(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		boolean match = isMatchCracker(stack);
		InteractionHand ignitionHand = FuseIgnitionUtil.findIgnitionHand(player, hand);
		if (stack.has(YearEchoDataComponents.FUSE.get()) || (!match && ignitionHand == null)) {
			if (!isThrowable(stack)) {
				// 再次点击燃烧中的挂鞭时，不能触发另一只手的打火机。
				return ignitionHand == null ? InteractionResultHolder.pass(stack) : InteractionResultHolder.consume(stack);
			}
			player.startUsingItem(hand);
			return InteractionResultHolder.consume(stack);
		}
		ItemStack igniter = ignitionHand == null ? ItemStack.EMPTY : player.getItemInHand(ignitionHand);
		if (IncenseItem.isLit(igniter) && igniteStack(stack, player)) {
			IncenseItem.litCracker(player);
			player.containerMenu.broadcastChanges();
			return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
		}
		if (level instanceof ServerLevel server) {
			int duration = match ? FuseState.MATCH_CRACKER_DURATION : FuseState.STANDARD_DURATION;
			if (FuseIgnitionUtil.igniteInHand(server, player, hand, stack, duration)) {
				return InteractionResultHolder.fail(player.getItemInHand(hand));
			}
			if (!match && ignitionHand != null) {
				FuseIgnitionUtil.consumeIgniter(player, ignitionHand, igniter);
			}
		}
		return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
	}

	static void releaseThrow(ItemStack stack, Level level, LivingEntity user, int timeLeft) {
		if (!(level instanceof ServerLevel server) || !(user instanceof Player player)) {
			return;
		}
		InteractionHand hand = player.getUsedItemHand();
		if (player.getItemInHand(hand) != stack || !isThrowable(stack)) {
			return;
		}
		ThrownFirecracker thrown = new ThrownFirecracker(projectileType(stack), server);
		thrown.setOwner(player);
		thrown.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
		thrown.setItem(stack.copyWithCount(1));
		thrown.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F,
				FirecrackerTrajectoryUtil.throwSpeed(USE_TICKS - timeLeft), 0.0F);

		if (server.addFreshEntity(thrown)) {
			PyroProgress.lateThrow(server, stack, thrown, player.getUUID());
			FuseIgnitionUtil.consumeLaunched(player, stack);
			thrown.checkFuse(server);
		}
	}

	@Override
	public @NotNull Component getName(@NotNull ItemStack stack) {
		return FirecrackerAdhesion.isSticky(stack) ? Component.translatable(FirecrackerAdhesion.NAME) : super.getName(stack);
	}

	@Override
	public int getUseDuration(@NotNull ItemStack stack, @NotNull LivingEntity user) {
		return USE_TICKS;
	}

	@Override
	public @NotNull UseAnim getUseAnimation(@NotNull ItemStack stack) {
		return UseAnim.SPEAR;
	}

	@Override
	public void releaseUsing(
			@NotNull ItemStack stack,
			@NotNull Level level,
			@NotNull LivingEntity user,
			int timeLeft) {
		releaseThrow(stack, level, user, timeLeft);
	}
}
