package top.ctnstudio.yearecho.world.block.festival;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import top.ctnstudio.yearecho.world.menu.GuzhengMenu;
import top.ctnstudio.yearecho.registry.YearEchoItems;
import top.ctnstudio.yearecho.client.instrument.ClientEventHandler;

public class GuzhengStandBlock extends HorizontalDirectionalBlock {
	public static final MapCodec<GuzhengStandBlock> CODEC = simpleCodec(GuzhengStandBlock::new);
	public static final BooleanProperty HAS_GUZHENG = BooleanProperty.create("has_guzheng");

	public GuzhengStandBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(HAS_GUZHENG, false));
	}

	@Override
	protected MapCodec<GuzhengStandBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, HAS_GUZHENG);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
	}

	@Override
	public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		boolean installed = state.getValue(HAS_GUZHENG);
		double edge = installed ? 0 : 1.5;
		double height = installed ? 11.4 : 9;
		return state.getValue(FACING).getAxis() == Direction.Axis.Z
				? box(edge, 0, 3.5, 16 - edge, height, 12.5)
				: box(3.5, 0, edge, 12.5, height, 16 - edge);
	}

	public static boolean playable(Level level, BlockPos pos, Player player) {
		if (!player.isAlive() || player.isSpectator() || player.level() != level
				|| !pos.closerToCenterThan(player.position(), 6) || !level.hasChunkAt(pos)) return false;
		BlockState state = level.getBlockState(pos);
		return state.getBlock() instanceof GuzhengStandBlock && state.getValue(HAS_GUZHENG);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (player.isSpectator()) {
			return InteractionResult.PASS;
		}
		ItemStack held = player.getMainHandItem();
		if (!state.getValue(HAS_GUZHENG)) {
			if (!held.is(YearEchoItems.GUZHENG.get()) || !player.mayBuild()) {
				return InteractionResult.PASS;
			}
			if (!level.isClientSide()) {
				if (!level.setBlockAndUpdate(pos, state.setValue(HAS_GUZHENG, true))) {
					return InteractionResult.FAIL;
				}
				if (!player.isCreative()) {
					held.shrink(1);
				}
			}
		} else {
			if (player.isShiftKeyDown() && held.isEmpty() && player.mayBuild()) {
				if (!level.isClientSide()) {
					if (!level.setBlockAndUpdate(pos, state.setValue(HAS_GUZHENG, false))) {
						return InteractionResult.FAIL;
					}
					ItemStack instrument = new ItemStack(YearEchoItems.GUZHENG.get());
					if (!player.addItem(instrument)) {
						player.drop(instrument, false);
					}
				}
			} else if (held.isEmpty() && (player.getOffhandItem().is(YearEchoItems.ENSEMBLE_SCORE.get())
					|| player.getOffhandItem().is(YearEchoItems.SHEET_MUSIC.get()))) {
				if (level.isClientSide()) ClientEventHandler.startStand(pos);
			} else if (held.isEmpty() || held.is(YearEchoItems.SHEET_MUSIC.get())) {
				if (player instanceof ServerPlayer server) GuzhengMenu.open(server, pos, held);
			} else {
				return InteractionResult.PASS;
			}
		}
		return InteractionResult.SUCCESS;
	}
}
