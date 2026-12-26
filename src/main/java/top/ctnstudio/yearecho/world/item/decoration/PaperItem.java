package top.ctnstudio.yearecho.world.item.decoration;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.common.decoration.Ink;
import top.ctnstudio.yearecho.common.decoration.PaperRun;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import top.ctnstudio.yearecho.world.block.decoration.DoorPrintBlock;
import top.ctnstudio.yearecho.world.block.decoration.PaperBlock;
import top.ctnstudio.yearecho.world.blockentity.decoration.PaperEntity;

import java.util.ArrayList;
import java.util.List;

public class PaperItem extends BlockItem {
	public PaperItem(Block block, Properties properties) {
		super(block, properties);
	}

	public static String read(ItemStack stack) {
		String data = stack.getOrDefault(YearEchoDataComponents.ARTWORK.get(), "");
		return Ink.current(data) ? data : "";
	}

	public static void write(ItemStack stack, String data) {
		stack.set(YearEchoDataComponents.ARTWORK.get(), data);
	}

	public static boolean canPlaceTile(BlockPlaceContext context, BlockState state, BlockPos pos) {
		Level level = context.getLevel();
		Player player = context.getPlayer();
		Direction face = PaperBlock.face(state);
		if (!level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos)) {
			return false;
		}
		BlockPlaceContext tile = pos.equals(context.getClickedPos()) ? context : BlockPlaceContext.at(context, pos, face);
		return state.canSurvive(level, pos) && level.getBlockState(pos).canBeReplaced(tile)
				&& (player == null || level.mayInteract(player, pos) && player.mayUseItemAt(pos, face, context.getItemInHand()));
	}

	public static boolean fits(BlockPlaceContext context, BlockState state, int length) {
		if (length < 1 || length > Ink.MAX_LENGTH || length > 1 && !state.hasProperty(PaperBlock.PART)) {
			return false;
		}
		Level level = context.getLevel();
		BlockPos start = context.getClickedPos();
		Direction step = PaperBlock.along(state);
		for (int index = 0; index < length; index++) {
			if (!canPlaceTile(context, state, start.relative(step, index))) {
				return false;
			}
		}
		int before = PaperRun.count(level, state, start, step.getOpposite());
		int after = PaperRun.count(level, state, start.relative(step, length - 1), step);
		return before + length + after <= Ink.MAX_LENGTH;
	}

	@Override
	protected @Nullable BlockState getPlacementState(BlockPlaceContext context) {
		BlockState state = super.getPlacementState(context);
		if (getBlock() instanceof DoorPrintBlock) {
			return state;
		}
		return state != null && fits(context, state, Ink.tiles(read(context.getItemInHand())).size()) ? state : null;
	}

	@Override
	protected boolean placeBlock(BlockPlaceContext context, BlockState state) {
		if (getBlock() instanceof DoorPrintBlock) {
			return DoorPrintBlock.place(context, state);
		}
		List<String> tiles = Ink.tiles(read(context.getItemInHand()));
		Level level = context.getLevel();
		BlockPos start = context.getClickedPos();
		Direction step = PaperBlock.along(state);
		List<BlockState> previous = new ArrayList<>(tiles.size());
		for (int index = 0; index < tiles.size(); index++) {
			BlockPos pos = start.relative(step, index);
			previous.add(level.getBlockState(pos));
			BlockState part = PaperBlock.refresh(state, level, pos);
			if (!level.setBlock(pos, part, 11) || !(level.getBlockEntity(pos) instanceof PaperEntity paper)) {
				for (int undo = index; undo >= 0; undo--) {
					level.setBlockAndUpdate(start.relative(step, undo), previous.get(undo));
				}
				return false;
			}
			paper.setInk(tiles.get(index));
		}
		return true;
	}
}
