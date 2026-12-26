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
import top.ctnstudio.yearecho.world.entity.firework.RocketChairEntity;
import top.ctnstudio.yearecho.network.serverbound.RocketChairInputPayload;
import top.ctnstudio.yearecho.registry.YearEchoCreativeModeTabs;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;
import top.ctnstudio.yearecho.registry.YearEchoItems;

import java.util.Collections;
import java.util.List;
import org.joml.Vector3f;

@GameTestHolder
@PrefixGameTestTemplate(false)
public class RocketChairGameTests {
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
		chair.control(new RocketChairInputPayload(0, 0, true, false));
		var release = new RocketChairInputPayload(0, 0, false, false);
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
		chair.control(new RocketChairInputPayload(0, 45, false, false));
		chair.tick();
		helper.assertTrue(chair.getDeltaMovement().z > 0 && chair.getDeltaMovement().y > 0, "Looking down must tilt forward");
		chair.control(release);
		float fuel = chair.fuel();
		for (int i = 0; i < 8; i++) { chair.tick(); }
		helper.assertTrue(chair.running() && chair.fuel() < fuel, "Release stopped the engine");
		chair.setPos(origin.add(0, 60, 0));
		pilot.stopRiding();
		helper.assertTrue(!chair.isVehicle() && !chair.running() && chair.mode() == RocketChairEntity.OVERHEAT_SPIN,
				"Dismount must immediately trigger loss of control");
		for (int i = 0; i < 24 && chair.mode() == RocketChairEntity.OVERHEAT_SPIN; i++) { chair.tick(); }
		helper.assertTrue(chair.mode() == RocketChairEntity.OVERHEAT_FALL && !chair.launch(), "Blowout did not lock");
		for (int i = 0; i < 200 && chair.heat() >= 70; i++) { chair.tick(); }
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
		chair.control(new RocketChairInputPayload(0, 0, true, false));
		helper.setBlock(base.below(), Blocks.STONE);
		for (int tick = 0; tick < 12 && !chair.isRemoved(); tick++) { chair.tick(); }
		helper.assertTrue(chair.isRemoved() && !pilot.isPassenger(), "Ceiling collision must destroy the chair");
		helper.assertTrue(helper.getBlockState(base.above(2)).is(Blocks.STONE), "Collision damaged terrain");
		helper.succeed();
	}

	@GameTest(template = "bastion/mobs/empty", batch = "rocket_chair")
	public static void gazeSteering(GameTestHelper helper) {
		var chair = new RocketChairEntity(YearEchoEntityTypes.ROCKET_CHAIR.get(), helper.getLevel());
		chair.setPos(Vec3.atCenterOf(helper.absolutePos(new BlockPos(1, 60, 1))));
		chair.place(false, 100);
		var pilot = helper.makeMockPlayer(GameType.SURVIVAL);
		helper.assertTrue(pilot.startRiding(chair, true) && chair.launch(), "Could not start steering test");
		for (int tick = 0; tick < 5; tick++) { chair.tick(); }
		for (int pitch : new int[]{0, 45, -45, 90}) {
			var input = new RocketChairInputPayload(60, pitch, true, false);
			chair.control(input);
			chair.tick();
			var thrust = new Vec3(chair.attitude(1).transformPositiveY(new Vector3f()));
			var look = Vec3.directionFromRotation(pitch, 60);
			helper.assertTrue(Math.abs(thrust.dot(look)) < 1E-5, "Thrust must stay perpendicular to gaze");
			helper.assertTrue(thrust.dot(Vec3.directionFromRotation(pitch - 90, 60)) > 0.999, "Incorrect thrust direction");
		}
		helper.succeed();
	}

	@GameTest(template = "bastion/mobs/empty", batch = "rocket_chair")
	public static void attitudePersistence(GameTestHelper helper) {
		var chair = new RocketChairEntity(YearEchoEntityTypes.ROCKET_CHAIR.get(), helper.getLevel());
		chair.setPos(Vec3.atCenterOf(helper.absolutePos(new BlockPos(1, 60, 1))));
		chair.setYRot(37);
		chair.place(true, 100);
		var pilot = helper.makeMockPlayer(GameType.SURVIVAL);
		helper.assertTrue(pilot.startRiding(chair, true), "Could not mount bamboo chair");
		helper.assertTrue(chair.launch(), "Could not launch bamboo chair");
		for (int tick = 0; tick < 12; tick++) {
			chair.control(new RocketChairInputPayload(179, 50, false, false));
			chair.tick();
		}
		var pose = chair.attitude(1);
		helper.assertTrue(pose.transformPositiveY(new Vector3f()).z < -0.7F, "Expected forward tilt");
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
