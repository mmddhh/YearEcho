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
		helper.assertTrue(chair.heat() < 70 && chair.launch(), "Restart blocked after cooling");
		saved.putDouble("Fuel", 0.01);
		restored.load(saved);
		restored.tick();
		helper.assertTrue(!restored.running() && restored.fuel() == 0, "Empty chair kept running");
		helper.setBlock(base, Blocks.WATER);
		saved.putDouble("Fuel", 50);
		restored.load(saved);
		restored.setPos(origin);
		restored.tick();
		helper.assertTrue(!restored.running() && !restored.launch(), "Water failed to extinguish chair");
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
		helper.assertTrue(chair.fuel() < fuel && Math.abs(chair.heat() - 50) < 0.5, "Blocked thrust changed combustion");
		helper.succeed();
	}
}
