package top.ctnstudio.yearecho.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import top.ctnstudio.yearecho.common.entity.firework.RocketChairEntity;
import top.ctnstudio.yearecho.network.serverbound.RocketChairInputPayload;
import top.ctnstudio.yearecho.registry.YearEchoCreativeModeTabs;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;
import top.ctnstudio.yearecho.registry.YearEchoItems;

import java.util.Collections;
import java.util.List;
import org.joml.Vector3f;
import net.minecraft.util.Mth;

@GameTestHolder
@PrefixGameTestTemplate(false)
public final class RocketChairGameTests {
	@GameTest(template = "bastion/mobs/empty", batch = "rocket_chair")
	public static void sustainedFlight(GameTestHelper helper) {
		var chair = new RocketChairEntity(YearEchoEntityTypes.ROCKET_CHAIR.get(), helper.getLevel());
		var base = new BlockPos(1, 1, 1);
		helper.setBlock(base.below(), Blocks.STONE);
		var origin = Vec3.atBottomCenterOf(helper.absolutePos(base));
		chair.setPos(origin);
		chair.place(false, 100);
		var pilot = helper.makeMockPlayer(GameType.SURVIVAL);
		helper.assertTrue(pilot.startRiding(chair, true), "Could not mount chair");
		chair.control(new RocketChairInputPayload(false, false, 0, 0, true, false));
		var release = new RocketChairInputPayload(false, false, 0, 0, false, false);
		chair.control(release);
		for (int i = 0; i < 4; i++) {
			chair.tick();
			helper.assertTrue(!chair.running() && chair.mode() == RocketChairEntity.CHARGE, "Early ignition");
		}
		chair.tick();
		helper.assertTrue(chair.running() && chair.getDeltaMovement().y > 0 && chair.getDeltaMovement().horizontalDistance() < 1E-5, "Expected vertical thrust");
		var saved = chair.saveWithoutId(new CompoundTag());
		var restored = new RocketChairEntity(YearEchoEntityTypes.ROCKET_CHAIR.get(), helper.getLevel());
		restored.load(saved);
		helper.assertTrue(restored.running(), "Lost ignition on reload");
		chair.control(new RocketChairInputPayload(true, false, 0, 0, false, false));
		chair.tick();
		helper.assertTrue(chair.getDeltaMovement().z > 0 && chair.getDeltaMovement().y > 0, "W must tilt forward");
		chair.control(release);
		float fuel = chair.fuel();
		for (int i = 0; i < 8; i++) { chair.tick(); }
		helper.assertTrue(chair.running() && chair.fuel() < fuel, "Release stopped the engine");
		pilot.stopRiding();
		chair.tick();
		helper.assertTrue(!chair.isVehicle() && chair.running(), "Dismount stopped the engine");
		for (int i = 0; i < 120 && chair.running(); i++) { chair.tick(); }
		helper.assertTrue(!chair.running() && chair.mode() == RocketChairEntity.OVERHEAT_SPIN, "Unpiloted overheat missing");
		for (int i = 0; i < 24; i++) { chair.tick(); }
		helper.assertTrue(chair.mode() == RocketChairEntity.OVERHEAT_FALL && !chair.launch(), "Blowout did not lock");
		for (int i = 0; i < 50 && chair.heat() >= 70; i++) { chair.tick(); }
		helper.assertTrue(chair.heat() < 70 && chair.fuel() == 0 && !chair.launch(), "Empty chair restarted after blowout");
		saved.putDouble("Fuel", 0.01);
		restored.load(saved);
		restored.tick();
		helper.assertTrue(!restored.running() && restored.fuel() == 0, "Empty chair kept running");
		helper.setBlock(base, Blocks.WATER);
		saved.putDouble("Fuel", 50);
		restored.load(saved);
		restored.setPos(origin);
		restored.tick();
		helper.assertTrue(restored.running() && restored.getDeltaMovement().y > 0, "Water surface blocked thrust");
		helper.succeed();
	}

	@GameTest(template = "bastion/mobs/empty", batch = "rocket_chair")
	public static void recoveryAndTabOrder(GameTestHelper helper) {
		var level = helper.getLevel();
		for (boolean bamboo : List.of(false, true)) {
			var chair = new RocketChairEntity(YearEchoEntityTypes.ROCKET_CHAIR.get(), level);
			chair.place(bamboo, 65.25F);
			var stack = chair.recoveryStack();
			helper.assertTrue(stack.is(bamboo ? YearEchoItems.BAMBOO_ROCKET_CHAIR.get() : YearEchoItems.OAK_ROCKET_CHAIR.get())
					&& stack.get(YearEchoDataComponents.ROCKET_CHAIR_FUEL.get()) == 65.25F, "Chair lost material or fuel");
		}
		var tab = YearEchoCreativeModeTabs.MAIN.get();
		tab.buildContents(new CreativeModeTab.ItemDisplayParameters(level.enabledFeatures(), true, level.registryAccess()));
		var items = tab.getDisplayItems().stream().map(ItemStack::getItem).toList();
		helper.assertTrue(Collections.indexOfSubList(items, List.of(YearEchoItems.RED_LANTERN.get(), YearEchoItems.MEDIUM_RED_LANTERN.get(),
				YearEchoItems.LARGE_RED_LANTERN.get(), YearEchoItems.FESTIVAL_LANTERN.get(), YearEchoItems.MEDIUM_FESTIVAL_LANTERN.get(),
				YearEchoItems.LARGE_FESTIVAL_LANTERN.get())) >= 0, "Lantern families out of order");
		helper.assertTrue(Collections.indexOfSubList(items, List.of(YearEchoItems.FIREWORK_RACK.get(), YearEchoItems.OAK_ROCKET_CHAIR.get(),
				YearEchoItems.BAMBOO_ROCKET_CHAIR.get())) >= 0, "Missing chairs beside firework rack");
		helper.succeed();
	}

	@GameTest(template = "bastion/mobs/empty", batch = "rocket_chair")
	public static void blockedThrust(GameTestHelper helper) {
		var chair = new RocketChairEntity(YearEchoEntityTypes.ROCKET_CHAIR.get(), helper.getLevel());
		var base = new BlockPos(1, 1, 1);
		helper.setBlock(base.above(2), Blocks.STONE);
		chair.setPos(Vec3.atBottomCenterOf(helper.absolutePos(base)));
		chair.place(false, 100);
		var pilot = helper.makeMockPlayer(GameType.SURVIVAL);
		helper.assertTrue(pilot.startRiding(chair, true), "Could not mount chair");
		chair.control(new RocketChairInputPayload(true, false, 0, 0, false, false));
		chair.control(new RocketChairInputPayload(false, false, 0, 0, false, false));
		helper.setBlock(base.below(), Blocks.STONE);
		for (int tick = 0; tick < 12; tick++) { chair.tick(); }
		var stopped = chair.position();
		float fuel = chair.fuel();
		for (int tick = 0; tick < 320; tick++) { chair.tick(); }
		helper.assertTrue(chair.running() && chair.verticalCollision && chair.position().distanceToSqr(stopped) < 1E-6
				&& chair.getDeltaMovement().lengthSqr() < 1E-6, "Blocked chair moved or stopped burning");
		helper.assertTrue(chair.fuel() < fuel && Math.abs(chair.heat() - 10) < 0.5, "Blocked thrust changed combustion");
		helper.succeed();
	}

	@GameTest(template = "bastion/mobs/empty", batch = "rocket_chair")
	public static void freeRotation(GameTestHelper helper) {
		for (int sign : List.of(1, -1)) {
			checkRotation(helper, sign, 0);
			checkRotation(helper, 0, sign);
		}
		helper.succeed();
	}

	private static void checkRotation(GameTestHelper helper, int pitch, int steer) {
		var chair = new RocketChairEntity(YearEchoEntityTypes.ROCKET_CHAIR.get(), helper.getLevel());
		chair.setPos(Vec3.atCenterOf(helper.absolutePos(new BlockPos(1, 120, 1))));
		chair.place(false, 100);
		var pilot = helper.makeMockPlayer(GameType.SURVIVAL);
		helper.assertTrue(pilot.startRiding(chair, true) && chair.launch(), "Could not start rotation test");
		var input = new RocketChairInputPayload(pitch > 0, pitch < 0, steer, 0, false, false);
		float previous = 0, total = 0;
		for (int tick = 0; tick < 54; tick++) {
			chair.control(input);
			chair.tick();
			var thrust = chair.attitude(1).transform(new Vector3f(0, 1, 0));
			float angle = (float) Math.atan2(pitch * thrust.z - steer * thrust.x, thrust.y) * Mth.RAD_TO_DEG;
			float step = Mth.wrapDegrees(angle - previous);
			helper.assertTrue(step > 0 && step < 15, "Rotation stopped, reversed or jumped at tick " + tick);
			total += step;
			previous = angle;
		}
		var inverted = chair.attitude(1);
		helper.assertTrue(total > 360 && inverted.transform(new Vector3f(0, 1, 0)).y < 0, "Expected inversion after a full turn");
		chair.control(new RocketChairInputPayload(false, false, 0, 0, false, false));
		for (int tick = 0; tick < 12; tick++) { chair.tick(); }
		var held = chair.attitude(1);
		helper.assertTrue(Math.abs(held.dot(inverted)) > 0.995F, "Release did not hold the inverted attitude");
		var upright = new RocketChairInputPayload(false, false, 0, 0, true, false);
		float up = held.transform(new Vector3f(0, 1, 0)).y;
		for (int tick = 0; tick < 12; tick++) {
			chair.control(upright);
			chair.tick();
			float next = chair.attitude(1).transform(new Vector3f(0, 1, 0)).y;
			helper.assertTrue(next > up && next - up < 0.8F, "Space did not recover smoothly");
			up = next;
		}
		helper.assertTrue(up > 0.95F && chair.getDeltaMovement().y > 0, "Space failed to climb");
		pilot.stopRiding();
	}

	@GameTest(template = "bastion/mobs/empty", batch = "rocket_chair")
	public static void attitudePersistence(GameTestHelper helper) {
		var chair = new RocketChairEntity(YearEchoEntityTypes.ROCKET_CHAIR.get(), helper.getLevel());
		chair.setPos(Vec3.atCenterOf(helper.absolutePos(new BlockPos(1, 60, 1))));
		chair.setYRot(37);
		chair.place(true, 100);
		var pilot = helper.makeMockPlayer(GameType.SURVIVAL);
		helper.assertTrue(pilot.startRiding(chair, true), "Could not mount bamboo chair");
		for (int tick = 0; tick < 9; tick++) {
			chair.control(new RocketChairInputPayload(true, false, 1, 179, false, false));
			chair.tick();
		}
		var pose = chair.attitude(1);
		helper.assertTrue(pose.transform(new Vector3f(0, 1, 0)).y < 0, "Expected compound inversion");
		var saved = chair.saveWithoutId(new CompoundTag());
		var restored = new RocketChairEntity(YearEchoEntityTypes.ROCKET_CHAIR.get(), helper.getLevel());
		restored.load(saved);
		helper.assertTrue(Math.abs(pose.dot(restored.attitude(1))) > 0.99999F, "Lost compound attitude on reload");
		for (String key : List.of("RotX", "RotY", "RotZ", "RotW")) { saved.putFloat(key, 0); }
		restored.load(saved);
		helper.assertTrue(restored.attitude(1).w == 1, "Invalid rotation did not reset to identity");
		saved.remove("RotW");
		restored.load(saved);
		var heading = RocketChairEntity.orientation(chair.getYRot(), 0, 0);
		helper.assertTrue(Math.abs(heading.dot(restored.attitude(1))) > 0.99999F, "Legacy save lost its heading");
		pilot.stopRiding();
		helper.succeed();
	}
}
