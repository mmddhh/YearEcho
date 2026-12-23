package top.ctnstudio.yearecho.common.item.firecracker;

import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.CandleCakeBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.gameevent.GameEvent;
import org.jetbrains.annotations.NotNull;
import top.ctnstudio.yearecho.util.firecracker.FuseIgnitionUtil;

public class LighterItem extends Item {
	public static final int MAX_DURABILITY = 64;

	public LighterItem(Item.Properties properties) {
		super(properties.durability(MAX_DURABILITY));
	}

	public static InteractionResult igniteBlock(UseOnContext context) {
		Player player = context.getPlayer();
		Level level = context.getLevel();
		BlockPos clickedPos = context.getClickedPos();
		BlockState state = level.getBlockState(clickedPos);
		ItemStack stack = context.getItemInHand();

		if (state.getBlock() instanceof TntBlock tnt && !context.isSecondaryUseActive()) {
			if (!level.isClientSide()) {
				tnt.onCaughtFire(state, level, clickedPos, context.getClickedFace(), player);
				level.removeBlock(clickedPos, false);
			}
		} else {
			if (CampfireBlock.canLight(state) || CandleBlock.canLight(state) || CandleCakeBlock.canLight(state)) {
				level.playSound(player, clickedPos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS,
						0.85F, level.getRandom().nextFloat() * 0.4F + 0.9F);
				level.setBlock(clickedPos, state.setValue(BlockStateProperties.LIT, true), Block.UPDATE_ALL_IMMEDIATE);
				level.gameEvent(player, GameEvent.BLOCK_CHANGE, clickedPos);
			} else {
				if (!(stack.getItem() instanceof LighterItem)) {
					return InteractionResult.PASS;
				}
				BlockPos firePos = clickedPos.relative(context.getClickedFace());
				if (!BaseFireBlock.canBePlacedAt(level, firePos, context.getHorizontalDirection())) {
					return InteractionResult.FAIL;
				}
				level.playSound(player, firePos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS,
						0.85F, level.getRandom().nextFloat() * 0.4F + 0.9F);
				BlockState fireState = BaseFireBlock.getState(level, firePos);
				level.setBlock(firePos, fireState, Block.UPDATE_ALL_IMMEDIATE);
				level.gameEvent(player, GameEvent.BLOCK_PLACE, clickedPos);
				if (player instanceof ServerPlayer serverPlayer) {
					CriteriaTriggers.PLACED_BLOCK.trigger(serverPlayer, firePos, stack);
				}
			}
		}
		if (player != null && !level.isClientSide()) {
			FuseIgnitionUtil.consumeIgniter(player, context.getHand(), stack);
		}
		return InteractionResult.sidedSuccess(level.isClientSide);
	}

	@Override
	public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
		return (slotChanged || !oldStack.is(this) || !newStack.is(this))
				&& super.shouldCauseReequipAnimation(oldStack, newStack, slotChanged);
	}

	@Override
	public @NotNull InteractionResult useOn(UseOnContext context) {
		return igniteBlock(context);
	}
}
