package top.ctnstudio.yearecho.world.block.decoration;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import top.ctnstudio.yearecho.common.decoration.HomeDecoration;

class PaperLayout {
	static BlockState refresh(BlockState state, LevelReader level, BlockPos pos) {
		Direction face = PaperBlock.face(state);
		BlockPos back = pos.relative(face.getOpposite());
		BlockState support = level.getBlockState(back);
		boolean special = HomeDecoration.chestFront(support, face)
				|| (support.getBlock() instanceof DoorBlock || support.getBlock() instanceof TrapDoorBlock)
				&& !support.isFaceSturdy(level, back, face);
		state = state.setValue(PaperBlock.SPECIAL, special);
		if (state.hasProperty(PaperBlock.PART)) {
			Direction step = PaperBlock.along(state);
			boolean before = PaperBlock.matches(state, level.getBlockState(pos.relative(step.getOpposite())));
			boolean after = PaperBlock.matches(state, level.getBlockState(pos.relative(step)));
			state = state.setValue(PaperBlock.PART, PaperBlock.part(before, after));
		}
		return state;
	}
}
