package top.ctnstudio.yearecho.gametest;

import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import top.ctnstudio.yearecho.common.entity.projectile.firecracker.ThrownSnapCracker;
import top.ctnstudio.yearecho.registry.YearEchoItems;

@GameTestHolder()
@PrefixGameTestTemplate(false)
public final class SnapCrackerGameTests {
	@GameTest(template = "bastion/mobs/empty", batch = "snap_cracker")
	public static void vanillaProjectileImpact(GameTestHelper helper) {
		var level = helper.getLevel();
		var target = helper.spawnWithNoFreeWill(EntityType.PIG, 0, 24, 0);
		var bounds = target.getBoundingBox();
		// 0.25 格的间隙处于原版 0.3 格的命中容差内。
		var start = new Vec3(bounds.minX - 2.0, target.getY() + 0.5, bounds.maxZ + 0.25);
		var item = YearEchoItems.FIRECRACKER_SNAP.get();
		var stack = new ItemStack(item, 3);
		var shot = item.asProjectile(level, start, stack, Direction.EAST);
		try {
			helper.assertTrue(shot instanceof ThrownSnapCracker snap && snap.getItem().is(item)
					&& snap.getItem().getCount() == 1 && stack.getCount() == 3, "Invalid snap projectile stack");
			shot.setDeltaMovement(1.5, 0, 0);
			helper.assertTrue(level.addFreshEntity(shot), "Could not add snap projectile");
			float health = target.getHealth();
			shot.tick();
			helper.assertTrue(!shot.isRemoved() && Math.abs(shot.getX() - (start.x + 1.5)) < 1.0E-6,
					"Snap projectile did not move on its first tick");
			shot.tick();
			helper.assertTrue(shot.isRemoved() && target.getHealth() < health, "Grazing impact did not detonate immediately");
			helper.assertTrue(target.getDeltaMovement().x > 0, "Direct hit lost its forward blast impulse");
		} finally {
			if (!shot.isRemoved()) {
				shot.discard();
			}
			target.discard();
		}
		helper.succeed();
	}
}
