package top.ctnstudio.yearecho.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import top.ctnstudio.yearecho.registry.YearEchoItems;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

final class GranularLoad {
	static void run(GameTestHelper helper) {
		var world = helper.getLevel();
		var origin = helper.absolutePos(new BlockPos(0, 66, 0));
		var area = new AABB(origin).inflate(16);
		int before = world.getEntitiesOfClass(Entity.class, area, entity -> !(entity instanceof Player)).size();
		for (int i = 0; i < 4; i++) {
			var player = helper.makeMockPlayer(GameType.SURVIVAL);
			player.setPos(origin.east(i).getCenter());
			var shovel = new ItemStack(YearEchoItems.GRAIN_SHOVEL.get());
			player.setItemInHand(InteractionHand.MAIN_HAND, shovel);
			player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SAND));
			for (int stroke = 0; stroke < 64; stroke++) {
				shovel.use(world, player, InteractionHand.MAIN_HAND);
				player.stopUsingItem();
			}
			helper.assertTrue(shovel.getCount() == 1, "Unlimited emitter consumed");
		}
		helper.assertTrue(world.getEntitiesOfClass(Entity.class, area, entity -> !(entity instanceof Player)).size() == before, "Emitter created server particles");
		helper.succeed();
	}
}
