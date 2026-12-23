package top.ctnstudio.yearecho.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Quaternionf;
import top.ctnstudio.yearecho.api.physics.BlastField;
import top.ctnstudio.yearecho.common.entity.firecracker.BigRedFirecracker;
import top.ctnstudio.yearecho.common.entity.firecracker.FlyingBasinEntity;
import top.ctnstudio.yearecho.common.entity.firework.FirecrackerChainEntity;
import top.ctnstudio.yearecho.common.entity.firework.FireworkTubeEntity;
import top.ctnstudio.yearecho.common.entity.physics.PhysicsItemEntity;
import top.ctnstudio.yearecho.common.entity.physics.PhysicsPropEntity;
import top.ctnstudio.yearecho.common.entity.physics.PropRopeSolver;
import top.ctnstudio.yearecho.common.entity.physics.SegmentContacts;
import top.ctnstudio.yearecho.common.entity.projectile.firecracker.ThrownFirecracker;
import top.ctnstudio.yearecho.common.recipe.StickyFirecrackerRecipe;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypeTags;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;
import top.ctnstudio.yearecho.registry.YearEchoItems;
import top.ctnstudio.yearecho.util.collision.ContactManifold;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;
import top.ctnstudio.yearecho.util.collision.EntityMovementContacts;
import top.ctnstudio.yearecho.util.collision.OrientedBox;
import top.ctnstudio.yearecho.util.firecracker.FirecrackerAdhesion;
import top.ctnstudio.yearecho.util.firecracker.FirecrackerWaterproof;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@GameTestHolder()
@PrefixGameTestTemplate(false)
public class PropPhysicsGameTests {
	private static final String EMPTY_TEMPLATE = "bastion/mobs/empty";
	private static final String BATCH = "yearecho_prop_physics";
	private static final double CHAIN_HEIGHT = YearEchoEntityTypes.FIRECRACKER_CHAIN_BOUNDS.getYsize();
	private static final double CHAIN_RADIUS = YearEchoEntityTypes.FIRECRACKER_CHAIN_BOUNDS.getXsize() * 0.5;
	private static final int LONG_CHAIN_SIZE = 8;
	private static final double ROPE_LENGTH = 0.06;
	private static final double JOINT_LENGTH_TOLERANCE = 0.02;
	private static final double CHAIN_REACH_TOLERANCE = 0.04;
	private static final int CHUNK_PREPARATION_TICKS = 600;
	private static final int ENTITY_TICKING_RADIUS = 2;
	private static final int TEST_TIMEOUT_TICKS = 800;
	private static final TicketType<BlockPos> FIXTURE_TICKET =
			TicketType.create("yearecho_prop_gametest", BlockPos::compareTo, TEST_TIMEOUT_TICKS);

	@GameTest(template = EMPTY_TEMPLATE, batch = BATCH)
	public static void stickyFirecrackerLocksContactPose(GameTestHelper helper) {
		var level = helper.getLevel();
		var recipe = new StickyFirecrackerRecipe(CraftingBookCategory.MISC);
		var plain = new ItemStack(YearEchoItems.FIRECRACKER_NORMAL.get());
		var waxed = FirecrackerWaterproof.applyCoating(plain);
		var slime = new ItemStack(Items.SLIME_BALL);
		var input = CraftingInput.of(2, 1, List.of(slime, waxed));
		var sticky = recipe.assemble(input, level.registryAccess());
		helper.assertTrue(recipe.matches(input, level) && FirecrackerAdhesion.isSticky(sticky)
				&& FirecrackerWaterproof.hasCoating(sticky) && !FirecrackerAdhesion.isSticky(waxed), "Sticky coating lost stack data");
		helper.assertTrue(!recipe.matches(CraftingInput.of(2, 1, List.of(sticky, slime)), level)
				&& !recipe.matches(CraftingInput.of(3, 1, List.of(plain, slime, slime)), level), "Invalid sticky recipe");

		var wall = helper.absolutePos(new BlockPos(0, 16, 0));
		var anchor = new ThrownFirecracker(YearEchoEntityTypes.FIRECRACKER_NORMAL.get(), level);
		var stand = new ArmorStand(EntityType.ARMOR_STAND, level);
		var child = new ThrownFirecracker(YearEchoEntityTypes.FIRECRACKER_NORMAL.get(), level);
		child.setItem(sticky);
		try {
			level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
			Vec3 start = wall.getCenter().add(-2, 0, 0);
			child.setPos(start);
			child.setDeltaMovement(4, 0, 0);
			child.tick();
			helper.assertTrue(child.isRigidlyAttached() && !child.usesRopeSolver(), "Missed wall");
			Vec3 locked = child.position();
			child.setDeltaMovement(-5, 2, 0);
			child.setAngularVelocity(20, 25, 30);
			child.tick();
			helper.assertTrue(locked.distanceToSqr(child.position()) < 1.0E-10 && child.getDeltaMovement().equals(Vec3.ZERO),
					"Fixed wall contact moved");
			level.setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
			child.tick();
			helper.assertTrue(!child.isGlued(), "Missing wall retained contact");

			anchor.setPos(wall.getCenter());
			level.addFreshEntity(anchor);
			child.setPos(start);
			child.setDeltaMovement(4, 0, 0);
			child.tick();
			helper.assertTrue(child.isGluedTo(anchor) && !anchor.usesRopeSolver(), "Missed moving prop");
			Vec3 offset = child.position().subtract(anchor.position());
			CompoundTag saved = new CompoundTag();
			child.saveWithoutId(saved);
			var loaded = new ThrownFirecracker(YearEchoEntityTypes.FIRECRACKER_NORMAL.get(), level);
			loaded.load(saved);
			anchor.setPos(anchor.position().add(0, 1, 0));
			anchor.setPhysicsRotation(new Quaternionf().rotationY((float) Math.PI));
			loaded.tick();
			Vec3 expected = anchor.position().add(-offset.x, offset.y, -offset.z);
			helper.assertTrue(loaded.isRigidlyAttached() && FirecrackerAdhesion.isSticky(loaded.getItem())
					&& loaded.position().distanceToSqr(expected) < 1.0E-9
					&& Math.abs(loaded.getPhysicsRotation(1).y) > 0.999, "Prop pose changed after reload");
			loaded.discard();
			anchor.discard();
			child.tick();
			helper.assertTrue(!child.isGlued(), "Removed prop retained contact");

			stand.setPos(wall.getCenter());
			level.addFreshEntity(stand);
			child.setPos(start);
			child.setDeltaMovement(4, 0, 0);
			child.tick();
			helper.assertTrue(child.isGluedTo(stand), "Missed ordinary entity");
			var launched = new ThrownFirecracker(YearEchoEntityTypes.FIRECRACKER_NORMAL.get(), level);
			launched.setItem(sticky);
			launched.setPos(stand.position().add(0, 0.3, 0));
			launched.shootFromRotation(stand, 0, 0, 0, 1.5F, 0);
			launched.tick();
			helper.assertTrue(!launched.isGlued() && !launched.ignoresLaunchContact(stand), "Launcher contact protection failed");
			launched.discard();
			Vec3 before = child.position();
			stand.setPos(stand.position().add(0, 2, 0));
			child.tick();
			helper.assertTrue(child.position().distanceToSqr(before.add(0, 2, 0)) < 1.0E-9, "Entity contact stretched");
		} finally {
			anchor.discard();
			stand.discard();
			child.discard();
			level.setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
		}
		helper.succeed();
	}

	@GameTest(template = EMPTY_TEMPLATE, batch = BATCH, timeoutTicks = TEST_TIMEOUT_TICKS)
	public static void playerCrossesBasinRims(GameTestHelper helper) {
		BlockPos origin = new BlockPos(0, 32, 0);
		inTickingArea(helper, origin, 3, 3, () -> {
			var level = helper.getLevel();
			var first = new FlyingBasinEntity(YearEchoEntityTypes.FLYING_BASIN.get(), level);
			var next = new FlyingBasinEntity(YearEchoEntityTypes.FLYING_BASIN.get(), level);
			var player = helper.makeMockPlayer(GameType.SURVIVAL);
			Vec3 base = helper.absolutePos(origin).getBottomCenter().add(0, .8, 0);
			Vec3 start = base.add(.125, .375, 0);
			Vec3 stride = new Vec3(.05, 0, .06);
			BlockPos roof = BlockPos.containing(start).above(2);
			first.setPos(base);
			next.setPos(base.add(.875, .1, 0));
			try {
				helper.assertTrue(level.addFreshEntity(first) && level.addFreshEntity(next), "Basin fixture spawn");
				player.setPos(start);
				player.setOnGround(false);
				player.move(MoverType.SELF, stride);
				helper.assertTrue(player.position().distanceTo(start.add(stride).add(0, .09375, 0)) < .001,
						"Lost support at basin seam " + player.position().subtract(start));
				double top = player.getY();
				player.move(MoverType.SELF, new Vec3(0, -.078, 0));
				helper.assertTrue(player.onGround() && Math.abs(player.getY() - top) < .001, "Unstable rim support");
				player.setPos(start);
				player.move(MoverType.SELF, stride.add(0, .42, 0));
				helper.assertTrue(Math.abs(player.getY() - start.y - .42) < .001, "Jump gained extra step height");
				player.setPos(start);
				player.setOnGround(false);
				level.setBlockAndUpdate(roof, Blocks.STONE.defaultBlockState());
				player.move(MoverType.SELF, stride);
				helper.assertTrue(player.getX() < start.x + .013 && player.getY() <= start.y + .001, "Stepped into ceiling");
				player.setPos(start);
				player.move(MoverType.SELF, new Vec3(.2, 0, .06));
				helper.assertTrue(player.getX() < start.x + .013 && player.getY() <= start.y + .001, "Crossed rim below ceiling");
				// 服务端看到的倾斜铁盆比客户端预测位置偏左 0.02 格。
				first.setPhysicsRotation(new Quaternionf().rotateZ((float) Math.toRadians(5)));
				first.setPos(base.add(-.02, 0, 0));
				player.setPos(base.add(-.3, .34705034, 0));
				AABB before = player.getBoundingBox();
				AABB predicted = before.move(.12, .0392649, .08);
				helper.assertTrue(!EntityMovementContacts.hasNewPropCollision(player, predicted, before), "Shallow slope rejected");
				helper.assertTrue(EntityMovementContacts.hasNewPropCollision(player, predicted.move(0, -.05, 0), before),
						"Deep overlap accepted");
			} finally {
				first.discard();
				next.discard();
				level.removeBlock(roof, false);
			}
			helper.succeed();
		});
	}

	@GameTest(template = EMPTY_TEMPLATE, batch = "big_red")
	public static void bigRedContactImpulse(GameTestHelper helper) {
		var level = helper.getLevel();
		var origin = helper.absolutePos(new BlockPos(0, 12, 0)).getCenter();
		var red = new BigRedFirecracker(YearEchoEntityTypes.BIG_RED_FIRECRACKER.get(), level);
		red.setPos(origin);
		helper.assertTrue(red.getType().is(YearEchoEntityTypeTags.PHYSICS_BODIES), "Missing segmented physics tag");
		var field = new BlastField(level, origin.add(0, -0.5, 0), 1, 1);
		var expected = field.impulse(red.sectionBox(0, 1).bounds(), 1).scale(1 - 0.5 / field.range());
		helper.assertTrue(red.applyBlastImpulse(field, 1, 1) && red.sectionVelocity(0).distanceTo(expected) < 1E-7,
				"Big Red did not receive the shared blast field");
		helper.assertTrue(!red.applyBlastImpulse(origin.add(10, 0, 0), 1, 1, 1), "Blast reached a distant section");
		for (var prop : List.of(new ThrownFirecracker(YearEchoEntityTypes.FIRECRACKER_NORMAL.get(), level),
				new FireworkTubeEntity(YearEchoEntityTypes.FIREWORK_TUBE_NORMAL.get(), level),
				new FlyingBasinEntity(YearEchoEntityTypes.FLYING_BASIN.get(), level))) {
			red.setPos(origin);
			red.setDeltaMovement(new Vec3(.15, 0, 0));
			var shape = EntityContactBoxes.at(prop);
			var face = shape.parts().stream().min(Comparator.comparingDouble(part -> part.bounds().minX)).orElseThrow();
			prop.setPos(origin.subtract(face.center()).add(face.halfExtents().x + .16, 0, 0));
			helper.assertTrue(level.addFreshEntity(prop), "Missing contact prop");
			double mass = 1 / prop.massProperties().inverseMass;
			SegmentContacts.resolve(level, red, red.getBoundingBox());
			double speed = prop.getDeltaMovement().x;
			helper.assertTrue(speed > 0 && red.sectionVelocity(0).x < .15, "Missing reaction on " + prop.getType());
			helper.assertTrue(Math.abs(speed * mass + (red.sectionVelocity(0).x - .15) / red.inverseMass(0)) < 1E-6,
					"Contact added linear momentum");
			prop.discard();
		}
		var item = PhysicsItemEntity.create(level, new ItemStack(Items.STONE), 20);
		red.setPos(origin);
		red.setDeltaMovement(Vec3.ZERO);
		var size = EntityContactBoxes.at(item).halfExtents();
		item.setPos(origin.add(size.x + .16, -size.y, 0));
		item.setDeltaMovement(new Vec3(-.2, 0, 0));
		helper.assertTrue(level.addFreshEntity(item), "Missing physics item");
		SegmentContacts.resolve(level, red, red.getBoundingBox());
		helper.assertTrue(red.sectionVelocity(0).x < 0 && item.getDeltaMovement().x > -.2, "Item did not push Big Red");
		item.discard();
		helper.succeed();
	}

	@GameTest(template = EMPTY_TEMPLATE, batch = "big_red", timeoutTicks = TEST_TIMEOUT_TICKS)
	public static void bigRedSleepingContact(GameTestHelper helper) {
		var floor = new BlockPos(1, 12, 1);
		inTickingArea(helper, floor, 2, 2, () -> {
			var level = helper.getLevel();
			helper.setBlock(floor, Blocks.STONE);
			var origin = helper.absolutePos(floor).getCenter().add(0, .5 + BigRedFirecracker.HEIGHT / 2, 0);
			var red = new BigRedFirecracker(YearEchoEntityTypes.BIG_RED_FIRECRACKER.get(), level);
			red.setPos(origin);
			helper.assertTrue(level.addFreshEntity(red), "Missing segmented body");
			helper.runAfterDelay(3, () -> {
				helper.assertTrue(red.isPhysicsSleeping(), "Resting section did not sleep");
				var item = PhysicsItemEntity.create(level, new ItemStack(Items.STONE), 20);
				item.setNoGravity(true);
				item.setPos(origin.add(.6, 0, 0));
				item.setDeltaMovement(new Vec3(-1.2, 0, 0));
				helper.assertTrue(level.addFreshEntity(item), "Missing crossing item");
				helper.runAfterDelay(2, () -> {
					helper.assertTrue(!red.isPhysicsSleeping() && red.point(0, 1).x < origin.x,
							"Swept item failed to wake and move the section");
					item.discard();
					red.discard();
					helper.setBlock(floor, Blocks.AIR);
					helper.succeed();
				});
			});
		});
	}

	@GameTest(template = EMPTY_TEMPLATE, batch = BATCH)
	public static void propBoundsReadyAfterConstruction(GameTestHelper helper) {
		var level = helper.getLevel();
		var basin = new FlyingBasinEntity(YearEchoEntityTypes.FLYING_BASIN.get(), level);
		var shape = EntityContactBoxes.at(basin);
		helper.assertTrue(shape.halfExtents().equals(new Vec3(7.0 / 16, 3.0 / 16, 7.0 / 16)), "Wrong basin bounds");
		Vec3 foot = basin.position();
		var inside = EntityContactBoxes.clip(shape, foot.add(0, 1, 0), foot.add(0, -1, 0));
		var lip = EntityContactBoxes.clip(shape, foot.add(.4, 1, 0), foot.add(.4, -1, 0));
		helper.assertTrue(inside.isPresent() && Math.abs(inside.get().position().y - foot.y - 1.0 / 16) < 1e-6, "Basin opening blocked");
		helper.assertTrue(lip.isPresent() && Math.abs(lip.get().position().y - foot.y - 5.9 / 16) < 1e-6, "Basin rim missed");
		List<PhysicsPropEntity> props = List.of(
				new ThrownFirecracker(YearEchoEntityTypes.FIRECRACKER_NORMAL.get(), level),
				basin,
				new FireworkTubeEntity(YearEchoEntityTypes.FIREWORK_TUBE_NORMAL.get(), level),
				new FirecrackerChainEntity(YearEchoEntityTypes.FIRECRACKER_CHAIN.get(), level));
		for (PhysicsPropEntity prop : props) {
			helper.assertTrue(prop.getBoundingBox().equals(EntityContactBoxes.at(prop).bounds()),
					"Missing initial contact bounds: " + prop.getType());
			prop.setPos(1.5, 4.0, -2.5);
			helper.assertTrue(prop.getBoundingBox().equals(EntityContactBoxes.at(prop).bounds()),
					"Stale contact bounds after setPos: " + prop.getType());
		}
		var cube = OrientedBox.fromAabb(new AABB(0, 0, 0, 1, 1, 1));
		var pane = OrientedBox.fromAabb(new AABB(4, 0, 0, 4.0625, 1, 1));
		var hit = cube.firstImpact(pane, new Vec3(12, 0, 0));
		helper.assertTrue(hit != null && Math.abs(hit.time() - 0.25) < 1.0E-8 && hit.normal().x < -0.99, "Thin wall missed");
		var touching = cube.move(new Vec3(3, 0, 0));
		helper.assertTrue(touching.firstImpact(pane, new Vec3(-1, 0, 0)) == null, "Moving away blocked");
		helper.assertTrue(touching.firstImpact(pane, new Vec3(0, 0, 1)) == null, "Wall slide blocked");
		var patch = ContactManifold.points(cube, cube.move(new Vec3(0.8, 0.4, 0.5)), new Vec3(-1, 0, 0));
		helper.assertTrue(patch.size() == 4 && patch.stream().allMatch(p -> p.y >= 0.4 && p.y <= 1.0
				&& p.z >= 0.5 && p.z <= 1.0), "Contact patch extends beyond the shared face");
		var floor = helper.absolutePos(new BlockPos(0, 16, 0));
		for (int offset = -2; offset <= 6; offset++) {
			level.setBlockAndUpdate(floor.above(offset), Blocks.AIR.defaultBlockState());
		}
		level.setBlockAndUpdate(floor, Blocks.OAK_TRAPDOOR.defaultBlockState());
		for (var prop : props) {
			prop.setPos(floor.getCenter().add(0, 3.85, 0));
			prop.setDeltaMovement(0, -8, 0);
			prop.setAirborne(true);
			prop.tick();
			helper.assertTrue(prop.getBoundingBox().minY >= floor.getY() - 0.001 && prop.getY() < floor.getY() + 4,
					"Continuous ground collision failed: " + prop.getType() + " / " + prop.position());
		}
		level.setBlockAndUpdate(floor, Blocks.AIR.defaultBlockState());
		var left = new ThrownFirecracker(YearEchoEntityTypes.FIRECRACKER_NORMAL.get(), level);
		var right = new ThrownFirecracker(YearEchoEntityTypes.FIRECRACKER_NORMAL.get(), level);
		Vec3 origin = floor.getCenter().add(0, 3, 0);
		left.setPos(origin.add(-1.5, 0, 0));
		right.setPos(origin.add(1.5, 0, 0));
		left.setDeltaMovement(12, 0, 0);
		right.setDeltaMovement(-12, 0, 0);
		PropRopeSolver.step(level, List.of(right, left));
		helper.assertTrue(left.getX() < right.getX() && left.getDeltaMovement().x < -0.1 && right.getDeltaMovement().x > 0.1,
				"Fast bodies crossed or failed to rebound");
		helper.assertTrue(Math.abs(left.getDeltaMovement().x + right.getDeltaMovement().x) < 1.0E-5,
				"Pair impulse changed total horizontal momentum");
		var block = new FirecrackerChainEntity(YearEchoEntityTypes.FIRECRACKER_CHAIN.get(), level);
		block.setPos(origin);
		Vec3 center = EntityContactBoxes.at(block).center();
		block.applyImpulseAt(center, new Vec3(0.1, 0, 0));
		helper.assertTrue(block.getDeltaMovement().x > 0 && block.getAngVelZ() == 0, "Central impulse created torque");
		block.applyImpulseAt(center.add(0, 0.4, 0), new Vec3(-0.1, 0, 0));
		helper.assertTrue(block.getDeltaMovement().lengthSqr() < 1.0E-10 && block.getAngVelZ() > 0,
				"Off-centre impulse lost torque");
		helper.assertTrue(block.velocityAt(center.add(0, .4, 0)).x < 0, "Missing angular point velocity");
		block.setNoGravity(true);
		block.setAngularVelocity(0, 0, 0);
		block.applyForceAt(center, new Vec3(0, .05, 0));
		block.applyForceAt(center, new Vec3(0, .05, 0));
		block.applyTorque(new Vec3(0, .001, 0));
		PropRopeSolver.step(level, List.of(block));
		double speed = block.getDeltaMovement().y;
		float spin = block.getAngVelY();
		helper.assertTrue(Math.abs(speed - .1) < 1.0E-6 && spin > 0, "Force accumulation or torque failed");
		PropRopeSolver.step(level, List.of(block));
		helper.assertTrue(Math.abs(block.getDeltaMovement().y - speed) < 1.0E-6 && block.getAngVelY() < spin,
				"Force or torque was applied twice");
		helper.succeed();
	}

	@GameTest(template = EMPTY_TEMPLATE, batch = BATCH, timeoutTicks = TEST_TIMEOUT_TICKS)
	public static void propColumnSettlesAndFallsWhenUndermined(GameTestHelper helper) {
		BlockPos support = new BlockPos(0, 5, 0);
		inTickingArea(helper, support, 1, 1, () -> testColumn(helper, support));
	}

	private static void testColumn(GameTestHelper helper, BlockPos support) {
		prepareAnchor(helper, support);
		List<FirecrackerChainEntity> column = new ArrayList<>();
		for (int index = 0; index < 3; index++) {
			column.add(spawnChain(helper, new Vec3(0.5, 6.1 + index * (CHAIN_HEIGHT + 0.10), 0.5)));
		}
		List<Vec3> settled = new ArrayList<>();
		helper.startSequence()
				.thenExecuteAfter(45, () -> settled.addAll(positions(column)))
				.thenExecuteAfter(20, () -> {
					assertTicking(helper, support, column, 60);
					for (int index = 0; index < column.size(); index++) {
						FirecrackerChainEntity body = column.get(index);
						check(helper, support, column, body.isPhysicsSleeping(),
								"Settled column body " + index + " did not go to sleep");
						double expectedY = helper.absolutePos(support).getY() + 1 + index * CHAIN_HEIGHT;
						check(helper, support, column, body.isAlive() && Math.abs(body.getY() - expectedY) < 0.10,
								"Column body " + index + " did not settle at its expected height: " + body.position());
						check(helper, support, column, body.position().distanceTo(settled.get(index)) < 0.04
										&& body.getDeltaMovement().length() < 0.03,
								"Column body " + index + " kept moving after settling");
						if (index > 0) {
							check(helper, support, column, body.hasTopSupport(column.get(index - 1)),
									"Column body " + index + " did not register the body immediately below it");
						}
					}
					helper.setBlock(support, Blocks.AIR);
				})
				.thenExecuteAfter(16, () -> {
					for (int index = 0; index < column.size(); index++) {
						FirecrackerChainEntity body = column.get(index);
						check(helper, support, column, body.isAlive() && body.getY() < settled.get(index).y - 0.75,
								"Column body " + index + " did not fall after the bottom support was removed");
					}
					finish(helper, support, column);
				});
	}

	@GameTest(template = EMPTY_TEMPLATE, batch = BATCH, timeoutTicks = TEST_TIMEOUT_TICKS)
	public static void propLongChainSagsFromOneAnchor(GameTestHelper helper) {
		BlockPos anchor = new BlockPos(0, 10, 0);
		inTickingArea(helper, anchor, 5, 6, () -> testLongChain(helper, anchor));
	}

	private static void testLongChain(GameTestHelper helper, BlockPos anchor) {
		List<FirecrackerChainEntity> chain = horizontalChain(helper, anchor, LONG_CHAIN_SIZE);
		FirecrackerChainEntity tail = chain.getLast();
		Vec3 start = tail.position();
		// 自由端在静止前会回弹，分别采样摆动距离和稳定后的伸展距离。
		double[] inwardSwing = {0.0};
		Vec3 fixedPoint = helper.absoluteVec(new Vec3(0.5, anchor.getY() + 0.5, 1.0));
		double rigidReach = 0.0;
		for (int index = 1; index < chain.size(); index++) {
			FirecrackerChainEntity parent = chain.get(index - 1);
			rigidReach += parent.ropeChildPoint().distanceTo(chain.get(index).ropeAnchorPoint(parent));
		}
		double maximumReach = rigidReach + chain.size() * ROPE_LENGTH + CHAIN_REACH_TOLERANCE;

		double[] minimumAdjacentRotationDot = {1.0};
		for (int tick = 1; tick <= 100; tick++) {
			helper.runAfterDelay(tick, () -> {
				if (start.y - tail.getY() > 1.35) {
					inwardSwing[0] = Math.max(inwardSwing[0], start.z - tail.getZ());
				}
				for (int index = 1; index < chain.size(); index++) {
					double rotationDot = Math.abs(chain.get(index - 1).getPhysicsRotation(1.0F)
							.dot(chain.get(index).getPhysicsRotation(1.0F)));
					minimumAdjacentRotationDot[0] = Math.min(minimumAdjacentRotationDot[0], rotationDot);
				}
			});
		}
		helper.runAfterDelay(100, () -> {
			assertTicking(helper, anchor, chain, 95);
			assertAttached(helper, anchor, chain);
			check(helper, anchor, chain, start.y - tail.getY() > 1.35 && inwardSwing[0] > 0.75,
					"Free end did not swing downward and inward from its horizontal start: "
							+ start + " -> " + tail.position() + ", maximum inward swing=" + inwardSwing[0]);
			check(helper, anchor, chain, chain.getFirst().position().distanceTo(fixedPoint) < CHAIN_HEIGHT,
					"The first body moved away from the block anchor");
		});

		int lateSamples = 24;
		double[] lateSquaredSpeed = {0.0};
		for (int tick = 140; tick < 140 + lateSamples; tick++) {
			helper.runAfterDelay(tick, () -> lateSquaredSpeed[0] += tail.getDeltaMovement().lengthSqr());
		}
		helper.runAfterDelay(140 + lateSamples, () -> {
			assertTicking(helper, anchor, chain, 159);
			assertAttached(helper, anchor, chain);
			check(helper, anchor, chain, minimumAdjacentRotationDot[0] < Math.cos(Math.toRadians(5.0) * 0.5),
					"No adjacent links bent by five degrees relative to each other");
			for (int index = 0; index < chain.size(); index++) {
				FirecrackerChainEntity child = chain.get(index);
				Vec3 parentPoint = index == 0 ? fixedPoint : child.ropeAnchorPoint(chain.get(index - 1));
				double length = child.ropeChildPoint().distanceTo(parentPoint);
				check(helper, anchor, chain, length <= ROPE_LENGTH + JOINT_LENGTH_TOLERANCE,
						"Joint " + index + " exceeded its available length: " + length
								+ ", parentPoint=" + parentPoint + ", childPoint=" + child.ropeChildPoint());
			}
			Vec3 tailPoint = tail.ropeChildPoint();
			double reach = tailPoint.distanceTo(fixedPoint);
			double lateSpeed = Math.sqrt(lateSquaredSpeed[0] / lateSamples);
			check(helper, anchor, chain, fixedPoint.y - tailPoint.y > 1.35 && reach <= maximumReach,
					"Hanging tail endpoint is outside the expected range: reach=" + reach + ", limit=" + maximumReach
							+ ", fixedPoint=" + fixedPoint + ", tailPoint=" + tailPoint);
			check(helper, anchor, chain, lateSpeed < 0.06, "Hanging tail did not settle; RMS blocks/tick=" + lateSpeed);
			finish(helper, anchor, chain);
		});
	}

	@GameTest(template = EMPTY_TEMPLATE, batch = BATCH, timeoutTicks = TEST_TIMEOUT_TICKS)
	public static void propTailHitTravelsUpChainAndAttenuates(GameTestHelper helper) {
		BlockPos anchor = new BlockPos(0, 10, 0);
		inTickingArea(helper, anchor, 4, 4, () -> testTailHit(helper, anchor));
	}

	private static void testTailHit(GameTestHelper helper, BlockPos anchor) {
		List<FirecrackerChainEntity> chain = verticalChain(helper, anchor);
		FirecrackerChainEntity tail = chain.getLast();
		int warmupTicks = 60;
		int windowTicks = 24;
		List<Vec3> before = new ArrayList<>();
		double[] peaks = new double[chain.size()];
		Vec3[] previous = new Vec3[chain.size()];
		double[] squaredTravel = new double[2];
		helper.runAfterDelay(warmupTicks, () -> {
			assertTicking(helper, anchor, chain, 55);
			assertAttached(helper, anchor, chain);
			before.addAll(positions(chain));
			before.toArray(previous);
			Vec3 hitOrigin = tail.position().add(-2.0, 0.0, 0.0);
			tail.getRandom().setSeed(0L);
			check(helper, anchor, chain, tail.applyBlastImpulse(hitOrigin, 2.5F, 0.0F, 0.0F), "Tail hit was rejected");
		});
		for (int tick = 1; tick <= 3 * windowTicks; tick++) {
			int window = (tick - 1) / windowTicks;
			helper.runAfterDelay(warmupTicks + tick, () -> {
				for (int index = 0; index < chain.size(); index++) {
					Vec3 position = chain.get(index).position();
					double travel = position.distanceToSqr(previous[index]);
					previous[index] = position;
					if (window == 0) {
						peaks[index] = Math.max(peaks[index], Math.abs(position.x - before.get(index).x));
						squaredTravel[0] += travel;
					} else {
						if (window == 2) {
							squaredTravel[1] += travel;
						}
					}
				}
			});
		}
		helper.runAfterDelay(warmupTicks + 3 * windowTicks + 1, () -> {
			assertTicking(helper, anchor, chain, 128);
			assertAttached(helper, anchor, chain);
			double near = peaks[chain.size() - 2];
			double far = peaks[1];
			double end = peaks[chain.size() - 1];
			check(helper, anchor, chain, far > 0.004 && near > far && end > near,
					"Expected nonzero attenuated travel, measured tail=" + end + ", near=" + near + ", far=" + far);
			int samples = windowTicks * chain.size();
			double earlySpeed = Math.sqrt(squaredTravel[0] / samples);
			double lateSpeed = Math.sqrt(squaredTravel[1] / samples);
			check(helper, anchor, chain, lateSpeed < earlySpeed * 0.5 && lateSpeed < 0.02,
					"Expected the chain to settle after the hit; RMS blocks/tick early="
							+ earlySpeed + ", late=" + lateSpeed);
			finish(helper, anchor, chain);
		});
	}

	@GameTest(template = EMPTY_TEMPLATE, batch = BATCH, timeoutTicks = TEST_TIMEOUT_TICKS)
	public static void propBlastTearsTailFromChain(GameTestHelper helper) {
		BlockPos anchor = new BlockPos(0, 10, 0);
		inTickingArea(helper, anchor, 5, 18, () -> testBlast(helper, anchor));
	}

	private static void testBlast(GameTestHelper helper, BlockPos anchor) {
		List<FirecrackerChainEntity> chain = horizontalChain(helper, anchor, 5);
		FirecrackerChainEntity tail = chain.getLast();
		assertAttached(helper, anchor, chain);
		Vec3 before = tail.position();
		check(helper, anchor, chain, tail.applyBlastImpulse(before.add(0.0, 0.0, -2.0), 8.0F, 1.5F, 0.0F),
				"Strong blast was rejected");
		check(helper, anchor, chain, tail.isGlued(), "Blast bypassed the tick and detached the tail immediately");

		helper.runAfterDelay(15, () -> {
			assertTicking(helper, anchor, chain, 12);
			check(helper, anchor, chain, tail.isAlive() && !tail.isGlued() && tail.ropeAnchorId() == null,
					"Strong blast did not sever the joint between the tail and its predecessor");
			check(helper, anchor, chain, tail.position().distanceTo(before) > 0.75, "Detached tail failed to travel");
			check(helper, anchor, chain, chain.getFirst().isGlued()
							&& helper.absoluteVec(new Vec3(0.5, anchor.getY() + 0.5, 1.0))
							.equals(chain.getFirst().ropeFixedPoint()),
					"Blast moved or removed the remote block anchor");
			for (int index = 1; index < chain.size() - 1; index++) {
				check(helper, anchor, chain, chain.get(index).isGlued()
								&& chain.get(index - 1).getUUID().equals(chain.get(index).ropeAnchorId()),
						"Blast severed an upstream joint at link " + index);
			}
			finish(helper, anchor, chain);
		});
	}

	private static List<FirecrackerChainEntity> horizontalChain(GameTestHelper helper, BlockPos anchor, int count) {
		prepareAnchor(helper, anchor);
		List<FirecrackerChainEntity> chain = new ArrayList<>();
		double faceY = anchor.getY() + 0.5;
		for (int index = 0; index < count; index++) {
			double jointZ = 1.0 + index * (2.0 * CHAIN_RADIUS);
			FirecrackerChainEntity body = spawnChain(helper,
					new Vec3(0.5, faceY - CHAIN_HEIGHT * 0.5, jointZ + CHAIN_RADIUS));
			Vec3 contact = helper.absoluteVec(new Vec3(0.5, faceY, jointZ));
			attach(helper, chain, body, anchor, contact, Direction.SOUTH);
		}
		return chain;
	}

	private static List<FirecrackerChainEntity> verticalChain(GameTestHelper helper, BlockPos anchor) {
		prepareAnchor(helper, anchor);
		List<FirecrackerChainEntity> chain = new ArrayList<>();
		for (int index = 0; index < 5; index++) {
			double jointY = anchor.getY() - index * CHAIN_HEIGHT;
			FirecrackerChainEntity body = spawnChain(helper, new Vec3(0.5, jointY - CHAIN_HEIGHT, 0.5));
			Vec3 contact = helper.absoluteVec(new Vec3(0.5, jointY, 0.5));
			attach(helper, chain, body, anchor, contact, Direction.DOWN);
		}
		return chain;
	}

	static void inTickingArea(GameTestHelper helper, BlockPos anchor, int lateralReach, int forwardReach,
	                          Runnable test) {
		BlockPos support = helper.absolutePos(anchor);
		ChunkPos first = new ChunkPos(support.offset(-lateralReach, 0, -lateralReach));
		ChunkPos last = new ChunkPos(support.offset(lateralReach, 0, forwardReach));
		var chunks = helper.getLevel().getChunkSource();
		List<BlockPos> chunkProbes = new ArrayList<>();
		for (int chunkX = first.x; chunkX <= last.x; chunkX++) {
			for (int chunkZ = first.z; chunkZ <= last.z; chunkZ++) {
				chunks.addRegionTicket(FIXTURE_TICKET, new ChunkPos(chunkX, chunkZ), ENTITY_TICKING_RADIUS, support);
				chunkProbes.add(new BlockPos(chunkX * 16 + 8, support.getY(), chunkZ * 16 + 8));
			}
		}
		for (int chunkX = first.x - ENTITY_TICKING_RADIUS; chunkX <= last.x + ENTITY_TICKING_RADIUS; chunkX++) {
			for (int chunkZ = first.z - ENTITY_TICKING_RADIUS; chunkZ <= last.z + ENTITY_TICKING_RADIUS; chunkZ++) {
				chunks.getChunk(chunkX, chunkZ, ChunkStatus.FULL, true);
			}
		}
		long deadline = helper.getTick() + CHUNK_PREPARATION_TICKS;
		helper.startSequence()
				.thenWaitUntil(() -> helper.assertTrue(helper.getTick() >= deadline
								|| chunkProbes.stream().allMatch(helper.getLevel()::isPositionEntityTicking),
						"Waiting for fixture entity ticking"))
				.thenExecute(() -> {
					List<BlockPos> pending = chunkProbes.stream()
							.filter(probe -> !helper.getLevel().isPositionEntityTicking(probe)).toList();
					helper.assertTrue(pending.isEmpty(), "Fixture preparation timed out: testTick=" + helper.getTick()
							+ ", levelTick=" + helper.getLevel().getGameTime()
							+ ", support=" + support + ", non-ticking chunk probes=" + pending);
					test.run();
				});
	}

	private static void prepareAnchor(GameTestHelper helper, BlockPos anchor) {
		helper.setBlock(BlockPos.ZERO, Blocks.AIR);
		helper.setBlock(anchor, Blocks.STONE);
	}

	private static FirecrackerChainEntity spawnChain(GameTestHelper helper, Vec3 relativePosition) {
		FirecrackerChainEntity body = new FirecrackerChainEntity(YearEchoEntityTypes.FIRECRACKER_CHAIN.get(), helper.getLevel());
		Vec3 position = helper.absoluteVec(relativePosition);
		body.setPos(position.x, position.y, position.z);
		check(helper, BlockPos.ZERO, List.of(body), helper.getLevel().addFreshEntity(body),
				"Could not spawn chain physics prop");
		return body;
	}

	private static void attach(GameTestHelper helper, List<FirecrackerChainEntity> chain, FirecrackerChainEntity body,
	                           BlockPos anchor, Vec3 contact, Direction face) {
		boolean attached = chain.isEmpty()
				? body.attachToBlock(helper.absolutePos(anchor), contact, face)
				: body.attachToEntity(chain.getLast(), contact);
		chain.add(body);
		check(helper, anchor, chain, attached, "Could not attach chain body " + (chain.size() - 1));
	}

	private static List<Vec3> positions(List<FirecrackerChainEntity> bodies) {
		return bodies.stream().map(FirecrackerChainEntity::position).toList();
	}

	private static void assertAttached(GameTestHelper helper, BlockPos anchor, List<FirecrackerChainEntity> chain) {
		for (int index = 0; index < chain.size(); index++) {
			FirecrackerChainEntity body = chain.get(index);
			check(helper, anchor, chain, body.isAlive() && body.isGlued(),
					"Chain body " + index + " lost its attachment");
		}
	}

	private static void assertTicking(GameTestHelper helper, BlockPos anchor, List<FirecrackerChainEntity> bodies,
	                                  int minimumTicks) {
		for (int index = 0; index < bodies.size(); index++) {
			FirecrackerChainEntity body = bodies.get(index);
			check(helper, anchor, bodies, body.isAddedToLevel() && body.tickCount >= minimumTicks
							&& helper.getLevel().isPositionEntityTicking(body.blockPosition()),
					"Body " + index + " did not receive at least " + minimumTicks + " ticks in the fixture");
		}
	}

	private static void check(GameTestHelper helper, BlockPos anchor, List<FirecrackerChainEntity> bodies,
	                          boolean condition, String message) {
		if (!condition) {
			StringBuilder state = new StringBuilder(message)
					.append("; testTick=").append(helper.getTick())
					.append(", levelTick=").append(helper.getLevel().getGameTime())
					.append(", support=").append(helper.absolutePos(anchor))
					.append(", tail=").append(bodies.getLast().position());
			for (int index = 0; index < bodies.size(); index++) {
				FirecrackerChainEntity body = bodies.get(index);
				state.append("\n  body ").append(index)
						.append(": pos=").append(body.position())
						.append(", tickCount=").append(body.tickCount)
						.append(", isAlive=").append(body.isAlive())
						.append(", isAddedToLevel=").append(body.isAddedToLevel())
						.append(", entityTicking=").append(helper.getLevel().isPositionEntityTicking(body.blockPosition()))
						.append(", glued=").append(body.isGlued())
						.append(", parent=").append(body.ropeAnchorId())
						.append(", fixedPoint=").append(body.ropeFixedPoint())
						.append(", childPoint=").append(body.ropeChildPoint());
			}
			helper.fail(state.toString());
		}
	}

	private static void finish(GameTestHelper helper, BlockPos anchor, List<FirecrackerChainEntity> bodies) {
		bodies.forEach(FirecrackerChainEntity::discard);
		helper.setBlock(anchor, Blocks.AIR);
		helper.succeed();
	}
}
