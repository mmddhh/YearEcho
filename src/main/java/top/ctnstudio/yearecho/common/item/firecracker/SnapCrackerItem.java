package top.ctnstudio.yearecho.common.item.firecracker;

import net.minecraft.core.Direction;
import net.minecraft.core.Position;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileItem;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import top.ctnstudio.yearecho.common.entity.projectile.firecracker.ThrownSnapCracker;
import top.ctnstudio.yearecho.util.firecracker.FuseIgnitionUtil;

public class SnapCrackerItem extends Item implements ProjectileItem {
	private static final float THROW_SPEED = 1.5F;
	private static final float THROW_INACCURACY = 1.0F;

	public SnapCrackerItem(Item.Properties properties) {
		super(properties);
	}

	@Override
	public @NotNull InteractionResultHolder<ItemStack> use(Level level, Player player, @NotNull InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		level.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.SNOWBALL_THROW, SoundSource.NEUTRAL,
				0.5F, 0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));

		if (!level.isClientSide()) {
			ThrownSnapCracker projectile = new ThrownSnapCracker(level, player);
			projectile.setItem(stack);
			projectile.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F,
					THROW_SPEED, THROW_INACCURACY);
			if (!level.addFreshEntity(projectile)) {
				return InteractionResultHolder.fail(stack);
			}
			FuseIgnitionUtil.consumeLaunched(player, stack);
		}
		player.awardStat(Stats.ITEM_USED.get(this));
		return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
	}

	@Override
	public @NotNull Projectile asProjectile(Level level, Position pos, ItemStack stack, Direction direction) {
		ThrownSnapCracker projectile = new ThrownSnapCracker(level, pos.x(), pos.y(), pos.z());
		projectile.setItem(stack);
		return projectile;
	}
}
