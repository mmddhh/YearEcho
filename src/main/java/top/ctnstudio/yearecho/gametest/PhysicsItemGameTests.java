package top.ctnstudio.yearecho.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import top.ctnstudio.yearecho.api.physics.PhysicsBody;
import top.ctnstudio.yearecho.common.entity.firework.FireworkTubeEntity;
import top.ctnstudio.yearecho.common.entity.physics.PhysicsItemEntity;
import top.ctnstudio.yearecho.common.entity.projectile.firecracker.ThrownFirecracker;
import top.ctnstudio.yearecho.common.entity.projectile.firecracker.ThrownSnapCracker;
import top.ctnstudio.yearecho.common.gameplay.firecracker.fuse.FuseState;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;
import top.ctnstudio.yearecho.registry.YearEchoItems;
import top.ctnstudio.yearecho.server.firecracker.FirecrackerContainerIndex;
import top.ctnstudio.yearecho.server.firecracker.FirecrackerExplosion;
import top.ctnstudio.yearecho.util.server.firecracker.FuseStackUtil;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

@GameTestHolder()
@PrefixGameTestTemplate(false)
public final class PhysicsItemGameTests {
	@GameTest(template = "bastion/mobs/empty", batch = "physics_item")
	public static void physicsItemEjection(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		BlockPos pos = helper.absolutePos(new BlockPos(0, 48, 0));
		player.setPos(pos.getCenter());
		checkPlayer(helper, player);
		checkChest(helper, pos);
		checkDrop(helper, player);
		helper.succeed();
	}

	private static void checkPlayer(GameTestHelper helper, Player player) {
		ServerLevel level = helper.getLevel();
		Container inventory = player.getInventory();
		List<Item> items = List.of(YearEchoItems.FIRECRACKER_NORMAL.get(), YearEchoItems.FIRECRACKER_MATCH.get(),
				YearEchoItems.FIRECRACKER_LARGE.get(), YearEchoItems.FIRECRACKER_SNAP.get(), YearEchoItems.FIREWORK_TUBE_NORMAL.get(),
				YearEchoItems.FIREWORK_TUBE_LARGE.get(), YearEchoItems.FIRECRACKER_TWO_STAGE.get(), YearEchoItems.FIRECRACKER_CHAIN.get(),
				Items.FIREWORK_ROCKET);
		for (int slot = 0; slot < 36; slot++) {
			inventory.setItem(slot, new ItemStack(slot < items.size() ? items.get(slot) : Items.COBBLESTONE));
		}
		FuseState fuse = FuseState.ignite(level, player.getUUID());
		inventory.getItem(1).set(YearEchoDataComponents.FUSE.get(), fuse);
		FirecrackerContainerIndex.scrambleAndEjectPlayer(level, player, 1);
		List<Entity> entities = nearby(level, player.position());
		helper.assertTrue(entities.size() == items.size() && inventory.countItem(Items.COBBLESTONE) == 36 - items.size(),
				"Ordinary slots displaced fireworks");
		for (var type : List.of(YearEchoEntityTypes.FIRECRACKER_LARGE.get(), YearEchoEntityTypes.FIRECRACKER_SNAP.get(),
				YearEchoEntityTypes.FIREWORK_TUBE_NORMAL.get(), YearEchoEntityTypes.FIREWORK_TUBE_LARGE.get(),
				YearEchoEntityTypes.FIRECRACKER_TWO_STAGE.get(), YearEchoEntityTypes.FIRECRACKER_CHAIN.get(),
				YearEchoEntityTypes.FIREWORK_ROCKET.get())) {
			helper.assertTrue(entities.stream().filter(entity -> entity.getType() == type).count() == 1,
					"Missing or duplicate ejection: " + type);
		}
		helper.assertTrue(entities.stream().anyMatch(entity -> entity instanceof ThrownFirecracker cracker
				&& cracker.isMatchCracker() && fuse.equals(FuseStackUtil.fuse(cracker.getItem()))), "Match fuse changed");
		helper.assertTrue(entities.stream().anyMatch(entity -> entity instanceof ThrownFirecracker cracker
				&& cracker.getItem().is(YearEchoItems.FIRECRACKER_NORMAL.get())), "Missing regular cracker");
		entities.forEach(Entity::discard);

		for (int slot = 0; slot < 36; slot++) {
			inventory.setItem(slot, new ItemStack(YearEchoItems.FIRECRACKER_LARGE.get(), 32));
		}
		FirecrackerContainerIndex.scrambleAndEjectPlayer(level, player, 64);
		entities = nearby(level, player.position());
		helper.assertTrue(entities.size() == 16 && entities.stream().allMatch(entity -> entity instanceof ThrownFirecracker cracker
						&& cracker.isLarge()) && inventory.countItem(YearEchoItems.FIRECRACKER_LARGE.get()) + entities.size() == 36 * 32,
				"Burst budget or inventory remainder lost");
		entities.forEach(Entity::discard);
		inventory.clearContent();
	}

	private static void checkChest(GameTestHelper helper, BlockPos pos) {
		ServerLevel level = helper.getLevel();
		level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
		ChestBlockEntity chest = (ChestBlockEntity) level.getBlockEntity(pos);
		long now = FuseState.now(level);
		ItemStack trigger = new ItemStack(YearEchoItems.FIRECRACKER_NORMAL.get());
		trigger.set(YearEchoDataComponents.FUSE.get(), FuseState.igniteAt(now - 1, null, 1));
		chest.setItem(0, trigger);
		chest.setItem(1, new ItemStack(YearEchoItems.FIRECRACKER_LARGE.get(), 9));
		Fireworks payload = new Fireworks(2, List.of());
		ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET, 9);
		rocket.set(DataComponents.FIREWORKS, payload);
		chest.setItem(2, rocket);
		for (int slot = 3; slot < chest.getContainerSize(); slot++) {
			chest.setItem(slot, new ItemStack(Items.COBBLESTONE, 4));
		}
		FirecrackerContainerIndex index = new FirecrackerContainerIndex();
		index.markDirty(pos);
		List<Runnable> bursts = new ArrayList<>();
		index.consumeDue(level, now, new HashSet<>(), bursts);
		helper.assertTrue(bursts.size() == 1 && chest.getItem(0).isEmpty(), "Chest trigger not consumed once");
		bursts.forEach(Runnable::run);
		List<Entity> entities = nearby(level, pos.getCenter());
		long large = entities.stream().filter(entity -> entity instanceof ThrownFirecracker cracker && cracker.isLarge()).count();
		long rockets = entities.stream().filter(entity -> entity instanceof FireworkTubeEntity firework
				&& firework.isRocket() && payload.equals(firework.getFireworks())).count();
		helper.assertTrue(entities.size() <= 16 && large == 6 && rockets == 6,
				"Mixed chest missed priority slots, payload or caps");
		helper.assertTrue(chest.countItem(YearEchoItems.FIRECRACKER_LARGE.get()) == 0 && chest.countItem(Items.FIREWORK_ROCKET) == 0
						&& large + remaining(chest, entities, YearEchoItems.FIRECRACKER_LARGE.get()) == 9
						&& rockets + remaining(chest, entities, Items.FIREWORK_ROCKET) == 9
						&& remaining(chest, entities, Items.COBBLESTONE) == (chest.getContainerSize() - 3) * 4,
				"Mixed chest item counts changed");
		entities.forEach(Entity::discard);
		chest.clearContent();
		level.removeBlock(pos, false);
	}

	private static int remaining(Container inventory, List<Entity> entities, Item item) {
		return inventory.countItem(item) + entities.stream().filter(ItemEntity.class::isInstance)
				.map(ItemEntity.class::cast).map(ItemEntity::getItem).filter(stack -> stack.is(item))
				.mapToInt(ItemStack::getCount).sum();
	}

	private static List<Entity> nearby(ServerLevel level, Vec3 center) {
		return level.getEntities((Entity) null, new AABB(center, center).inflate(2.0), entity -> !entity.isRemoved()
				&& (entity instanceof PhysicsBody || entity instanceof ItemEntity || entity instanceof ThrownSnapCracker));
	}

	private static void checkDrop(GameTestHelper helper, Player player) {
		ServerLevel level = helper.getLevel();
		Vec3 point = player.position();
		PhysicsItemEntity drop = PhysicsItemEntity.create(level, new ItemStack(Items.COBBLESTONE, 3), 2);
		drop.setPos(point);
		drop.setNoGravity(true);
		helper.assertTrue(level.addFreshEntity(drop), "Missing physical drop");
		FirecrackerExplosion.burst(level, point.add(-1.0, 0.0, 0.0), null, null);
		Vec3 impulse = drop.getDeltaMovement();
		helper.assertTrue(impulse.x > 0.0 && impulse.y > 0.0, "No outward/upward blast impulse: " + impulse);
		helper.assertTrue(!drop.applyBlastImpulse(point, 2.0F, 1.0F, 1.0F) && impulse.equals(drop.getDeltaMovement()),
				"Repeated impulse changed drop velocity within the same tick");
		drop.tick();
		drop.playerTouch(player);
		helper.assertTrue(drop.getAge() == 1 && !drop.isRemoved() && drop.hasPickUpDelay()
				&& drop.getPhysicsRotation(1.0F).w != 1.0F, "Vanilla tick, spin or pickup delay missing");
		drop.setDeltaMovement(Vec3.ZERO);
		ItemEntity neighbor = new ItemEntity(level, drop.getX(), drop.getY(), drop.getZ(), new ItemStack(Items.COBBLESTONE, 2));
		helper.assertTrue(level.addFreshEntity(neighbor), "Missing merge neighbor");
		drop.tickCount = 40;
		drop.tick();
		ItemEntity merged = drop.isRemoved() ? neighbor : drop;
		helper.assertTrue(drop.isRemoved() != neighbor.isRemoved() && merged.getItem().getCount() == 5, "Vanilla merge failed");
		merged.playerTouch(player);
		helper.assertTrue(merged.isRemoved() && player.getInventory().countItem(Items.COBBLESTONE) == 5, "Vanilla pickup failed");
	}
}
