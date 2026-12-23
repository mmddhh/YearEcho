package top.ctnstudio.yearecho.common.block.festival;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import top.ctnstudio.yearecho.common.entity.festival.Caishen;
import top.ctnstudio.yearecho.common.gameplay.festival.FestivalTrade;
import top.ctnstudio.yearecho.registry.YearEchoItems;

public class CaishenStatueBlock extends HorizontalDirectionalBlock {
	public static final MapCodec<CaishenStatueBlock> CODEC = simpleCodec(CaishenStatueBlock::new);

	public CaishenStatueBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
	}

	@Override
	protected MapCodec<CaishenStatueBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
	}

	@Override
	public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return box(1, 0, 1, 15, 15, 15);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (player.isSpectator()) {
			return InteractionResult.PASS;
		}
		ItemStack held = player.getMainHandItem();
		if (held.is(YearEchoItems.GOLD_INGOT_SYCEE.get())) {
			if (!player.mayBuild()) {
				return InteractionResult.PASS;
			}
			if (level instanceof ServerLevel server && player instanceof ServerPlayer summoner) {
				if (!Caishen.summon(server, pos, summoner)) {
					summoner.displayClientMessage(Component.translatable("message.yearecho.caishen.blocked"), true);
					return InteractionResult.FAIL;
				}
				if (!player.isCreative()) {
					held.shrink(1);
				}
			}
		} else {
			if (held.isEmpty() || held.is(YearEchoItems.COPPER_COIN.get())) {
				if (player instanceof ServerPlayer server) {
					FestivalTrade.open(server);
				}
			} else {
				return InteractionResult.PASS;
			}
		}
		return InteractionResult.SUCCESS;
	}
}
