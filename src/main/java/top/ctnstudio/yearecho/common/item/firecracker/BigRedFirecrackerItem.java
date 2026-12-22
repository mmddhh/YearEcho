package top.ctnstudio.yearecho.common.item.firecracker;

import net.minecraft.core.Direction;
import net.neoforged.neoforge.common.Tags;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import top.ctnstudio.yearecho.common.entity.firecracker.BigRedFirecracker;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

public final class BigRedFirecrackerItem extends Item {
	public BigRedFirecrackerItem(Properties properties) {
		super(properties);
	}

	public static int remaining(ItemStack stack) {
		return Math.clamp(stack.getOrDefault(YearEchoDataComponents.BIG_RED_FIRECRACKER_REMAINING, BigRedFirecracker.CAPACITY),
				1, BigRedFirecracker.CAPACITY);
	}

	public static void setRemaining(ItemStack stack, int count) {
		if (count >= BigRedFirecracker.CAPACITY) {
			stack.remove(YearEchoDataComponents.BIG_RED_FIRECRACKER_REMAINING);
		} else {
			stack.set(YearEchoDataComponents.BIG_RED_FIRECRACKER_REMAINING, count);
		}
	}

	public static void clearRemaining(ItemStack stack) {
		stack.remove(YearEchoDataComponents.BIG_RED_FIRECRACKER_REMAINING);
	}

	@Override
	public boolean shouldCauseReequipAnimation(ItemStack previous, ItemStack current, boolean changedSlot) {
		if (!changedSlot && previous.is(this) && current.is(this) && (previous.has(YearEchoDataComponents.BIG_RED_FIRECRACKER_REMAINING)
				|| current.has(YearEchoDataComponents.BIG_RED_FIRECRACKER_REMAINING))) {
			return false;
		}
		return super.shouldCauseReequipAnimation(previous, current, changedSlot);
	}

	@Override
	public boolean isBarVisible(@NotNull ItemStack stack) {
		return remaining(stack) < BigRedFirecracker.CAPACITY;
	}

	@Override
	public int getBarWidth(@NotNull ItemStack stack) {
		return Math.max(1, Math.round(13F * remaining(stack) / BigRedFirecracker.CAPACITY));
	}

	@Override
	public int getBarColor(@NotNull ItemStack stack) {
		return Mth.hsvToRgb(remaining(stack) / (3F * BigRedFirecracker.CAPACITY), 1, 1);
	}

	@Override
	public @NotNull InteractionResult useOn(@NotNull UseOnContext context) {
		Player player = context.getPlayer();
		if (player == null || player.isSpectator()) {
			return InteractionResult.PASS;
		}
		BigRedFirecracker active = BigRedFirecracker.pulledBy(player);
		if (active != null) {
			return active.interact(player, context.getHand());
		}
		Level level = context.getLevel();
		ItemStack stack = context.getItemInHand();
		Vec3 normal = Vec3.atLowerCornerOf(context.getClickedFace().getNormal());
		Vec3 origin = context.getClickLocation().add(normal.scale(BigRedFirecracker.HEIGHT * 0.5));
		BlockPos pos = BlockPos.containing(origin);
		if (stack.isEmpty() || !player.mayBuild() || !level.isInWorldBounds(pos) || !level.hasChunkAt(pos)
				|| !level.mayInteract(player, pos) || !player.mayUseItemAt(pos, context.getClickedFace(), stack)) {
			return InteractionResult.FAIL;
		}
		BlockPos pin = context.getClickedFace() != Direction.UP && player.getOffhandItem().is(Tags.Items.SLIME_BALLS)
				? context.getClickedPos() : null;
		if (level instanceof ServerLevel server && !BigRedFirecracker.place(server, player, context.getHand(), origin, pin)) {
			return InteractionResult.FAIL;
		}
		return InteractionResult.sidedSuccess(level.isClientSide);
	}

	@Override
	public @NotNull InteractionResultHolder<ItemStack> use(@NotNull Level level, Player player, @NotNull InteractionHand hand) {
		BigRedFirecracker active = BigRedFirecracker.pulledBy(player);
		if (active != null) {
			return new InteractionResultHolder<>(active.interact(player, hand), player.getItemInHand(hand));
		}
		return InteractionResultHolder.pass(player.getItemInHand(hand));
	}
}
