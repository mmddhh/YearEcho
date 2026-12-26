package top.ctnstudio.yearecho.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.api.firework.BloomPattern;
import top.ctnstudio.yearecho.api.firework.FireworkProgram.Shot;
import top.ctnstudio.yearecho.api.firework.FireworkProgram;
import top.ctnstudio.yearecho.world.entity.firework.FirecrackerChainEntity;
import top.ctnstudio.yearecho.world.entity.firework.FireworkCarrierEntity;
import top.ctnstudio.yearecho.world.entity.firework.FireworkTubeEntity;
import top.ctnstudio.yearecho.world.entity.firework.LargeFireworkTubeEntity;
import top.ctnstudio.yearecho.world.block.firework.ShowBlock;
import top.ctnstudio.yearecho.common.firework.ShowEditing;
import top.ctnstudio.yearecho.common.firework.ShowItems;
import top.ctnstudio.yearecho.common.gameplay.firecracker.fuse.FuseState;
import top.ctnstudio.yearecho.common.gameplay.placement.PropPlacement;
import top.ctnstudio.yearecho.registry.YearEchoBlocks;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import top.ctnstudio.yearecho.registry.YearEchoItems;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

class SalvoChecks {
	private static void checkSavedSalvo(GameTestHelper helper, Player player, BlockPos pos, int interval) {
		var level = helper.getLevel();
		var stack = new ItemStack(YearEchoItems.FIREWORK_TUBE_NORMAL.get());
		if (interval != 20) {
			ShowItems.write(stack, new FireworkProgram(3, interval, Collections.nCopies(4, Shot.festival())).encode());
		}
		ShowItems.progress(stack, 1);
		var tube = (FireworkTubeEntity) PropPlacement.create(level, stack, player);
		tube.setPos(pos.getCenter());
		tube.ignite(null);
		var saved = tube.saveWithoutId(new CompoundTag());
		int total = interval == 20 ? FireworkTubeEntity.DEFAULT_FUSE_TICKS : 3;
		helper.assertTrue(saved.getInt("FuseTotalTicks") == total && tube.fuseRemainingRatio(0.5F) == (total - 0.5F) / total,
				"Incorrect initial fuse duration or interpolation");
		saved.putInt("FuseTicks", 0);
		saved.putInt("ShowWait", interval);
		tube.load(saved);
		helper.assertTrue(tube.getFuseTotalTicks() == total && tube.shouldHideFuse() && tube.fuseRemainingRatio(0) == 0,
				"Burned fuse reappeared during a saved salvo");
		for (int tick = 1; tick <= 3 * interval; tick++) {
			tube.tick();
			var rockets = level.getEntitiesOfClass(FireworkRocketEntity.class, new AABB(pos).inflate(3));
			helper.assertTrue(rockets.size() == (tick % interval == 0 ? 1 : 0), "Saved interval " + interval + " at " + tick);
			for (var rocket : rockets) {
				rocket.discard();
			}
			if (tick == interval + 2) {
				tube.load(tube.saveWithoutId(new CompoundTag()));
			}
		}
		helper.assertTrue(tube.isSpentTube(), "Saved salvo did not finish");
	}

	private static void checkPlayerShot(GameTestHelper helper, Player player, ItemStack stack, long due, int shot, boolean held) {
		var level = helper.getLevel();
		var candle = YearEchoItems.FIREWORK_TUBE_LONG.get();
		var fuse = stack.get(YearEchoDataComponents.FUSE.get());
		var consumed = new HashSet<UUID>();
		var bursts = new ArrayList<Runnable>();
		helper.assertTrue(fuse != null && fuse.deadline() == due && !candle.tickSalvo(level, player, stack, due - 1, consumed, bursts),
				"Wrong deadline for long tube shot " + shot);
		helper.assertTrue(candle.tickSalvo(level, player, stack, due, consumed, bursts) && ShowItems.progress(stack) == shot
				&& !candle.tickSalvo(level, player, stack, due, consumed, bursts), "Wrong long tube progress at shot " + shot);
		var rockets = level.getEntitiesOfClass(FireworkRocketEntity.class, player.getBoundingBox().inflate(3));
		helper.assertTrue(rockets.size() == 1, "Expected a single rocket per shot");
		var rocket = rockets.get(0);
		var program = FireworkProgram.decode(ShowItems.data(stack));
		if (program != null) {
			var payload = FireworkProgram.decode(ShowItems.data(rocket.getItem()));
			helper.assertTrue(payload != null && payload.shot(0).equals(program.shot(shot - 1)), "Wrong shot loaded from program");
		}
		if (held) {
			helper.assertTrue(bursts.isEmpty() && rocket.getDeltaMovement().dot(player.getLookAngle()) > 0.9,
					"Held shot did not follow the player aim");
			rocket.discard();
		} else {
			helper.assertTrue(bursts.size() == 1 && rocket.position().equals(player.getBoundingBox().getCenter()),
					"Inventory shot missed the player");
			bursts.forEach(Runnable::run);
			helper.assertTrue(rocket.isRemoved(), "Inventory rocket survived the server tick");
		}
	}

	private static void checkPlayerSalvo(GameTestHelper helper, Player player, BlockPos rack) {
		var level = helper.getLevel();
		long now = FuseState.now(level);
		var main = InteractionHand.MAIN_HAND;
		var off = InteractionHand.OFF_HAND;
		var candle = YearEchoItems.FIREWORK_TUBE_LONG.get();
		player.setItemInHand(main, new ItemStack(candle));
		player.setItemInHand(off, ItemStack.EMPTY);
		candle.use(level, player, main);
		helper.assertTrue(!player.getMainHandItem().has(YearEchoDataComponents.FUSE.get()), "Long tube lit without an igniter");
		player.setItemInHand(off, new ItemStack(Items.FIRE_CHARGE, 2));
		candle.use(level, player, main);
		candle.use(level, player, main);
		helper.assertTrue(!player.isUsingItem() && player.getOffhandItem().getCount() == 1, "Long tube consumed a second igniter");
		var lit = player.getMainHandItem();
		checkPlayerShot(helper, player, lit, now + 16, 1, true);
		player.setItemInHand(main, player.getOffhandItem());
		player.setItemInHand(off, lit);
		checkPlayerShot(helper, player, player.getOffhandItem(), now + 36, 2, true);
		var inventory = player.getInventory();
		inventory.setItem(9, lit);
		player.setItemInHand(off, ItemStack.EMPTY);
		checkPlayerShot(helper, player, inventory.getItem(9), now + 56, 3, false);
		player.containerMenu.setCarried(inventory.removeItemNoUpdate(9));
		checkPlayerShot(helper, player, player.containerMenu.getCarried(), now + 76, 4, false);
		player.setItemInHand(off, player.getMainHandItem());
		player.setItemInHand(main, player.containerMenu.getCarried());
		player.containerMenu.setCarried(ItemStack.EMPTY);
		checkPlayerShot(helper, player, player.getMainHandItem(), now + 96, 5, true);
		checkPlayerShot(helper, player, player.getMainHandItem(), now + 116, 6, true);
		candle.use(level, player, main);
		helper.assertTrue(ShowItems.isSpentTube(lit) && !lit.has(YearEchoDataComponents.FUSE.get())
				&& player.getOffhandItem().getCount() == 1, "Spent tube lost its shell or used an igniter");

		var partial = new ItemStack(candle);
		ShowItems.progress(partial, 2);
		var shots = new ArrayList<>(Collections.nCopies(6, Shot.festival()));
		shots.set(2, new Shot(FireworkProgram.Shape.RING, 0x112233, 0x445566, -1, false, true, 2, 10, 12, 64, 32,
				FireworkProgram.Trigger.IMPACT, FireworkProgram.Action.BLOOM, 0L));
		var program = new FireworkProgram(3, 5, shots);
		ShowItems.apply(partial, program);
		player.setItemInHand(main, player.getOffhandItem());
		player.setItemInHand(off, partial);
		candle.use(level, player, off);
		lit = player.getOffhandItem();
		player.setItemInHand(off, ItemStack.EMPTY);
		inventory.setItem(9, lit);
		checkPlayerShot(helper, player, inventory.getItem(9), now + 3, 3, false);
		player.setItemInHand(main, inventory.removeItemNoUpdate(9));
		var next = lit.get(YearEchoDataComponents.FUSE.get());
		helper.assertTrue(next != null && next.deadline() == now + 8, "Programmed interval lost");
		lit.set(YearEchoDataComponents.FUSE.get(), next.withRemaining(now, 2));
		ShowBlock.interact(level, rack, player, main);
		var mounted = level.getEntitiesOfClass(FireworkTubeEntity.class, new AABB(rack).inflate(2), tube -> tube.onRack(rack));
		helper.assertTrue(mounted.size() == 1 && player.getMainHandItem().isEmpty(), "Lit tube duplicated on the rack");
		var tube = mounted.get(0);
		tube.tick();
		var recovered = tube.recoveryStack();
		helper.assertTrue(tube.isIgnited() && tube.getFuseTicks() == 0 && ShowItems.progress(recovered) == 3
						&& !recovered.has(YearEchoDataComponents.FUSE.get()) && ShowItems.data(recovered).equals(program.encode()),
				"Rack restarted the fuse or lost the loaded program");
		tube.load(tube.saveWithoutId(new CompoundTag()));
		tube.tick();
		helper.assertTrue(ShowItems.progress(tube.recoveryStack()) == 4, "Rack lost the remaining interval on reload");
		tube.discard();
		for (var launch : level.getEntitiesOfClass(FireworkRocketEntity.class, new AABB(rack).inflate(3))) {
			launch.discard();
		}
	}

	private static void checkHeldChain(GameTestHelper helper, Player player) {
		var level = helper.getLevel();
		var hand = InteractionHand.MAIN_HAND;
		var held = new ItemStack(YearEchoItems.FIRECRACKER_CHAIN.get());
		player.setItemInHand(hand, held);
		player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.FIRE_CHARGE));
		var before = player.getDeltaMovement();
		float initialHealth = player.getHealth();
		held.use(level, player, hand);
		held = player.getMainHandItem();
		for (int tick = 0; tick <= 46; tick++) {
			FirecrackerChainEntity.tickHeld(level, player, held, FuseState.now(level) + tick);
			helper.assertTrue(tick == 46 ? held.isEmpty() : FirecrackerChainEntity.popped(held) == 1 + tick / 2,
					"Incorrect held pop at tick " + tick);
			helper.assertTrue(player.getHealth() == initialHealth && player.getDeltaMovement().equals(before),
					"Hand-held chain applied blast impact");
		}
	}

	static void run(GameTestHelper helper, Player player, BlockPos pos) {
		var level = helper.getLevel();
		checkChainAndRecipes(helper, player, pos);
		helper.assertTrue(FireworkProgram.decode("v1;1;0;" + Shot.festival().encode()) == null, "Invalid interval accepted");
		helper.assertTrue(FireworkProgram.DEFAULT_INTERVAL == 20, "Expected one second between shots");
		checkSavedSalvo(helper, player, pos, 20);
		checkSavedSalvo(helper, player, pos, 5);
		checkTubeLifecycle(helper, player, pos);
		checkWorkbenchAndRack(helper, player, pos);
		var hand = InteractionHand.MAIN_HAND;
		player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
		player.setItemInHand(hand, new ItemStack(YearEchoItems.FIREWORK_TUBE_LARGE.get()));
		ShowBlock.interact(level, pos, player, hand);
		var large = level.getEntitiesOfClass(LargeFireworkTubeEntity.class, new AABB(pos).inflate(3)).get(0);
		helper.assertTrue(!player.startRiding(large), "Large tube still rideable");
		level.setBlockAndUpdate(pos.below(), Blocks.REDSTONE_BLOCK.defaultBlockState());
		large.tick();
		helper.assertTrue(large.isIgnited() && large.carriedBasin() == null, "Rack redstone did not start the salvo");
		int remaining = large.getFuseTicks() + 7 * FireworkProgram.DEFAULT_INTERVAL + 5;
		for (int tick = 0; tick < remaining; tick++) {
			large.tick();
		}
		helper.assertTrue(large.onRack(pos) && !large.isRemoved() && !large.isIgnited() && large.isSpentTube(),
				"Powered rack did not retain an empty tube");
		var launches = level.getEntitiesOfClass(FireworkRocketEntity.class, new AABB(pos).inflate(5));
		helper.assertTrue(launches.size() == 8, "Powered rack repeated the salvo");
		for (var launch : launches) {
			launch.discard();
		}
		ShowBlock.interact(level, pos, player, hand);
		boolean foundEmpty = false;
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ItemStack recoveredTube = player.getInventory().getItem(slot);
			if (ShowItems.progress(recoveredTube) == 8) {
				foundEmpty = true;
			}
		}
		helper.assertTrue(large.isRemoved() && foundEmpty, "Unloading the rack lost the spent tube");
		level.setBlockAndUpdate(pos.below(), Blocks.AIR.defaultBlockState());
		level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
	}

	private static void checkChainAndRecipes(GameTestHelper helper, Player player, BlockPos pos) {
		var level = helper.getLevel();
		checkHeldChain(helper, player);
		var chain = (FirecrackerChainEntity) PropPlacement.create(level,
				new ItemStack(YearEchoItems.FIRECRACKER_CHAIN.get()), player);
		chain.setPos(pos.getCenter());
		var box = chain.localContactBounds();
		var sections = EntityContactBoxes.at(chain).parts();
		helper.assertTrue(sections.size() == 6 && FirecrackerChainEntity.PER_SECTION == 4
						&& sections.stream().allMatch(part -> Math.abs(part.halfExtents().y - 1.0 / 12) < 1e-6),
				"Expected six physical sections of four crackers each");
		helper.assertTrue(box.getXsize() == 0.5 && box.getYsize() == 1 && box.getZsize() == 0.5,
				"Incorrect chain collision box");
		var target = new ArmorStand(level, pos.getX() + 1.5, pos.getY() + 0.5, pos.getZ() + 0.5);
		target.setNoGravity(true);
		helper.assertTrue(level.addFreshEntity(target), "Could not add chain knockback target");
		float health = target.getHealth();
		chain.ignite(level, player.getUUID());
		for (int tick = 1; tick <= 48; tick++) {
			chain.tick();
			if (tick == 2) {
				var motion = target.getDeltaMovement();
				helper.assertTrue(motion.x > 0 && motion.length() < 0.1, "Expected a small outward chain push");
				helper.assertTrue(target.getHealth() == health, "Chain caused damage");
				target.discard();
			}
			helper.assertTrue(chain.getPoppedCount() == tick / 2 && chain.isRemoved() == (tick == 48),
					"Unexpected chain progress at tick " + tick);
		}
		var recipes = level.getServer().getRecipeManager();
		for (String name : List.of("firework_rocket", "firework_rocket_simple", "firework_star", "firework_star_fade")) {
			helper.assertTrue(recipes.byKey(ResourceLocation.withDefaultNamespace(name)).isPresent(), "Missing vanilla recipe: " + name);
		}
		helper.assertTrue(recipes.byKey(YearEcho.id("firework_inheritance")).isEmpty(), "Legacy tube assembly is still registered");

		for (BlockPos cell : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(2, 3, 1))) {
			level.setBlockAndUpdate(cell, Blocks.AIR.defaultBlockState());
		}
		player.setShiftKeyDown(false);
		player.setPos(pos.getCenter().add(2, 0, 0));
		for (var shape : FireworkProgram.Shape.values()) {
			var shot = new Shot(shape, 0x123456, 0xffa040, 0x111111, true, true, 3, 20, 12, 64, 30,
					FireworkProgram.Trigger.TIMER, FireworkProgram.Action.BLOOM, -1L);
			var standard = new Shot(shape, 0xffffff, 0xffff00, -1, false, false, 1, 10, 10, 96, 40,
					FireworkProgram.Trigger.TIMER, FireworkProgram.Action.BLOOM, 0L);
			helper.assertTrue(standard.usesVanillaBloom() == (shape.ordinal() < 5) && !shot.usesVanillaBloom(), "Wrong bloom route: " + shape);
			for (int point = 0; point < BloomPattern.pointCount(standard); point++) {
				helper.assertTrue(Double.isFinite(BloomPattern.point(standard, point, 0.8).lengthSqr()), "Invalid preview: " + shape);
			}
			var test = new FireworkProgram(10, 5, Collections.nCopies(8, shot));
			helper.assertTrue(FireworkProgram.decode(test.encode()).shot(7).equals(shot), "Shot round trip " + shape);
			for (int index = 0; index < shot.density(); index++) {
				helper.assertTrue(Double.isFinite(BloomPattern.point(shot, index, 0.75).lengthSqr()), "Invalid bloom " + shape);
			}
		}
	}

	private static void checkTubeLifecycle(GameTestHelper helper, Player player, BlockPos pos) {
		var level = helper.getLevel();
		for (var item : List.of(YearEchoItems.FIREWORK_TUBE_NORMAL.get(), YearEchoItems.FIREWORK_TUBE_LARGE.get(), YearEchoItems.FIREWORK_TUBE_LONG.get())) {
			var stack = new ItemStack(item);
			int count = stack.is(YearEchoItems.FIREWORK_TUBE_LARGE.get()) ? 8 : stack.is(YearEchoItems.FIREWORK_TUBE_LONG.get()) ? 6 : 4;
			helper.assertTrue(ShowItems.count(stack) == count, "Bad capacity");
			var wired = (FireworkCarrierEntity) PropPlacement.create(level, stack, player);
			wired.setPos(pos.getCenter());
			wired.igniteFromWire(player.getUUID());
			helper.assertTrue(wired.getFuseTotalTicks() == 1 && !wired.shouldHideFuse(), "Incorrect wire fuse");
			wired.tick();
			helper.assertTrue(ShowItems.progress(wired.recoveryStack()) == 1, "Wire delayed the first shot");
			for (var rocket : level.getEntitiesOfClass(FireworkRocketEntity.class, new AABB(pos).inflate(3))) {
				rocket.discard();
			}
			var tube = (FireworkCarrierEntity) PropPlacement.create(level, stack, player);
			tube.setPos(pos.getCenter());
			if (tube instanceof FireworkTubeEntity normal) {
				normal.ignite(null);
			}
			if (tube instanceof LargeFireworkTubeEntity large) {
				large.ignite(null);
			}
			int fuse = tube.getFuseTicks();
			int seen = 0;
			var ports = new HashSet<Vec3>();
			for (int tick = 1; tick <= fuse + (count - 1) * FireworkProgram.DEFAULT_INTERVAL; tick++) {
				var mouth = tube.launchPosition(1.0F);
				var center = tube.mouthPosition();
				helper.assertTrue(center.x == tube.getX() && center.z == tube.getZ() && center.y == mouth.y,
						"Ready spark left the center of the tube");
				tube.tick();
				helper.assertTrue(tube.shouldHideFuse() == (tick >= fuse), "Fuse visibility at tick " + tick);
				var spawned = level.getEntitiesOfClass(FireworkRocketEntity.class, new AABB(pos).inflate(3));
				int expected = tick >= fuse && (tick - fuse) % FireworkProgram.DEFAULT_INTERVAL == 0 ? 1 : 0;
				helper.assertTrue(spawned.size() == expected, "Wrong volley at tick " + tick + " for " + item);
				for (var rocket : spawned) {
					helper.assertTrue(mouth.equals(rocket.position()), "Shot missed the selected launch port");
					helper.assertTrue(ports.add(rocket.position()), "Repeated launch position at shot " + seen);
					helper.assertTrue(rocket.getItem().has(YearEchoDataComponents.FIREWORK_TUBE_LAUNCH.get()), "Missing tube-only launch marker");
					var colors = ShowItems.initial(rocket.getItem());
					helper.assertTrue(colors.primary() == FireworkProgram.RED && colors.secondary() == FireworkProgram.GOLD, "Default colors lost");
					rocket.discard();
					seen++;
				}
				helper.assertTrue(tube.position().distanceToSqr(pos.getCenter()) < 0.001, "Ground tube moved");
				if (tick == fuse + 2) {
					var restored = (FireworkCarrierEntity) PropPlacement.create(level, stack, player);
					restored.load(tube.saveWithoutId(new CompoundTag()));
					tube = restored;
				}
			}
			helper.assertTrue(seen == count && !tube.isRemoved() && !tube.isIgnited()
					&& ShowItems.isSpentTube(tube.recoveryStack()), "Expected a spent tube after the last shot");
			var empty = (FireworkCarrierEntity) PropPlacement.create(level, stack, player);
			empty.load(tube.saveWithoutId(new CompoundTag()));
			empty.armChainFuse(level, player.getUUID(), 0);
			helper.assertTrue(empty.isSpentTube() && !empty.isIgnited() && empty.shouldHideFuse()
					&& empty.fuseRemainingRatio(0) == 0 && ShowItems.progress(empty.recoveryStack()) == count,
					"Spent tube lost its state on reload or chain ignition");
		}
	}

	private static void checkWorkbenchAndRack(GameTestHelper helper, Player player, BlockPos pos) {
		var level = helper.getLevel();
		level.setBlockAndUpdate(pos, YearEchoBlocks.FIREWORK_WORKBENCH.get().defaultBlockState());
		var rocket = new ItemStack(Items.FIREWORK_ROCKET);
		var firstStar = ShowItems.effects(Shot.festival()).explosions().get(0);
		var stars = new Fireworks(3, List.of(firstStar, firstStar));
		rocket.set(DataComponents.FIREWORKS, stars);
		player.setItemInHand(InteractionHand.MAIN_HAND, rocket);
		String data = new FireworkProgram(3, 5, List.of(Shot.festival())).encode();
		ShowEditing.save(player, pos, ShowEditing.revision(rocket) + 1, data);
		helper.assertTrue(ShowItems.data(rocket).isEmpty(), "Stale edit accepted");
		ShowEditing.save(player, pos, ShowEditing.revision(rocket), data);
		helper.assertTrue(ShowItems.data(rocket).equals(data), "Workbench didn't apply");
		helper.assertTrue(ShowItems.inherited(rocket).explosions().size() == 2, "Workbench removed second star");
		for (var item : List.of(Items.FIREWORK_ROCKET, YearEchoItems.FIREWORK_TUBE_NORMAL.get(), YearEchoItems.FIREWORK_TUBE_LARGE.get(), YearEchoItems.FIREWORK_TUBE_LONG.get())) {
			var stack = new ItemStack(item, 2);
			stack.set(DataComponents.CUSTOM_NAME, Component.literal("Sample"));
			stack.set(DataComponents.FIREWORKS, stars);
			ShowItems.apply(stack, new FireworkProgram(3, 5, Collections.nCopies(ShowItems.count(stack), Shot.festival())));
			if (item != Items.FIREWORK_ROCKET) {
				ShowItems.progress(stack, 2);
			}
			var original = (FireworkCarrierEntity) PropPlacement.create(level, stack, player);
			original.setWaterproof(true);
			var restored = (FireworkCarrierEntity) PropPlacement.create(level, new ItemStack(item), player);
			restored.load(original.saveWithoutId(new CompoundTag()));
			var remote = (FireworkCarrierEntity) PropPlacement.create(level, new ItemStack(item), player);
			remote.getEntityData().assignValues(restored.getEntityData().getNonDefaultValues());
			var picked = remote.getPickedResult(new EntityHitResult(remote));
			helper.assertTrue(picked != null && picked.getCount() == 1 && ItemStack.isSameItemSameComponents(picked, original.recoveryStack())
							&& ShowItems.inherited(picked).explosions().size() == 2 && ShowItems.progress(picked) == ShowItems.progress(stack)
							&& picked.getHoverName().getString().equals("Sample") && ShowItems.data(picked).equals(ShowItems.data(stack)),
					"Synced pick differs from recovered item: " + item);
			restored.setWaterproof(false);
			helper.assertTrue(ItemStack.isSameItemSameComponents(stack, restored.recoveryStack()), "Stale coating in recovered stack");
		}
		level.setBlockAndUpdate(pos, YearEchoBlocks.FIREWORK_RACK.get().defaultBlockState());
		ShowBlock.interact(level, pos, player, InteractionHand.MAIN_HAND);
		var mounted = level.getEntitiesOfClass(FireworkCarrierEntity.class, new AABB(pos).inflate(2), holder -> holder.onRack(pos));
		helper.assertTrue(mounted.size() == 1 && rocket.isEmpty(), "Rack did not load: " + mounted.size() + " / " + rocket + " / " + level.getBlockState(pos.above()));
		var holder = mounted.get(0);
		player.setShiftKeyDown(true);
		ShowBlock.interact(level, pos, player, InteractionHand.MAIN_HAND);
		helper.assertTrue(holder.getPhysicsRotation(1.0F).transformUnitPositiveY(new Vector3f()).x > 0.4F, "Rack did not turn");
		player.setShiftKeyDown(false);
		ShowBlock.interact(level, pos, player, InteractionHand.MAIN_HAND);
		int recovered = 0;
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			if (ShowItems.data(player.getInventory().getItem(slot)).equals(data)) {
				recovered++;
			}
		}
		helper.assertTrue(holder.isRemoved() && recovered == 1, "Rack did not return a single configured rocket");
		var standalone = (FireworkTubeEntity) PropPlacement.create(level, holder.recoveryStack(), player);
		standalone.mount(pos, new Vec3(0, 1, 0));
		standalone.ignite(null);
		int fuseTicks = standalone.getFuseTicks();
		for (int tick = 0; tick < fuseTicks; tick++) {
			standalone.tick();
		}
		helper.assertTrue(!standalone.isRemoved() && !standalone.mounted() && !standalone.isSalvo()
				&& standalone.getDeltaMovement().y > 0.9, "Programmed rocket did not detach and launch");
		helper.assertTrue(level.getEntitiesOfClass(FireworkRocketEntity.class, new AABB(pos).inflate(3)).isEmpty(),
				"Physical rocket spawned a second projectile");
		standalone.tick();
		helper.assertTrue(standalone.getFlightTicks() == 1 && standalone.getY() > pos.getY() + 1, "Physical rocket did not fly");
		standalone.discard();
		checkPlayerSalvo(helper, player, pos);
	}
}
