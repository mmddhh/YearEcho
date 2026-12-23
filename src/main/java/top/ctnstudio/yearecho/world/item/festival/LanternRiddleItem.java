package top.ctnstudio.yearecho.world.item.festival;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import top.ctnstudio.yearecho.world.block.decoration.ClusterLantern;
import top.ctnstudio.yearecho.world.block.decoration.FestivalFixture;
import top.ctnstudio.yearecho.common.gameplay.festival.FestivalProgress;
import top.ctnstudio.yearecho.registry.YearEchoItems;

import java.util.Map;
import java.util.WeakHashMap;

public class LanternRiddleItem extends Item {
	private final Map<ServerPlayer, Round> rounds = new WeakHashMap<>();

	public LanternRiddleItem(Properties properties) {
		super(properties);
	}

	public static boolean interactAtLantern(BlockState state, Player player, ItemStack held) {
		if (!(held.getItem() instanceof LanternRiddleItem riddle)) {
			return false;
		}
		if (!(state.getBlock() instanceof FestivalFixture.Lantern || state.getBlock() instanceof ClusterLantern)) {
			return false;
		}
		riddle.read(player, held);
		return true;
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		read(player, stack);
		return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
	}

	private void read(Player player, ItemStack stack) {
		if (!(player instanceof ServerPlayer solver) || player.isSpectator()) {
			return;
		}
		if (solver.getCooldowns().isOnCooldown(stack.getItem())) {
			return;
		}
		solver.getCooldowns().addCooldown(stack.getItem(), 6);
		play(solver);
	}

	private void play(ServerPlayer player) {
		Round round = rounds.get(player);
		if (round == null || player.tickCount >= round.expires) {
			round = new Round(player);
			rounds.put(player, round);
			player.sendSystemMessage(Component.translatable("message.yearecho.riddle.clue_" + round.answer));
			player.sendSystemMessage(Component.translatable("message.yearecho.riddle.controls"));
		} else {
			if (!player.isShiftKeyDown()) {
				round.choice = (round.choice + 1) % Round.CHOICES;
			} else {
			if (round.choice == round.answer) {
					rounds.remove(player);
					player.displayClientMessage(Component.translatable("message.yearecho.riddle.correct", round.selection()), true);
					player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6F, 1.4F);
					FestivalProgress.trigger(player, "solve_riddle");
					return;
				} else {
					player.displayClientMessage(Component.translatable("message.yearecho.riddle.retry", round.selection()), true);
					return;
				}
		}
		}
		player.displayClientMessage(Component.translatable("message.yearecho.riddle.choice", round.selection()), true);
	}

	private static class Round {
		private static final int CHOICES = 4;
		private final int answer;
		private final int expires;
		private int choice;

		private Round(ServerPlayer player) {
			answer = player.getRandom().nextInt(CHOICES);
			choice = player.getRandom().nextInt(CHOICES);
			expires = player.tickCount + 1200;
		}

		private Component selection() {
			Item item = switch (choice) {
				case 0 -> YearEchoItems.RED_LANTERN.get();
				case 1 -> YearEchoItems.DUMPLING.get();
				case 2 -> YearEchoItems.TANGYUAN.get();
				default -> YearEchoItems.FIRECRACKER_NORMAL.get();
			};
			return item.getDefaultInstance().getHoverName();
		}
	}
}
