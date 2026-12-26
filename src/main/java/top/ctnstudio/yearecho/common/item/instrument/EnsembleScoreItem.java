package top.ctnstudio.yearecho.common.item.instrument;

import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import top.ctnstudio.yearecho.client.instrument.EnsembleScreen;
import top.ctnstudio.yearecho.common.music.EnsembleScore;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

public final class EnsembleScoreItem extends Item {
	private final EnsembleScore preset;

	public EnsembleScoreItem(Properties properties) {
		this(properties, null);
	}

	public EnsembleScoreItem(Properties properties, EnsembleScore preset) {
		super(properties);
		this.preset = preset;
	}

	public static EnsembleScore read(ItemStack stack) {
		var data = stack.get(YearEchoDataComponents.ENSEMBLE_DATA.get());
		if (data == null && stack.getItem() instanceof EnsembleScoreItem item && item.preset != null) return item.preset;
		var score = EnsembleScore.read(data);
		return score == null ? EnsembleScore.read(null) : score;
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		if (level.isClientSide()) EnsembleScreen.open(hand);
		return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		var score = read(stack);
		tooltip.add(Component.translatable("ensemble.yearecho.summary", score.tracks().size(), score.bpm()));
	}
}
