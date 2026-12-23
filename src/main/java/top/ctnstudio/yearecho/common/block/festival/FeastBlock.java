package top.ctnstudio.yearecho.common.block.festival;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import top.ctnstudio.yearecho.common.gameplay.festival.FestivalProgress;
import top.ctnstudio.yearecho.registry.YearEchoBlocks;

public class FeastBlock extends TablewareBlock {
	public static final IntegerProperty SERVINGS = IntegerProperty.create("servings", 1, 4);
	private static final MapCodec<FeastBlock> CODEC = simpleCodec(FeastBlock::new);
	private static final VoxelShape FISH = box(2, 0, 2, 14, 3, 14);
	private static final VoxelShape POT = box(1.75, 0, 1.75, 14.25, 5.5, 14.25);
	private static final VoxelShape CAKE = box(1, 0, 2, 15, 4.25, 14);

	public FeastBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(SERVINGS, 4));
	}

	@Override
	public MapCodec<FeastBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(SERVINGS);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		if (state.is(YearEchoBlocks.WHOLE_FISH.get())) {
			return FISH;
		}
		return state.is(YearEchoBlocks.POON_CHOI.get()) ? POT : CAKE;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (player.isSpectator() || level.getBlockState(pos) != state) {
			return InteractionResult.PASS;
		}
		if (!player.canEat(false)) {
			return level.isClientSide() && player.getMainHandItem().isEmpty() ? InteractionResult.CONSUME : InteractionResult.PASS;
		}
		int remaining = state.getValue(SERVINGS) - 1;
		BlockState replacement;
		if (remaining > 0) {
			replacement = state.setValue(SERVINGS, remaining);
		} else {
			if (state.is(YearEchoBlocks.WHOLE_FISH.get())) {
				replacement = YearEchoBlocks.PORCELAIN_PLATE.get().defaultBlockState();
			} else {
				replacement = Blocks.AIR.defaultBlockState();
			}
		}
		if (!level.setBlockAndUpdate(pos, replacement)) {
			return InteractionResult.PASS;
		}
		player.getFoodData().eat(4, 0.6F);
		if (level.isClientSide()) {
			return InteractionResult.SUCCESS;
		}
		level.gameEvent(player, GameEvent.EAT, pos);
		if (remaining == 0) {
			level.gameEvent(player, GameEvent.BLOCK_DESTROY, pos);
		}
		level.playSound(null, pos, SoundEvents.PLAYER_BURP, SoundSource.PLAYERS, 0.45F, 1.2F);
		for (Player guest : level.players()) {
			if (guest.isAlive() && !guest.isSpectator() && pos.closerToCenterThan(guest.position(), 5)) {
				guest.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200));
			}
		}
		if (player instanceof ServerPlayer diner) {
			FestivalProgress.trigger(diner, "share_feast");
		}
		return InteractionResult.SUCCESS;
	}
}
