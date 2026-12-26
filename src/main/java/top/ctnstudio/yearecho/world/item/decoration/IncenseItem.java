package top.ctnstudio.yearecho.world.item.decoration;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import top.ctnstudio.yearecho.common.gameplay.festival.FestivalProgress;
import top.ctnstudio.yearecho.world.block.decoration.ClusterLantern;
import top.ctnstudio.yearecho.world.block.decoration.FestivalFixture;
import top.ctnstudio.yearecho.world.item.festival.LanternRiddleItem;
import top.ctnstudio.yearecho.world.item.firecracker.FirecrackerItem;
import top.ctnstudio.yearecho.world.item.firecracker.LighterItem;
import top.ctnstudio.yearecho.world.item.firecracker.SparklerItem;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import top.ctnstudio.yearecho.util.firecracker.FuseIgnitionUtil;

public class IncenseItem extends BlockItem {
	public IncenseItem(Block block, Properties properties) {
		super(block, properties);
	}

	public static boolean isLit(ItemStack stack) {
		return stack.getItem() instanceof IncenseItem && stack.getOrDefault(YearEchoDataComponents.INCENSE_LIT.get(), false);
	}

	public static boolean isSource(BlockState state) {
		return (state.getBlock() instanceof FestivalFixture.Stick || state.getBlock() instanceof FestivalFixture.Burner)
				&& state.getValue(FestivalFixture.LIT);
	}

	private static boolean lightInHand(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (!(stack.getItem() instanceof IncenseItem) || isLit(stack)) {
			return false;
		}
		if (level.isClientSide()) {
			return true;
		}
		ItemStack lit = stack.copyWithCount(1);
		lit.set(YearEchoDataComponents.INCENSE_LIT.get(), true);
		stack.shrink(1);
		player.setItemInHand(hand, lit);
		if (!stack.isEmpty() && !player.getInventory().add(stack)) {
			player.drop(stack, false);
		}
		return true;
	}

	public static boolean interact(Level level, BlockPos pos, Player player, InteractionHand hand) {
		BlockState state = level.getBlockState(pos);
		if (!(state.getBlock() instanceof FestivalFixture) || player.isSpectator() || !player.mayBuild()
				|| !level.mayInteract(player, pos)) {
			return false;
		}
		ItemStack held = player.getItemInHand(hand);
		if (LanternRiddleItem.interactAtLantern(state, player, held)) {
			return true;
		}
		if (state.getBlock() instanceof ClusterLantern lantern) {
			if (player.isShiftKeyDown() && !held.isEmpty()) {
				return false;
			}
			if (!level.isClientSide()) {
				lantern.toggle(level, pos, state);
			}
			return true;
		}
		if (state.getBlock() instanceof FestivalFixture.Lantern) {
			if (player.isShiftKeyDown() && !held.isEmpty()) {
				return false;
			}
			if (!level.isClientSide()) {
				level.setBlockAndUpdate(pos, state.cycle(FestivalFixture.LIT));
			}
			return true;
		}
		boolean burner = state.getBlock() instanceof FestivalFixture.Burner;
		boolean source = isSource(state);
		if (!source && FuseIgnitionUtil.isIgniter(held)
				&& (!burner || state.getValue(FestivalFixture.COUNT) > 0)) {
			if (!level.isClientSide() && level.setBlockAndUpdate(pos, state.setValue(FestivalFixture.LIT, true))) {
				FuseIgnitionUtil.consumeIgniter(player, hand, held);
				if (burner && state.getValue(FestivalFixture.COUNT) == 3 && player instanceof ServerPlayer server) {
					FestivalProgress.trigger(server, "three_incense_lit");
				}
			}
			return true;
		}
		if (burner && held.getItem() instanceof IncenseItem && state.getValue(FestivalFixture.COUNT) < 3) {
			if (!level.isClientSide()) {
				BlockState next = state.setValue(FestivalFixture.COUNT, state.getValue(FestivalFixture.COUNT) + 1)
						.setValue(FestivalFixture.LIT, isLit(held) || state.getValue(FestivalFixture.LIT));
				if (level.setBlockAndUpdate(pos, next)) {
					if (!player.getAbilities().instabuild) {
						held.shrink(1);
					}
					if (next.getValue(FestivalFixture.COUNT) == 3 && isSource(next) && player instanceof ServerPlayer server) {
						FestivalProgress.trigger(server, "three_incense_lit");
					}
				}
			}
			return true;
		}
		if (!source) {
			return burner && FuseIgnitionUtil.isIgniter(held);
		}
		if (held.getItem() instanceof IncenseItem) {
			return lightInHand(level, player, hand);
		}
		boolean ignited = held.getItem() instanceof SparklerItem
				? SparklerItem.light(level, player, hand) : FirecrackerItem.igniteStack(held, player);
		if (ignited) {
			if (FirecrackerItem.canLight(held)) {
				litCracker(player);
			}
			player.containerMenu.broadcastChanges();
			return true;
		}
		return false;
	}

	public static void litCracker(Player player) {
		if (player instanceof ServerPlayer server) {
			FestivalProgress.trigger(server, "incense_ignite_firecracker");
		}
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		Player player = context.getPlayer();
		if (player != null && player.isShiftKeyDown()) {
			return super.useOn(context);
		}
		if (!isLit(context.getItemInHand())) {
			return InteractionResult.PASS;
		}
		if (player != null && context.getHand() == InteractionHand.MAIN_HAND
				&& player.getOffhandItem().getItem() instanceof IncenseItem && !isLit(player.getOffhandItem())) {
			return InteractionResult.PASS;
		}
		return LighterItem.igniteBlock(context);
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		InteractionHand igniter = FuseIgnitionUtil.findIgnitionHand(player, hand);
		if (igniter == null || !lightInHand(level, player, hand)) {
			return InteractionResultHolder.pass(stack);
		}
		if (!level.isClientSide()) {
			FuseIgnitionUtil.consumeIgniter(player, igniter, player.getItemInHand(igniter));
		}
		return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
	}
}
