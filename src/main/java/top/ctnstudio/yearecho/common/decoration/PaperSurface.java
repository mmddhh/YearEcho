package top.ctnstudio.yearecho.common.decoration;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.Vec3;
import top.ctnstudio.yearecho.registry.YearEchoBlocks;
import top.ctnstudio.yearecho.world.block.decoration.DoorPrintBlock;
import top.ctnstudio.yearecho.world.block.decoration.PaperBlock;

public class PaperSurface {
	public final BlockState state;
	public final Direction normal;
	public final Vec3 center;
	public final int turn;
	public final boolean flipped;
	public final boolean chest;

	private PaperSurface(BlockState state, Direction normal, Vec3 center) {
		this(state, normal, center, false);
	}

	private PaperSurface(BlockState state, Direction normal, Vec3 center, boolean chest) {
		this.chest = chest;
		this.state = state;
		this.normal = normal;
		this.center = center;
		this.turn = state.hasProperty(PaperBlock.TURN) ? state.getValue(PaperBlock.TURN) : 0;
		this.flipped = state.hasProperty(DoorPrintBlock.FLIPPED) && state.getValue(DoorPrintBlock.FLIPPED);
	}

	public static String texture(BlockState state) {
		if (state.getBlock() instanceof DoorPrintBlock) {
			return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath() + "_"
					+ state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF).getSerializedName();
		}
		if (state.is(YearEchoBlocks.FU.get())) {
			return "fu";
		}
		if (state.is(YearEchoBlocks.DIAMOND_PAINTING.get())) {
			return "diamond_painting";
		}
		String name = state.is(YearEchoBlocks.VERTICAL_COUPLET.get()) ? "vertical_couplet" : "couplet_banner";
		return name + "_" + state.getValue(PaperBlock.PART);
	}

	public static PaperSurface resolve(BlockGetter level, BlockPos pos, BlockState state) {
		Direction face = PaperBlock.face(state);
		Vec3 axis = Vec3.atLowerCornerOf(face.getNormal());
		Vec3 center = new Vec3(0.5, 0.5, 0.5);
		if (!state.getValue(PaperBlock.SPECIAL)) {
			return new PaperSurface(state, face, center.subtract(axis.scale(0.495)));
		}
		BlockPos support = pos.relative(face.getOpposite());
		BlockState panel = level.getBlockState(support);
		if (HomeDecoration.chestFront(panel, face)) {
			// 整个开盖过程中都要低于锁扣，并避开箱盖的运动范围。
			Vec3 front = center.subtract(axis.scale(0.5 + 1.0 / 16 - 0.002)).add(0, -0.25, 0);
			return new PaperSurface(state, face, front, true);
		}
		Direction closed;
		Direction opened;
		if (panel.getBlock() instanceof DoorBlock) {
			closed = panel.getValue(DoorBlock.FACING);
			opened = panel.getValue(DoorBlock.HINGE) == DoorHingeSide.RIGHT
					? closed.getCounterClockWise() : closed.getClockWise();
		} else {
			if (panel.getBlock() instanceof TrapDoorBlock) {
				closed = panel.getValue(TrapDoorBlock.HALF) == Half.BOTTOM ? Direction.UP : Direction.DOWN;
				opened = panel.getValue(TrapDoorBlock.FACING);
			} else {
				return new PaperSurface(state, face, center.subtract(axis.scale(0.495)));
			}
		}
		boolean open = panel.getValue(DoorBlock.OPEN);
		Direction active = open ? opened : closed;
		Direction original = open ? closed : opened;
		Direction normal = face.getAxis() == active.getAxis() ? face : face == original ? active.getOpposite() : active;
		var bounds = panel.getShape(level, support).bounds();
		Direction.Axis depth = normal.getAxis();
		double plane = normal.getAxisDirection() == Direction.AxisDirection.POSITIVE
				? bounds.max(depth) + 0.002 : bounds.min(depth) - 0.002;
		Vec3 contact = switch (depth) {
			case X -> new Vec3(plane, 0.5, 0.5);
			case Y -> new Vec3(0.5, plane, 0.5);
			case Z -> new Vec3(0.5, 0.5, plane);
		};
		return new PaperSurface(state, normal, contact.subtract(axis));
	}
}
