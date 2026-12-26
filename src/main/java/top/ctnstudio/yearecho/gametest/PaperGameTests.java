package top.ctnstudio.yearecho.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import top.ctnstudio.yearecho.world.block.decoration.DoorPrintBlock;
import top.ctnstudio.yearecho.common.decoration.Ink;
import top.ctnstudio.yearecho.world.block.decoration.PaperBlock;
import top.ctnstudio.yearecho.world.blockentity.decoration.PaperEntity;
import top.ctnstudio.yearecho.world.item.decoration.PaperItem;
import top.ctnstudio.yearecho.common.decoration.PaperRun;
import top.ctnstudio.yearecho.registry.YearEchoItems;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

@GameTestHolder()
@PrefixGameTestTemplate(false)
public class PaperGameTests {
	private static BlockPlaceContext placement(Player player, BlockPos pos, Direction face, ItemStack stack) {
		BlockPos support = pos.relative(face.getOpposite());
		return new BlockPlaceContext(player, InteractionHand.MAIN_HAND, stack,
				new BlockHitResult(support.getCenter(), face, support, false));
	}

	private static void breakPaper(Level level, BlockPos pos, Player player) {
		var state = level.getBlockState(pos);
		var entity = level.getBlockEntity(pos);
		level.removeBlock(pos, false);
		state.getBlock().playerDestroy(level, player, pos, state, entity, ItemStack.EMPTY);
	}

	@GameTest(template = "bastion/mobs/empty", batch = "paper")
	public static void linkedPaper(GameTestHelper helper) {
		var level = helper.getLevel();
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		BlockPos start = helper.absolutePos(new BlockPos(0, 24, 0));
		player.setPos(start.getCenter());
		var item = (PaperItem) YearEchoItems.VERTICAL_COUPLET.get();
		for (int index = 0; index <= Ink.MAX_LENGTH; index++) {
			BlockPos pos = start.below(index);
			level.setBlockAndUpdate(pos.north(), Blocks.STONE.defaultBlockState());
			level.removeBlock(pos, false);
			item.place(placement(player, pos, Direction.SOUTH, new ItemStack(item)));
			helper.assertTrue(level.getBlockState(pos).is(item.getBlock()) == (index < Ink.MAX_LENGTH), "Length limit at " + index);
		}
		for (int index = 0; index < Ink.MAX_LENGTH; index++) {
			var state = level.getBlockState(start.below(index));
			helper.assertTrue(state.getValue(PaperBlock.PART) == (index == 0 ? 0 : index == 14 ? 2 : 1), "Wrong part at " + index);
		}
		BlockPos middle = start.below(6);
		player.setPos(middle.getCenter());
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(YearEchoItems.WRITING_BRUSH.get()));
		byte[] pixels = new byte[Ink.PIXELS];
		Arrays.fill(pixels, 32 * Ink.SIZE + 12, 32 * Ink.SIZE + 58, (byte) 255);
		String ink = Ink.encode(pixels);
		PaperRun run = PaperRun.find(level, middle);
		helper.assertTrue(run != null && run.tiles.size() == 15 && run.start.equals(start), "Canvas extent");
		String data = String.join(".", Collections.nCopies(15, ink));
		PaperRun.save(player, middle, run.revision(), data + ".");
		PaperRun.save(player, middle, run.revision(), data.substring(0, data.lastIndexOf('.') + 1) + "z:AA");
		player.setPos(middle.getCenter().add(9, 0, 0));
		PaperRun.save(player, middle, run.revision(), data);
		player.setPos(middle.getCenter());
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		PaperRun.save(player, middle, run.revision(), data);
		helper.assertTrue(PaperRun.find(level, middle).tiles.equals(run.tiles), "Rejected edits must not write partial ink");
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(YearEchoItems.WRITING_BRUSH.get()));
		PaperRun.save(player, middle, run.revision(), data);
		PaperRun.save(player, middle, run.revision(), ".".repeat(14));
		helper.assertTrue(PaperRun.find(level, middle).tiles.get(0).equals(ink), "Write or stale edit protection failed");
		ItemStack picked = new ItemStack(item);
		helper.assertTrue(PaperRun.copyArtwork((PaperEntity) level.getBlockEntity(middle), picked)
				&& PaperItem.read(picked).equals(data), "Ctrl pick must copy the entire work, not just the center");
		breakPaper(level, middle, player);
		for (int index = 0; index < 15; index++) {
			helper.assertTrue(level.isEmptyBlock(start.below(index)), "Partial teardown");
		}
		List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(start.getCenter(), start.below(15).getCenter()).inflate(2));
		helper.assertTrue(drops.size() == 1 && PaperItem.read(drops.get(0).getItem()).equals(data), "Expected one painted drop");
		ItemStack artwork = drops.get(0).getItem().copy();
		level.setBlockAndUpdate(middle, Blocks.STONE.defaultBlockState());
		item.place(placement(player, start, Direction.SOUTH, artwork));
		helper.assertTrue(level.isEmptyBlock(start) && !artwork.isEmpty(), "Obstructed placement consumed or placed part of a work");
		level.removeBlock(middle, false);
		item.place(placement(player, start, Direction.SOUTH, artwork));
		helper.assertTrue(PaperRun.find(level, middle).tiles.get(14).equals(ink), "Lost ink on placement");
		PaperRun restored = PaperRun.find(level, middle);
		PaperRun.save(player, middle, restored.revision(), ".".repeat(14));
		helper.assertTrue(PaperRun.find(level, middle).tiles.equals(run.tiles), "Clear must preserve the entire blank strip");
		PaperRun.save(player, middle, PaperRun.find(level, middle).revision(), data);
		player.setShiftKeyDown(true);
		breakPaper(level, middle, player);
		helper.assertTrue(PaperRun.find(level, start).tiles.size() == 6 && PaperRun.find(level, middle.below()).tiles.size() == 8,
				"Sneaking should only split one tile");
		helper.succeed();
	}

	@GameTest(template = "bastion/mobs/empty", batch = "paper")
	public static void doorPrints(GameTestHelper helper) {
		var level = helper.getLevel();
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		BlockPos relative = new BlockPos(0, 20, 0);
		BlockPos lower = helper.absolutePos(relative);
		BlockPos upper = lower.above();
		BlockPos back = lower.south();
		for (BlockPos pos : List.of(lower, upper, upper.above(), back.above(2))) {
			level.removeBlock(pos, false);
		}
		level.setBlockAndUpdate(lower.below(), Blocks.STONE.defaultBlockState());
		var print = (PaperItem) YearEchoItems.QIN_QIONG_PRINT.get();
		level.setBlockAndUpdate(back, Blocks.STONE.defaultBlockState());
		level.setBlockAndUpdate(back.above(), Blocks.STONE.defaultBlockState());
		ItemStack stack = new ItemStack(print);
		print.place(placement(player, back.above(2), Direction.UP, stack));
		helper.assertTrue(!stack.isEmpty() && level.isEmptyBlock(back.above(2)), "Print placed on floor");
		level.setBlockAndUpdate(upper, Blocks.STONE.defaultBlockState());
		print.place(placement(player, lower, Direction.NORTH, stack));
		helper.assertTrue(level.isEmptyBlock(lower) && !stack.isEmpty(), "Blocked print partially placed");
		level.removeBlock(upper, false);
		print.place(placement(player, upper, Direction.NORTH, stack));
		for (BlockPos pos : List.of(lower, upper)) {
			var state = level.getBlockState(pos);
			helper.assertTrue(state.is(print.getBlock()) && !state.getValue(PaperBlock.SPECIAL) && !state.getValue(DoorPrintBlock.FLIPPED)
					&& state.getValue(DoorBlock.HALF) == (pos.equals(lower) ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER), "Wall alignment");
			helper.assertTrue(state.getShape(level, pos).bounds().equals(new AABB(0.25, 0.25, 0.875, 0.75, 0.75, 1)), "Print outline");
			helper.assertTrue(PaperRun.find(level, pos) == null, "Print opened as a canvas");
		}
		helper.useBlock(relative.above(), player);
		helper.assertTrue(level.getBlockState(lower).getValue(DoorPrintBlock.FLIPPED)
				&& level.getBlockState(upper).getValue(DoorPrintBlock.FLIPPED), "Upper flip split the print");
		breakPaper(level, upper, player);
		helper.assertTrue(level.isEmptyBlock(lower) && level.isEmptyBlock(upper), "Upper break left lower half");
		var area = new AABB(lower.getCenter(), upper.getCenter()).inflate(2);
		var drops = level.getEntitiesOfClass(ItemEntity.class, area, entity -> entity.getItem().is(print));
		helper.assertTrue(drops.size() == 1 && drops.get(0).getItem().getCount() == 1, "Upper break must drop one print");
		drops.get(0).discard();
		print.place(placement(player, lower, Direction.NORTH, new ItemStack(print)));
		breakPaper(level, lower, player);
		drops = level.getEntitiesOfClass(ItemEntity.class, area, entity -> entity.getItem().is(print));
		helper.assertTrue(level.isEmptyBlock(upper) && drops.size() == 1 && drops.get(0).getItem().getCount() == 1, "Lower break must drop one print");
		drops.get(0).discard();
		print.place(placement(player, lower, Direction.NORTH, new ItemStack(print)));
		Player creative = helper.makeMockPlayer(GameType.CREATIVE);
		print.getBlock().playerWillDestroy(level, upper, level.getBlockState(upper), creative);
		level.removeBlock(upper, false);
		helper.assertTrue(level.isEmptyBlock(lower) && level.getEntitiesOfClass(ItemEntity.class, area, entity -> entity.getItem().is(print)).isEmpty(),
				"Creative upper break dropped a print");
		level.setBlockAndUpdate(back.below(), Blocks.STONE.defaultBlockState());
		var door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH);
		level.setBlock(back, door, 18);
		level.setBlock(back.above(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 18);
		level.setBlockAndUpdate(back.above(2), Blocks.STONE.defaultBlockState());
		var second = (PaperItem) YearEchoItems.YUCHI_GONG_PRINT.get();
		second.place(placement(player, upper, Direction.NORTH, new ItemStack(second)));
		helper.assertTrue(level.getBlockState(lower).is(second.getBlock()) && level.getBlockState(upper).getValue(PaperBlock.SPECIAL), "Upper door alignment");
		var paper = (PaperEntity) level.getBlockEntity(upper);
		var closed = paper.surface();
		level.setBlockAndUpdate(back, door.setValue(DoorBlock.OPEN, true));
		helper.useBlock(relative, player);
		helper.assertTrue(paper.surface().normal != closed.normal && paper.surface().flipped, "Moving door did not follow lower flip");
		level.removeBlock(back.above(), false);
		helper.assertTrue(level.isEmptyBlock(lower) && level.isEmptyBlock(upper), "Unsupported print survived");
		drops = level.getEntitiesOfClass(ItemEntity.class, area, entity -> entity.getItem().is(second));
		helper.assertTrue(drops.size() == 1 && drops.get(0).getItem().getCount() == 1, "Support removal must drop one print");
		helper.succeed();
	}

	@GameTest(template = "bastion/mobs/empty", batch = "paper")
	public static void paperFaces(GameTestHelper helper) {
		var level = helper.getLevel();
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		BlockPos relativeCenter = new BlockPos(0, 22, 0);
		BlockPos center = helper.absolutePos(relativeCenter);
		level.setBlockAndUpdate(center, Blocks.STONE.defaultBlockState());
		var fu = (PaperItem) YearEchoItems.FU.get();
		var banner = (PaperItem) YearEchoItems.COUPLET_BANNER.get();
		helper.assertTrue(fu.getDescriptionId().equals(fu.getBlock().getDescriptionId()), "Fu item translation must use its block name");
		for (Direction face : Direction.values()) {
			BlockPos pos = center.relative(face);
			level.removeBlock(pos, false);
			fu.place(placement(player, pos, face, new ItemStack(fu)));
			var state = level.getBlockState(pos);
			helper.assertTrue(state.is(fu.getBlock()) && PaperBlock.face(state) == face, "Face " + face);
			helper.assertTrue(state.getCollisionShape(level, pos).isEmpty() && !state.getShape(level, pos).isEmpty(), "Paper collision");
			var bounds = state.getShape(level, pos).bounds();
			helper.assertTrue(bounds.getXsize() * bounds.getYsize() * bounds.getZsize() == 0.03125, "Expected 8x8x2 outline");
			for (int turn = 0; turn < 4; turn++) {
				helper.assertTrue(level.getBlockState(pos).getValue(PaperBlock.TURN) == turn,
						"Expected rotation " + turn + " on " + face + ", got " + level.getBlockState(pos));
				helper.useBlock(relativeCenter.relative(face), player);
			}
			level.removeBlock(pos, false);
			var diamond = (PaperItem) YearEchoItems.DIAMOND_PAINTING.get();
			diamond.place(placement(player, pos, face, new ItemStack(diamond)));
			helper.assertTrue(level.getBlockState(pos).getShape(level, pos).bounds().equals(bounds), "Diamond outline " + face);
			level.removeBlock(pos, false);
		}
		banner.place(placement(player, center.above(), Direction.UP, new ItemStack(banner)));
		helper.assertTrue(level.isEmptyBlock(center.above()), "Horizontal paper on floor");
		for (int index = 0; index < 3; index++) {
			BlockPos pos = center.east(index).south();
			level.setBlockAndUpdate(pos.north(), Blocks.STONE.defaultBlockState());
			level.removeBlock(pos, false);
			banner.place(placement(player, pos, Direction.SOUTH, new ItemStack(banner)));
		}
		for (int index = 0; index < 3; index++) {
			helper.assertTrue(level.getBlockState(center.east(index).south()).getValue(PaperBlock.PART) == index, "Banner order");
		}
		BlockPos door = center.above();
		var panel = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH);
		level.setBlock(door, panel, 18);
		level.setBlock(door.above(), panel.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 18);
		BlockPos outer = door.south();
		level.removeBlock(outer, false);
		fu.place(placement(player, outer, Direction.SOUTH, new ItemStack(fu)));
		helper.assertTrue(level.getBlockState(outer).is(fu.getBlock()) && !level.getBlockState(outer).getValue(PaperBlock.SPECIAL),
				"Flush side of the door should retain the static model");
		BlockPos pos = door.north();
		level.removeBlock(pos, false);
		fu.place(placement(player, pos, Direction.NORTH, new ItemStack(fu)));
		var paper = (PaperEntity) level.getBlockEntity(pos);
		helper.assertTrue(paper != null && paper.getBlockState().getValue(PaperBlock.SPECIAL), "Door surface not detected");
		var closed = paper.surface();
		helper.assertTrue(closed.center.z > 1.7 && closed.center.z < 1.82, "Ink must sit on the recessed panel");
		var fixedOutline = paper.getBlockState().getShape(level, pos).bounds();
		level.setBlockAndUpdate(door, panel.setValue(DoorBlock.OPEN, true));
		helper.assertTrue(paper.surface().normal != closed.normal, "Door did not update surface");
		var other = (PaperEntity) level.getBlockEntity(outer);
		helper.assertTrue(other.surface().normal == paper.surface().normal.getOpposite(), "Door faces swapped or merged");
		helper.assertTrue(other.surface().normal == Direction.EAST && other.surface().center.x > 3.0 / 16, "Paper swung outside door");
		helper.assertTrue(paper.getBlockState().getShape(level, pos).bounds().equals(fixedOutline), "Door selection moved");
		helper.assertTrue(level.getBlockState(outer).getValue(PaperBlock.SPECIAL), "Opened door still uses static model");
		level.setBlockAndUpdate(door, panel);
		helper.assertTrue(!level.getBlockState(outer).getValue(PaperBlock.SPECIAL), "Closed door kept the offset");
		BlockPos hatch = center.above(6);
		for (var half : Half.values()) {
			Direction side = half == Half.BOTTOM ? Direction.DOWN : Direction.UP;
			var trap = Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.HALF, half)
					.setValue(TrapDoorBlock.FACING, Direction.NORTH);
			level.setBlockAndUpdate(hatch, trap);
			var tile = hatch.relative(side);
			level.removeBlock(tile, false);
			fu.place(placement(player, tile, side, new ItemStack(fu)));
			var before = level.getBlockState(tile).getShape(level, tile).bounds();
			level.setBlockAndUpdate(hatch, trap.setValue(TrapDoorBlock.OPEN, true));
			var attached = (PaperEntity) level.getBlockEntity(tile);
			helper.assertTrue(attached != null && attached.surface().normal == Direction.NORTH, "Trapdoor attachment lost");
			helper.assertTrue(level.getBlockState(tile).getShape(level, tile).bounds().equals(before), "Trapdoor selection moved");
			level.removeBlock(tile, false);
		}
		helper.succeed();
	}
}
