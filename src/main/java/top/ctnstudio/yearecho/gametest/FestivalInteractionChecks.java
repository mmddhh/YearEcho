package top.ctnstudio.yearecho.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.ArrowLooseEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import top.ctnstudio.yearecho.common.decoration.IncenseItem;
import top.ctnstudio.yearecho.common.entity.firework.FirecrackerChainEntity;
import top.ctnstudio.yearecho.common.entity.projectile.firecracker.ThrownFirecracker;
import top.ctnstudio.yearecho.common.entity.projectile.firecracker.ThrownSnapCracker;
import top.ctnstudio.yearecho.common.gameplay.firecracker.fuse.FuseState;
import top.ctnstudio.yearecho.common.gameplay.placement.PropPlacement;
import top.ctnstudio.yearecho.common.item.firecracker.FirecrackerItem;
import top.ctnstudio.yearecho.events.FirecrackerWorldEvents;
import top.ctnstudio.yearecho.registry.YearEchoItems;
import top.ctnstudio.yearecho.util.server.firecracker.FuseStackUtil;

import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;

public final class FestivalInteractionChecks {
	private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;
	private static final InteractionHand OFF = InteractionHand.OFF_HAND;

	public static void verify(GameTestHelper helper) {
		var level = helper.getLevel();
		var pos = helper.absolutePos(new BlockPos(0, 42, 0));
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.setPos(pos.south(2).getCenter());
		var original = level.getBlockState(pos);
		var above = level.getBlockState(pos.above());
		var below = level.getBlockState(pos.below());
		try {
			level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
			level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
			level.removeBlock(pos.above(), false);
			ItemStack incense = lightIncense(helper, player, pos);
			for (Item item : List.<Item>of(YearEchoItems.FIRECRACKER_NORMAL.get(), YearEchoItems.FIRECRACKER_MATCH.get(),
					YearEchoItems.FIRECRACKER_TWO_STAGE.get(), YearEchoItems.FIRECRACKER_CHAIN.get(),
					YearEchoItems.FIREWORK_TUBE_NORMAL.get(), YearEchoItems.FIREWORK_TUBE_LARGE.get(),
					YearEchoItems.BIG_RED_FIRECRACKER.get())) {
				var id = BuiltInRegistries.ITEM.getKey(item);
				helper.assertTrue(!(item instanceof BlockItem) && !BuiltInRegistries.BLOCK.containsKey(id), "Unexpected block for " + id);
			}
			for (Item item : List.of(YearEchoItems.FIRECRACKER_LARGE.get(), YearEchoItems.FIRECRACKER_CHAIN.get())) {
				checkCrackerIgnition(helper, pos, item, incense.copy());
			}
			checkWallIncense(helper, player, pos, incense);
			checkDoorPriority(helper, player, pos, incense);
			checkIgniter(helper, player, pos, incense.copy());
			checkIgniter(helper, player, pos, new ItemStack(YearEchoItems.LIGHTER.get()));
		} finally {
			level.setBlockAndUpdate(pos.above(), above);
			level.setBlockAndUpdate(pos, original);
			level.setBlockAndUpdate(pos.below(), below);
		}
		Player creative = helper.makeMockPlayer(GameType.CREATIVE);
		creative.getAbilities().instabuild = true;
		for (Player shooter : List.of(player, creative)) {
			shooter.setPos(pos.getCenter());
			int unlitCount = shooter == creative ? 2 : 1;
			for (boolean bow : List.of(false, true)) {
				checkLaunch(helper, shooter, YearEchoItems.FIRECRACKER_NORMAL.get(), false, bow, unlitCount);
				checkLaunch(helper, shooter, YearEchoItems.FIRECRACKER_NORMAL.get(), true, bow, 1);
				checkLaunch(helper, shooter, YearEchoItems.FIRECRACKER_LARGE.get(), false, bow, unlitCount);
				checkLaunch(helper, shooter, YearEchoItems.FIRECRACKER_LARGE.get(), true, bow, 1);
				checkLaunch(helper, shooter, YearEchoItems.FIRECRACKER_SNAP.get(), false, bow, unlitCount);
			}
			checkLaunch(helper, shooter, YearEchoItems.FIRECRACKER_MATCH.get(), false, true, unlitCount);
		}
	}

	private static BlockHitResult hit(BlockPos pos, Direction face) {
		return new BlockHitResult(pos.getCenter().relative(face, 0.5), face, pos, false);
	}

	private static InteractionResult click(Player player, BlockPos pos, Direction face) {
		return player.getMainHandItem().getItem().useOn(new UseOnContext(player, MAIN, hit(pos, face)));
	}

	private static ItemStack lightIncense(GameTestHelper helper, Player player, BlockPos pos) {
		var level = helper.getLevel();
		var incense = YearEchoItems.INCENSE.get();
		player.setItemInHand(MAIN, new ItemStack(incense));
		helper.assertTrue(click(player, pos, Direction.UP) == InteractionResult.PASS && level.isEmptyBlock(pos.above()),
				"Unlit incense used the block");
		player.setItemInHand(OFF, new ItemStack(Items.TORCH));
		incense.use(level, player, MAIN);
		player.setItemInHand(OFF, new ItemStack(incense));
		helper.assertTrue(click(player, pos, Direction.UP) == InteractionResult.PASS && level.isEmptyBlock(pos.above()),
				"Block ignition took priority over offhand incense");
		incense.use(level, player, OFF);
		helper.assertTrue(IncenseItem.isLit(player.getMainHandItem()) && IncenseItem.isLit(player.getOffhandItem()),
				"Incense did not light the other hand");
		player.setItemInHand(OFF, ItemStack.EMPTY);
		return player.getMainHandItem().copy();
	}

	private static void checkWallIncense(GameTestHelper helper, Player player, BlockPos pos, ItemStack incense) {
		var level = helper.getLevel();
		player.setShiftKeyDown(true);
		for (Direction face : List.of(Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.UP)) {
			var target = pos.relative(face);
			var original = level.getBlockState(target);
			try {
				level.removeBlock(target, false);
				player.setItemInHand(MAIN, incense.copy());
				helper.assertTrue(click(player, pos, face).consumesAction(), "Sneak placement failed: " + face);
				var state = level.getBlockState(target);
				helper.assertTrue(IncenseItem.isSource(state) && state.getValue(BlockStateProperties.FACING) == face,
						"Incorrect lit stick placement: " + face);
				var bounds = state.getShape(level, target).bounds();
				var expected = switch (face) {
					case NORTH -> new AABB(6, 2, 10, 10, 16, 17);
					case SOUTH -> new AABB(6, 2, -1, 10, 16, 6);
					case EAST -> new AABB(-1, 2, 6, 6, 16, 10);
					case WEST -> new AABB(10, 2, 6, 17, 16, 10);
					case UP -> new AABB(6, 0, 6, 10, 13, 10);
					case DOWN -> throw new AssertionError(face);
				};
				helper.assertTrue(expected.equals(new AABB(bounds.minX * 16, bounds.minY * 16, bounds.minZ * 16,
						bounds.maxX * 16, bounds.maxY * 16, bounds.maxZ * 16)), "Incorrect stick outline: " + face + " " + bounds);
			} finally {
				level.setBlockAndUpdate(target, original);
			}
		}
		player.setShiftKeyDown(false);
	}

	private static void checkDoorPriority(GameTestHelper helper, Player player, BlockPos pos, ItemStack incense) {
		var level = helper.getLevel();
		for (var block : List.of(Blocks.OAK_DOOR, Blocks.OAK_TRAPDOOR)) {
			level.setBlock(pos, block.defaultBlockState(), 18);
			for (var stack : List.of(incense.copy(), new ItemStack(YearEchoItems.LIGHTER.get()), new ItemStack(YearEchoItems.FU.get()))) {
				player.setItemInHand(MAIN, stack);
				var event = new PlayerInteractEvent.RightClickBlock(player, MAIN, pos, hit(pos, Direction.NORTH));
				FirecrackerWorldEvents.rightClickBlock(event);
				helper.assertTrue(!event.isCanceled() && (event.getUseBlock() == TriState.FALSE) == stack.is(YearEchoItems.FU.get()),
						"Door interaction priority: " + block + " / " + stack);
			}
		}
	}

	private static void checkIgniter(GameTestHelper helper, Player player, BlockPos pos, ItemStack stack) {
		if (stack.is(YearEchoItems.LIGHTER.get())) {
			helper.assertTrue(stack.is(ItemTags.CREEPER_IGNITERS), "Lighter missing from creeper igniters");
		}
		var level = helper.getLevel();
		player.setItemInHand(MAIN, stack);
		level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
		level.setBlockAndUpdate(pos.above(), Blocks.STONE.defaultBlockState());
		boolean incense = IncenseItem.isLit(stack);
		var blocked = incense ? InteractionResult.PASS : InteractionResult.FAIL;
		helper.assertTrue(click(player, pos, Direction.UP) == blocked && stack.getDamageValue() == 0
				&& level.getBlockState(pos.above()).is(Blocks.STONE), "Blocked ignition used " + stack);
		level.removeBlock(pos.above(), false);
		var ignition = click(player, pos, Direction.UP);
		if (incense) {
			helper.assertTrue(ignition == InteractionResult.PASS && level.isEmptyBlock(pos.above()), "Incense placed fire");
		} else {
			helper.assertTrue(ignition.consumesAction() && level.getBlockState(pos.above()).is(Blocks.FIRE), "Lighter did not place fire");
			level.removeBlock(pos.above(), false);
		}
		for (var block : List.of(Blocks.CAMPFIRE, Blocks.CANDLE)) {
			level.setBlockAndUpdate(pos, block.defaultBlockState().setValue(BlockStateProperties.LIT, false));
			helper.assertTrue(click(player, pos, Direction.UP).consumesAction() && level.getBlockState(pos).getValue(BlockStateProperties.LIT)
					&& level.isEmptyBlock(pos.above()), "Did not light " + block + " in place with " + stack);
		}
		level.setBlockAndUpdate(pos, Blocks.TNT.defaultBlockState());
		var existing = level.getEntitiesOfClass(PrimedTnt.class, new AABB(pos));
		var result = click(player, pos, Direction.UP);
		var primed = level.getEntitiesOfClass(PrimedTnt.class, new AABB(pos), entity -> !existing.contains(entity));
		primed.forEach(PrimedTnt::discard);
		helper.assertTrue(result.consumesAction() && level.isEmptyBlock(pos) && level.isEmptyBlock(pos.above()) && primed.size() == 1,
				"Expected exactly one primed TNT: " + stack);
		helper.assertTrue(stack.getCount() == 1 && (stack.is(YearEchoItems.LIGHTER.get()) ? stack.getDamageValue() == 4
				: IncenseItem.isLit(stack) && stack.getDamageValue() == 0), "Wrong igniter cost: " + stack);
	}

	private static void checkCrackerIgnition(GameTestHelper helper, BlockPos pos, Item item, ItemStack incense) {
		var level = helper.getLevel();
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.setPos(pos.south(2).getCenter());
		var inventory = player.getInventory();
		player.setItemInHand(MAIN, new ItemStack(item, 3));
		if (item == YearEchoItems.FIRECRACKER_CHAIN.get()) {
			helper.assertTrue(item.use(level, player, MAIN).getResult() == InteractionResult.PASS && !player.isUsingItem(),
					"Unlit chain started charging without an igniter");
		}
		var lighter = new ItemStack(YearEchoItems.LIGHTER.get());
		player.setItemInHand(OFF, lighter);
		helper.assertTrue(PropPlacement.place(player, MAIN, hit(pos, Direction.UP)) == InteractionResult.PASS,
				"Placement intercepted ignition of " + item);
		item.use(level, player, MAIN);
		var held = player.getMainHandItem();
		var fuse = FuseStackUtil.explosiveFuse(held);
		boolean hasRemainder = inventory.items.stream().anyMatch(stack -> stack.is(item)
				&& stack.getCount() == 2 && FuseStackUtil.fuse(stack) == null);
		helper.assertTrue(held.getCount() == 1 && fuse != null && fuse.remaining(FuseState.now(level)) == (item == YearEchoItems.FIRECRACKER_CHAIN.get() ? 46 : FuseState.STANDARD_DURATION)
						&& inventory.countItem(item) == 3 && hasRemainder && lighter.getDamageValue() == 1 && !player.isUsingItem(),
				"Lighter did not split exactly one " + item);
		if (item == YearEchoItems.FIRECRACKER_CHAIN.get()) {
			helper.assertTrue(FirecrackerChainEntity.popped(held) == 1, "First hand pop was delayed");
			var repeated = item.use(level, player, MAIN).getResult();
			helper.assertTrue(repeated.consumesAction() && !player.isUsingItem() && !FirecrackerItem.isThrowable(held)
							&& fuse.equals(FuseStackUtil.explosiveFuse(held)) && lighter.getDamageValue() == 1,
					"Burning chain was charged or relit");
		}
		var menu = player.inventoryMenu;
		var slot = menu.getSlot(InventoryMenu.INV_SLOT_START);
		menu.clicked(InventoryMenu.USE_ROW_SLOT_START + inventory.selected, 0, ClickType.PICKUP, player);
		menu.clicked(slot.index, 0, ClickType.PICKUP, player);
		helper.assertTrue(player.getMainHandItem().isEmpty() && fuse.equals(FuseStackUtil.explosiveFuse(slot.getItem())),
				"Inventory transfer changed the active fuse of " + item);

		player.setItemInHand(MAIN, incense);
		player.setItemInHand(OFF, new ItemStack(item, 3));
		item.use(level, player, OFF);
		helper.assertTrue(IncenseItem.isLit(incense) && player.getOffhandItem().getCount() == 3
				&& FuseStackUtil.explosiveFuse(player.getOffhandItem()) != null, "Incense missed offhand stack " + item);

		slot.set(new ItemStack(item, 3));
		menu.setCarried(new ItemStack(Items.FIRE_CHARGE, 2));
		menu.clicked(slot.index, 1, ClickType.PICKUP, player);
		helper.assertTrue(slot.getItem().getCount() == 3 && FuseStackUtil.explosiveFuse(slot.getItem()) != null
				&& menu.getCarried().getCount() == 1, "GUI did not ignite inventory stack " + item);
		slot.set(lighter);
		menu.setCarried(new ItemStack(item, 2));
		menu.clicked(slot.index, 1, ClickType.PICKUP, player);
		helper.assertTrue(menu.getCarried().getCount() == 2 && FuseStackUtil.explosiveFuse(menu.getCarried()) != null
				&& lighter.getDamageValue() == 2, "GUI did not ignite cursor stack " + item);
		menu.setCarried(ItemStack.EMPTY);
		checkFullInventoryDrop(helper, player, item);
	}

	private static void checkFullInventoryDrop(GameTestHelper helper, Player player, Item item) {
		var level = helper.getLevel();
		var inventory = player.getInventory();
		for (int index = 0; index < inventory.items.size(); index++) {
			inventory.setItem(index, new ItemStack(Items.STONE, 64));
		}
		player.setItemInHand(MAIN, new ItemStack(item, 3));
		player.setItemInHand(OFF, new ItemStack(Items.FIRE_CHARGE, 2));
		item.use(level, player, MAIN);
		var drops = level.getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(1), drop -> {
			var droppedFuse = FuseStackUtil.explosiveFuse(drop.getItem());
			return drop.getItem().is(item) && droppedFuse != null && player.getUUID().equals(droppedFuse.owner());
		});
		try {
			boolean expectedDrop = item == YearEchoItems.FIRECRACKER_CHAIN.get() ? drops.isEmpty()
					: drops.size() == 1 && drops.getFirst().getItem().getCount() == 1;
			helper.assertTrue(expectedDrop && player.getMainHandItem().getCount() == 2 && FuseStackUtil.fuse(player.getMainHandItem()) == null
					&& player.getOffhandItem().getCount() == 1, "Full inventory lost or duplicated " + item);
		} finally {
			drops.forEach(ItemEntity::discard);
		}
	}

	private static void checkLaunch(GameTestHelper helper, Player player, Item item, boolean lit, boolean bow, int expectedCount) {
		var level = helper.getLevel();
		var ammo = new ItemStack(item, 2);
		player.setItemInHand(MAIN, bow ? new ItemStack(Items.BOW) : ammo);
		player.setItemInHand(OFF, bow ? ammo : ItemStack.EMPTY);
		if (lit) {
			helper.assertTrue(FirecrackerItem.igniteStack(ammo, player), "Could not prepare lit ammo");
		}
		var fuse = FuseStackUtil.explosiveFuse(ammo);
		var eye = player.getEyePosition();
		var area = new AABB(eye, eye).inflate(0.5);
		var existing = level.getEntities(player, area);
		String label = item + " creative=" + player.getAbilities().instabuild + " lit=" + lit + " bow=" + bow;
		if (bow) {
			var event = new ArrowLooseEvent(player, player.getMainHandItem(), level, 20, true);
			FirecrackerWorldEvents.arrowLoose(event);
			helper.assertTrue(event.isCanceled(), "Bow did not intercept " + item);
		} else {
			item.use(level, player, MAIN);
			if (FirecrackerItem.isThrowable(ammo)) {
				helper.assertTrue(player.isUsingItem(), "Throw did not start charging: " + label);
				ammo.releaseUsing(level, player, ammo.getUseDuration(player) - FirecrackerItem.FULL_CHARGE_TICKS);
				player.stopUsingItem();
			}
		}
		var shots = level.getEntities(player, area, entity -> !existing.contains(entity)
				&& (entity instanceof ThrownFirecracker || entity instanceof ThrownSnapCracker));
		try {
			helper.assertTrue(shots.size() == 1, "Expected one projectile: " + label);
			if (shots.get(0) instanceof ThrownFirecracker shot) {
				helper.assertTrue(shot.getItem().is(item) && shot.getItem().getCount() == 1
						&& shot.isLarge() == (item == YearEchoItems.FIRECRACKER_LARGE.get())
						&& (!lit || fuse != null && fuse.equals(FuseStackUtil.explosiveFuse(shot.getItem())))
						&& shot.isLit() == (lit || item == YearEchoItems.FIRECRACKER_MATCH.get()), "Wrong projectile: " + label);
			} else {
				helper.assertTrue(item == YearEchoItems.FIRECRACKER_SNAP.get(), "Unexpected snap cracker: " + label);
			}
			helper.assertTrue(player.getItemInHand(bow ? OFF : MAIN).getCount() == expectedCount, "Wrong ammo cost: " + label);
		} finally {
			shots.forEach(shot -> shot.discard());
		}
	}
}
