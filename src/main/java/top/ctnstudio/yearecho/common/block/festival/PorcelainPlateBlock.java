package top.ctnstudio.yearecho.common.block.festival;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import top.ctnstudio.yearecho.common.blockentity.festival.PorcelainPlateBlockEntity;

public class PorcelainPlateBlock extends TablewareBlock implements EntityBlock {
	private static final MapCodec<PorcelainPlateBlock> CODEC = simpleCodec(PorcelainPlateBlock::new);

	public PorcelainPlateBlock(Properties properties) {
		super(properties);
	}

	@Override
	public MapCodec<PorcelainPlateBlock> codec() {
		return CODEC;
	}

	@Override
	public PorcelainPlateBlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new PorcelainPlateBlockEntity(pos, state);
	}

	@Override
	protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
	                                          Player player, InteractionHand hand, BlockHitResult hit) {
		if (player.isSpectator() || stack.isEmpty() || !(level.getBlockEntity(pos) instanceof PorcelainPlateBlockEntity plate)) {
			return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
		}
		// 这里若返回 PASS，即使主手持有物品也会调用 useWithoutItem。
		if (!plate.isEmpty()) {
			return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
		}
		if (!level.isClientSide) {
			plate.display(stack.copyWithCount(1), player.getYRot());
			stack.consume(1, player);
			level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.6F, 1.1F);
		}
		return ItemInteractionResult.sidedSuccess(level.isClientSide);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (player.isSpectator()
				|| !(level.getBlockEntity(pos) instanceof PorcelainPlateBlockEntity plate) || plate.isEmpty()) {
			return InteractionResult.PASS;
		}
		if (!level.isClientSide) {
			ItemStack taken = plate.takeItem();
			if (player.getMainHandItem().isEmpty()) {
				player.setItemInHand(InteractionHand.MAIN_HAND, taken);
			} else {
				if (!player.getInventory().add(taken)) {
					Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.1, pos.getZ() + 0.5, taken);
				}
			}
			level.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.6F, 1.1F);
		}
		return InteractionResult.sidedSuccess(level.isClientSide);
	}

	@Override
	protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
		if (!level.isClientSide && !state.is(next.getBlock())
				&& level.getBlockEntity(pos) instanceof PorcelainPlateBlockEntity plate && !plate.isEmpty()) {
			Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.1, pos.getZ() + 0.5, plate.takeItem());
		}
		super.onRemove(state, level, pos, next, moving);
	}

	@Override
	protected boolean hasAnalogOutputSignal(BlockState state) {
		return true;
	}

	@Override
	protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
		return level.getBlockEntity(pos) instanceof PorcelainPlateBlockEntity plate && !plate.isEmpty() ? 15 : 0;
	}
}
