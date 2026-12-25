package top.ctnstudio.yearecho.common.item.instrument;

import top.ctnstudio.yearecho.registry.YearEchoItems;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import top.ctnstudio.yearecho.common.gameplay.festival.GuzhengScore;
import top.ctnstudio.yearecho.client.instrument.SheetMusicEditorScreen;
import top.ctnstudio.yearecho.common.music.MusicSequence;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

public class SheetMusicItem extends Item {
	public SheetMusicItem(Properties properties) { super(properties); }

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		if (level.isClientSide()) SheetMusicEditorScreen.open(hand);
		return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
	}

	public static boolean canRecord(ItemStack stack) {
		return stack.is(YearEchoItems.SHEET_MUSIC.get()) && stack.getCount() == 1;
	}

	public static boolean blank(ItemStack stack) {
		if (!canRecord(stack)) return false;
		MusicSequence score = read(stack);
		return score == null || score.getEvents().isEmpty();
	}

	public static MusicSequence read(ItemStack stack) {
		CompoundTag tag = stack.get(YearEchoDataComponents.SCORE.get());
		return tag == null ? GuzhengScore.readLegacy(stack) : MusicSequence.fromNBT(tag);
	}

	public static void write(ItemStack stack, MusicSequence score) {
		GuzhengScore.clearLegacy(stack);
		stack.set(YearEchoDataComponents.SCORE.get(), score.writeToNBT());
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		MusicSequence score = read(stack);
		if (score != null) {
			tooltip.add(Component.translatable("message.yearecho.score_notes", score.getNoteCount()));
		}
	}
}
