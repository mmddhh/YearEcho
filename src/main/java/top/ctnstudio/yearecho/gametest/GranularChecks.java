package top.ctnstudio.yearecho.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Vector3f;
import top.ctnstudio.yearecho.world.entity.firecracker.FlyingBasinEntity;
import top.ctnstudio.yearecho.world.entity.firework.LargeFireworkTubeEntity;
import top.ctnstudio.yearecho.world.entity.physics.PhysicsItemEntity;
import top.ctnstudio.yearecho.world.entity.projectile.firecracker.ThrownFirecracker;
import top.ctnstudio.yearecho.world.blockentity.granular.GrainCell;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainClear;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainMessage;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainSnapshot;
import top.ctnstudio.yearecho.world.item.granular.GrainTool;
import top.ctnstudio.yearecho.common.gameplay.granular.RegionLedger;
import top.ctnstudio.yearecho.common.gameplay.granular.SweepArea;
import top.ctnstudio.yearecho.common.gameplay.granular.SweepPath;
import top.ctnstudio.yearecho.common.gameplay.placement.PropPlacement;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;
import top.ctnstudio.yearecho.registry.YearEchoItems;
import top.ctnstudio.yearecho.server.physics.GrainToolContacts;

import java.util.List;

@GameTestHolder()
@PrefixGameTestTemplate(false)
public class GranularChecks {
	@GameTest(template = "bastion/mobs/empty", batch = "granular", timeoutTicks = 160)
	public static void toolContacts(GameTestHelper helper) {
		BlockPos origin = new BlockPos(0, 56, 0);
		PropPhysicsGameTests.inTickingArea(helper, origin, 5, 5, () -> {
			var level = helper.getLevel();
			BlockPos base = helper.absolutePos(origin);
			for (BlockPos pos : BlockPos.betweenClosed(base.offset(-3, -1, -3), base.offset(3, -1, 3))) {
				level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
			}
			// 三个插值姿态中的第一个曾在空地上也超出单位轴的容差。
			// 这里单独验证手持簸箕，排除配合扫把使用时的影响。
			var carrier = helper.makeMockPlayer(GameType.SURVIVAL);
			carrier.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(YearEchoItems.DUSTPAN.get()));
			carrier.moveTo(base.getBottomCenter(), 207.4f, 0);
			GrainToolContacts.tick(level, carrier);
			checkObstruction(helper, base, false);
			checkObstruction(helper, base, true);
			var player = helper.makeMockPlayer(GameType.SURVIVAL);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(YearEchoItems.BROOM.get()));
			player.moveTo(base.getBottomCenter(), 0, 60);
			Vec3 aim = player.pick(player.blockInteractionRange(), 1, false).getLocation();
			var path = new SweepPath(aim, new Vec3(0, 0, 1), 1.5, false, false);
			player.getMainHandItem().use(level, player, InteractionHand.MAIN_HAND);
			Vec3 direction = path.tangent(.05);
			checkHit(helper, player, path.point(.05).add(direction.scale(.16)), direction, "brush");
			player.stopUsingItem();
			player.setShiftKeyDown(true);
			player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(YearEchoItems.DUSTPAN.get()));
			helper.runAfterDelay(1, () -> {
				carrier.moveTo(base.getBottomCenter().add(.13, 0, 0), 208.4f, 0);
				GrainToolContacts.tick(level, carrier);
				GrainToolContacts.tick(level, player);
				Vec3 floor = SweepPath.target(player, player.pick(player.blockInteractionRange(), 1, false).getLocation(), 1);
				helper.runAfterDelay(1, () -> {
					carrier.moveTo(base.getBottomCenter().add(.26, 0, 0), 222.4f, 0);
					GrainToolContacts.tick(level, carrier);
					player.moveTo(base.getBottomCenter().add(0, 0, .2), 0, 60);
					checkHit(helper, player, floor.add(.36, 0, .52), new Vec3(0, 0, 1), "pan");
					helper.succeed();
				});
			});
		});
	}

	private static void checkObstruction(GameTestHelper helper, BlockPos base, boolean blocked) {
		var level = helper.getLevel();
		var player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(YearEchoItems.BROOM.get()));
		player.moveTo(base.getBottomCenter(), 0, 30);
		Vec3 aim = player.pick(player.blockInteractionRange(), 1, false).getLocation();
		var path = new SweepPath(aim, new Vec3(0, 0, 1), 1.5, false, false);
		player.getMainHandItem().use(level, player, InteractionHand.MAIN_HAND);
		var target = new ThrownFirecracker(YearEchoEntityTypes.FIRECRACKER_NORMAL.get(), level);
		target.setPos(path.point(.05).add(path.tangent(.05).scale(.16 + target.getBbWidth() / 2)));
		target.setDeltaMovement(Vec3.ZERO);
		var wall = BlockPos.betweenClosed(base.offset(-1, 0, 1), base.offset(0, 1, 1));
		try {
			helper.assertTrue(level.addFreshEntity(target), "Brush obstruction fixture spawn");
			// 扫把从空地起扫，刷毛到达目标前路径上可能出现一面墙。
			if (blocked) {
				for (BlockPos pos : wall) {
					level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
				}
			}
			GrainToolContacts.tick(level, player);
			helper.assertTrue(target.getDeltaMovement().equals(Vec3.ZERO) == blocked, "Brush obstruction=" + blocked);
		} finally {
			target.discard();
			if (blocked) {
				for (BlockPos pos : wall) {
					level.removeBlock(pos, false);
				}
			}
		}
	}

	private static void checkHit(GameTestHelper helper, Player player, Vec3 front, Vec3 direction, String tool) {
		var level = helper.getLevel();
		var light = new ThrownFirecracker(YearEchoEntityTypes.FIRECRACKER_NORMAL.get(), level);
		var heavy = new LargeFireworkTubeEntity(YearEchoEntityTypes.FIREWORK_TUBE_LARGE.get(), level);
		var fixed = new LargeFireworkTubeEntity(YearEchoEntityTypes.FIREWORK_TUBE_LARGE.get(), level);
		var item = PhysicsItemEntity.create(level, new ItemStack(Items.STONE), 40);
		var miss = new ThrownFirecracker(YearEchoEntityTypes.FIRECRACKER_NORMAL.get(), level);
		var graze = new ThrownFirecracker(YearEchoEntityTypes.FIRECRACKER_NORMAL.get(), level);
		light.setPos(front.add(direction.scale(light.getBbWidth() / 2)));
		heavy.setPos(front.add(direction.scale(.3125)));
		fixed.mount(BlockPos.containing(front), new Vec3(0, 1, 0));
		fixed.setPos(heavy.position());
		item.setPos(front.add(direction.scale(.15625)));
		miss.setPos(light.position().add(0, .5, 0));
		// 只与移动的容器外壳或刷毛顶部重叠 0.001 格。
		graze.setPos(light.position().add(0, tool.equals("brush") ? .294 : .224, 0));
		var bodies = List.of(light, heavy, fixed, item, miss, graze);
		try {
			for (var body : bodies) {
				body.setDeltaMovement(Vec3.ZERO);
				helper.assertTrue(level.addFreshEntity(body), "Tool fixture spawn");
			}
			light.canSleepAfterMotion(true, 0);
			light.sleepPhysics();
			helper.assertTrue(light.isPhysicsSleeping(), "Expected sleeping target");
			GrainToolContacts.tick(level, player);
			double fast = light.getDeltaMovement().dot(direction);
			double slow = heavy.getDeltaMovement().dot(direction);
			double grazing = graze.getDeltaMovement().length();
			helper.assertTrue(grazing < fast * .4, tool + " grazing contact too strong " + grazing);
			helper.assertTrue(!light.isPhysicsSleeping() && fast > slow && slow > .001,
					tool + " velocities light=" + fast + " heavy=" + slow);
			helper.assertTrue(Math.abs(heavy.getAngVelX()) + Math.abs(heavy.getAngVelZ()) > .01, tool + " missed torque");
			helper.assertTrue(item.getDeltaMovement().dot(direction) > .001, tool + " missed physical item");
			helper.assertTrue(miss.getDeltaMovement().equals(Vec3.ZERO) && fixed.getDeltaMovement().equals(Vec3.ZERO),
					tool + " affected a separate or fixed body");
			GrainToolContacts.tick(level, player);
			helper.assertTrue(light.getDeltaMovement().dot(direction) == fast, tool + " applied twice");
		} finally {
			for (var body : bodies) {
				body.discard();
			}
		}
	}

	@GameTest(template = "bastion/mobs/empty", batch = "granular", timeoutTicks = 160)
	public static void granularBasins(GameTestHelper helper) {
		if (Boolean.getBoolean("yearecho.granularLoad")) {
			PropPhysicsGameTests.inTickingArea(helper, new BlockPos(0, 66, 0), 16, 16, () -> GranularLoad.run(helper));
			return;
		}
		PropPhysicsGameTests.inTickingArea(helper, new BlockPos(0, 44, 0), 6, 6, () -> exercise(helper));
	}

	private static void checkBasinAim(GameTestHelper helper, Player player, BlockHitResult hit) {
		var level = helper.getLevel();
		var cracker = new ThrownFirecracker(YearEchoEntityTypes.FIRECRACKER_NORMAL.get(), level);
		Vec3 target = hit.getLocation().add(0.3, 0, 0);
		cracker.setPos(target.x, target.y, target.z);
		helper.assertTrue(level.addFreshEntity(cracker), "Missing basin target");
		var hand = InteractionHand.MAIN_HAND;
		var stack = new ItemStack(YearEchoItems.IRON_BASIN.get());
		player.setItemInHand(hand, stack);
		player.setShiftKeyDown(true);
		var preview = PropPlacement.createPreview(player, stack);
		helper.assertTrue(Boolean.TRUE.equals(PropPlacement.updatePreview(player, stack, hit, preview, 1))
				&& preview.position().subtract(target).horizontalDistanceSqr() < 1E-6, "Basin preview missed nearby cracker");
		helper.assertTrue(PropPlacement.place(player, hand, hit).consumesAction(), "Basin cover failed");
		var placed = level.getEntitiesOfClass(FlyingBasinEntity.class, new AABB(hit.getBlockPos().above()));
		helper.assertTrue(placed.size() == 1, "Missing basin cover");
		for (var basin : placed) {
			helper.assertTrue(basin.position().distanceToSqr(preview.position()) < 1E-6
					&& basin.getPhysicsRotation(1).transformUnitPositiveY(new Vector3f()).y < -.999, "Basin cover disagrees with preview");
			basin.discard();
		}
		cracker.discard();
		player.setShiftKeyDown(false);
	}

	private static void checkBasinPlacement(GameTestHelper helper, Player player, BlockHitResult hit,
	                                        boolean sneak, GrainSnapshot cargo, int expectedUp) {
		var hand = InteractionHand.MAIN_HAND;
		var stack = new ItemStack(YearEchoItems.IRON_BASIN.get());
		GrainTool.identify(stack, 117);
		cargo.write(stack);
		player.setItemInHand(hand, stack);
		player.setShiftKeyDown(sneak);
		var preview = PropPlacement.createPreview(player, stack);
		helper.assertTrue(Boolean.TRUE.equals(PropPlacement.updatePreview(player, stack, hit, preview, 1)), "Missing basin preview");
		helper.assertTrue(PropPlacement.place(player, hand, hit).consumesAction() && stack.isEmpty(), "Basin placement failed");
		var placed = helper.getLevel().getEntitiesOfClass(FlyingBasinEntity.class, new AABB(hit.getBlockPos().above()));
		helper.assertTrue(placed.size() == 1, "Expected one basin");
		var basin = placed.getFirst();
		for (var prop : List.of(preview, basin)) {
			float up = prop.getPhysicsRotation(1).transformUnitPositiveY(new Vector3f()).y;
			helper.assertTrue(up * expectedUp > .999, "Basin orientation " + up + " expected " + expectedUp);
		}
		player.setShiftKeyDown(false);
		basin.interact(player, hand);
		helper.assertTrue(basin.isAlive() && basin.getPhysicsRotation(1).transformUnitPositiveY(new Vector3f()).y > .999,
				"Empty hand must right the basin without collecting it");
		player.setShiftKeyDown(true);
		basin.interact(player, hand);
		player.setShiftKeyDown(false);
		helper.assertTrue(basin.isRemoved() && GrainTool.vesselId(player.getMainHandItem()) == (cargo.empty() ? 0 : 117)
				&& GrainSnapshot.read(player.getMainHandItem()).equals(cargo), "Basin pickup changed load");
		if (cargo.empty()) {
			helper.assertTrue(player.getMainHandItem().getMaxStackSize() == 64 && ItemStack.isSameItemSameComponents(
					player.getMainHandItem(), new ItemStack(YearEchoItems.IRON_BASIN.get())), "Empty basin cannot stack");
		}
	}

	private static void exercise(GameTestHelper helper) {
		var world = helper.getLevel();
		var player = helper.makeMockPlayer(GameType.SURVIVAL);
		var origin = helper.absolutePos(new BlockPos(0, 44, 0));
		var hand = InteractionHand.MAIN_HAND;
		player.setPos(origin.north(2).getCenter());
		world.setBlockAndUpdate(origin.below(), Blocks.STONE.defaultBlockState());
		var hit = new BlockHitResult(origin.getBottomCenter(), Direction.UP, origin.below(), false);
		var snowball = new Snowball(world, player);
		var wallHit = new BlockHitResult(origin.getCenter(), Direction.WEST, origin, false);
		var burst = GrainMessage.snowImpactAction(snowball, wallHit);
		helper.assertTrue(burst != null && burst.kind() == GrainMessage.SNOW_IMPACT && burst.extra() > 0
				&& burst.direction().equals(new Vec3(-1, 0, 0)) && Block.stateById(burst.value()).is(Blocks.SNOW_BLOCK), "Snowball impact");
		snowball.setItem(new ItemStack(YearEchoItems.SKY_MONKEY.get()));
		helper.assertTrue(GrainMessage.snowImpactAction(snowball, wallHit) == null, "Custom projectile scattered snow");
		var wallSnow = new GrainSnapshot(List.of(new GrainSnapshot.Bin(2 << 26, Blocks.SNOW_BLOCK.defaultBlockState(), 18)));
		helper.assertTrue(wallSnow.equals(GrainSnapshot.load(wallSnow.save(), false)), "Wall normal lost on reload");
		var shovel = new ItemStack(YearEchoItems.GRAIN_SHOVEL.get());
		var powder = new ItemStack(Items.BLUE_CONCRETE_POWDER, 2);
		player.setItemInHand(hand, shovel);
		player.setItemInHand(InteractionHand.OFF_HAND, powder);
		GrainTool.configure(shovel, 10);
		GrainTool.configure(shovel, 99);
		helper.assertTrue(GrainTool.amount(shovel) == 176, "Unsafe configuration");
		helper.assertTrue(GrainTool.output(player.getOffhandItem()).is(Blocks.BLUE_CONCRETE_POWDER), "Offhand powder lost its color");
		for (var item : List.of(Items.GRAVEL, Items.SAND, Items.SNOW_BLOCK, Items.RED_SAND, Items.WHITE_CONCRETE_POWDER)) {
			var sample = new ItemStack(item);
			helper.assertTrue(GrainTool.output(sample).is(Block.byItem(item)), "Offhand sample " + item);
		}
		helper.assertTrue(GrainTool.output(new ItemStack(Items.SNOW)).is(Blocks.SNOW_BLOCK)
				&& GrainTool.output(new ItemStack(Items.POWDER_SNOW_BUCKET)).is(Blocks.POWDER_SNOW)
				&& GrainTool.isPowder(Blocks.POWDER_SNOW.defaultBlockState())
				&& GrainTool.isSnow(Blocks.POWDER_SNOW.defaultBlockState()), "Snow samples");
		helper.assertTrue(GrainTool.output(ItemStack.EMPTY).isAir()
				&& GrainTool.output(new ItemStack(Items.STONE)).isAir()
				&& GrainTool.output(new ItemStack(Items.SUSPICIOUS_SAND)).isAir(), "Invalid sample changed selection");
		shovel.useOn(new UseOnContext(player, hand, hit));
		player.stopUsingItem();
		helper.assertTrue(powder.getCount() == 2 && world.isEmptyBlock(origin), "Shovel consumed blocks or created a deposit");
		player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
		helper.assertTrue(!shovel.useOn(new UseOnContext(player, hand, hit)).consumesAction() && !player.isUsingItem(),
				"Empty offhand reused the last sample");
		var cargo = new GrainSnapshot(List.of(new GrainSnapshot.Bin(0, Blocks.SNOW_BLOCK.defaultBlockState(), 24),
				new GrainSnapshot.Bin(1, Blocks.BLUE_CONCRETE_POWDER.defaultBlockState(), 15),
				new GrainSnapshot.Bin(2, Blocks.SNOW_BLOCK.defaultBlockState(), 11),
				new GrainSnapshot.Bin(3, Blocks.AIR.defaultBlockState(), 5)));
		helper.assertTrue(GrainSnapshot.load(cargo.save(), true).equals(cargo) && cargo.total() == 55, "Layered cargo reload");
		helper.assertTrue(!new GrainSnapshot(List.of(new GrainSnapshot.Bin(0, Blocks.STONE.defaultBlockState(), 1))).valid(true), "Unknown material");
		helper.assertTrue(!new GrainSnapshot(List.of(new GrainSnapshot.Bin(4, Blocks.SAND.defaultBlockState(), 1))).valid(true), "Bad layer");
		checkRegionLedger(helper, cargo);
		var commands = world.getServer().getCommands().getDispatcher();
		var source = world.getServer().createCommandSourceStack().withLevel(world);
		helper.assertTrue(!commands.parse("yearecho clear snow", source).getReader().canRead()
				&& commands.parse("yearecho clear", source.withPermission(0)).getReader().canRead(), "Clear permissions");
		var basin = new FlyingBasinEntity(YearEchoEntityTypes.FLYING_BASIN.get(), world);
		basin.setPos(origin.getBottomCenter());
		basin.vesselId(117);
		basin.cargo(cargo);
		world.addFreshEntity(basin);
		player.setItemInHand(hand, powder);
		basin.interact(player, hand);
		helper.assertTrue(powder.getCount() == 2 && basin.isAlive(), "Filled basin from a vanilla stack");
		player.setItemInHand(hand, ItemStack.EMPTY);
		player.setShiftKeyDown(true);
		basin.interact(player, hand);
		player.setShiftKeyDown(false);
		helper.assertTrue(GrainTool.vesselId(player.getMainHandItem()) == 117 && !basin.isAlive(), "Basin handoff");
		helper.assertTrue(GrainSnapshot.read(player.getMainHandItem()).equals(cargo), "Basin lost cargo");
		helper.assertTrue(PropPlacement.place(player, hand, hit) == InteractionResult.PASS, "Loaded basin intercepted pouring");
		player.getMainHandItem().useOn(new UseOnContext(player, hand, hit));
		helper.assertTrue(player.isUsingItem(), "Loaded basin did not tip");
		player.stopUsingItem();
		checkBasinPlacement(helper, player, hit, false, GrainSnapshot.EMPTY, 1);
		checkBasinPlacement(helper, player, hit, true, GrainSnapshot.EMPTY, -1);
		checkBasinAim(helper, player, hit);
		checkBasinPlacement(helper, player, hit, true, cargo, 1);
		checkDustpanAndBroom(helper, player, origin, hit, cargo);
		helper.succeed();
	}

	private static void checkRegionLedger(GameTestHelper helper, GrainSnapshot cargo) {
		var world = helper.getLevel();
		var archive = new RegionLedger();
		var first = archive.update(42, 12, 0, cargo);
		helper.assertTrue(first.snapshot().total() == 50, "Ground paper was archived");
		var paperOnly = new GrainSnapshot(List.of(cargo.bins().getLast()));
		helper.assertTrue(archive.update(44, 12, 0, paperOnly) == null, "Paper created a region");
		helper.assertTrue(first.equals(archive.update(42, 14, 0, GrainSnapshot.EMPTY)), "Stale update overwrote a newer region");
		var restored = RegionLedger.read(archive.save(new CompoundTag(), world.registryAccess()), world.registryAccess());
		helper.assertTrue(restored.namespace().equals(archive.namespace()) && first.equals(restored.find(42, 15)), "Region lost on reload");
		helper.assertTrue(restored.find(42, 13 + RegionLedger.LIFETIME) == null, "Expired region returned");
		var mixed = new GrainSnapshot(List.of(new GrainSnapshot.Bin(2 << 26, Blocks.SNOW_BLOCK.defaultBlockState(), 7, 43),
				new GrainSnapshot.Bin(1, Blocks.BLUE_CONCRETE_POWDER.defaultBlockState(), 8, 74), cargo.bins().getLast()));
		helper.assertTrue(GrainSnapshot.load(mixed.save(), false).equals(mixed), "Lifetime lost on reload");
		var generation = archive.namespace();
		var region = archive.update(43, 15, 0, mixed);
		helper.assertTrue(region.snapshot().total() == 15, "Mixed region retained paper");
		var legacy = archive.save(new CompoundTag(), world.registryAccess());
		var regions = legacy.getList("Regions", Tag.TAG_COMPOUND);
		regions.getCompound(0).merge(paperOnly.save());
		regions.getCompound(1).merge(mixed.save());
		var migrated = RegionLedger.read(legacy, world.registryAccess());
		helper.assertTrue(migrated.find(42, 16) == null && region.equals(migrated.find(43, 16)), "Legacy paper survived reload");
		helper.assertTrue(migrated.update(43, 16, region.version(), paperOnly) == null && migrated.find(43, 16) == null,
				"Paper-only update retained a region");
		archive.clear(GrainClear.SNOW);
		helper.assertTrue(!generation.equals(archive.namespace()) && archive.find(43, 16).snapshot().total() == 8, "Snow clear");
		archive.clear(GrainClear.PAPER);
		helper.assertTrue(archive.find(43, 16).snapshot().total() == 8, "Paper clear");
		archive.clear(GrainClear.SAND);
		helper.assertTrue(archive.find(43, 16) == null, "Powder clear");
	}

	private static void checkDustpanAndBroom(GameTestHelper helper, Player player, BlockPos origin, BlockHitResult hit, GrainSnapshot cargo) {
		var world = helper.getLevel();
		var hand = InteractionHand.MAIN_HAND;
		var pan = new ItemStack(YearEchoItems.DUSTPAN.get());
		GrainTool.identify(pan, 221);
		cargo.write(pan);
		player.setItemInHand(hand, pan);
		pan.inventoryTick(world, player, 0, true);
		helper.assertTrue(!GrainSnapshot.hasLoad(pan) && GrainTool.vesselId(pan) == 0, "Legacy dustpan kept its cargo");
		helper.assertTrue(!pan.use(world, player, hand).getResult().consumesAction() && !player.isUsingItem(), "Dustpan started pouring");
		player.setShiftKeyDown(true);
		pan.useOn(new UseOnContext(player, hand, hit));
		helper.assertTrue(world.getBlockEntity(origin) instanceof GrainCell, "Dustpan placement failed");
		helper.assertTrue(world.getBlockState(origin).getCollisionShape(world, origin).isEmpty(), "Placed pan blocks walking");
		var placed = (GrainCell) world.getBlockEntity(origin);
		var saved = new CompoundTag();
		saved.put("PanLoad", cargo.save());
		saved.putInt("Key", 221);
		placed.loadWithComponents(saved, world.registryAccess());
		var clean = placed.saveWithoutMetadata(world.registryAccess());
		helper.assertTrue(!clean.contains("PanLoad") && !clean.contains("Key"), "Placed dustpan stored a load");
		player.setItemInHand(hand, ItemStack.EMPTY);
		player.setShiftKeyDown(false);
		var panHit = new BlockHitResult(origin.getBottomCenter().add(0, .16, 0), Direction.UP, origin, false);
		world.getBlockState(origin).useWithoutItem(world, player, panHit);
		var pickedUp = player.getMainHandItem();
		helper.assertTrue(pickedUp.is(YearEchoItems.DUSTPAN.get()) && world.isEmptyBlock(origin)
				&& !GrainSnapshot.hasLoad(pickedUp) && GrainTool.vesselId(pickedUp) == 0, "Dustpan pickup returned cargo");
		player.setItemInHand(hand, new ItemStack(YearEchoItems.BROOM.get()));
		player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(YearEchoItems.DUSTPAN.get()));
		player.setShiftKeyDown(true);
		Vec3 far = player.position().add(0, 0, 4);
		helper.assertTrue(SweepPath.target(player, far, 1).subtract(player.position()).horizontalDistance() <= 1.201,
				"Paired dustpan reached too far");
		player.setShiftKeyDown(false);
		helper.assertTrue(SweepPath.target(player, far, 1).equals(far), "Ordinary broom lost its target");
		var area = new SweepArea(player, origin.getBottomCenter(), 1.5);
		helper.assertTrue(area.strength(area.center.add(1, 0, 0)) > 0 && area.strength(area.center.add(1.2, 0, 1.2)) == 0, "Sweep circle");
		var sweep = new SweepPath(area.center, area.forward, area.radius, false, false);
		var reverse = new SweepPath(area.center, area.forward, area.radius, false, true);
		helper.assertTrue(sweep.point(1).distanceTo(reverse.point(0)) < .001 && sweep.tangent(.5).dot(reverse.tangent(.5)) < -.99,
				"Broom did not reverse across the same arc");
		var gather = new SweepPath(area.center, area.forward, area.radius, true, false);
		helper.assertTrue(gather.point(1).distanceTo(gather.pan()) < .35 && gather.point(0).distanceTo(gather.pan()) > 1,
				"Brush missed the mouth of the dustpan");
	}
}
