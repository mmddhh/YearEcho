package top.ctnstudio.yearecho.common.item.festival;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import top.ctnstudio.yearecho.common.entity.festival.NianBeast;
import top.ctnstudio.yearecho.registry.YearEchoSounds;
import top.ctnstudio.yearecho.server.firecracker.PyroProgress;

import java.util.Comparator;

public final class SkyMonkeyItem extends Item {
	public SkyMonkeyItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (level instanceof ServerLevel server) {
			Snowball rocket = new Snowball(level, player);
			rocket.setItem(stack.copyWithCount(1));
			Vec3 aim = server.getEntitiesOfClass(NianBeast.class, player.getBoundingBox().inflate(24),
							beast -> beast.takingOff() && player.hasLineOfSight(beast)).stream()
					.min(Comparator.comparingDouble(beast -> player.distanceToSqr(beast)))
					.map(beast -> beast.getBoundingBox().getCenter().subtract(rocket.position()))
					.orElseGet(player::getLookAngle);
			aim = aim.add(0, aim.lengthSqr() * 0.003, 0);
			rocket.shoot(aim.x, aim.y, aim.z, 2.4F, 0);
			if (!server.addFreshEntity(rocket)) {
				return InteractionResultHolder.fail(stack);
			}
			PyroProgress.lit(server, player.getUUID());
			rocket.playSound(YearEchoSounds.FIREWORK_LAUNCH.get(), 1, 1.4F);
			player.getCooldowns().addCooldown(this, 10);
			if (!player.isCreative()) {
				stack.shrink(1);
			}
		}
		return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
	}
}
