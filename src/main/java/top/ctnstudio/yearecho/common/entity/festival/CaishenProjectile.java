package top.ctnstudio.yearecho.common.entity.festival;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;
import top.ctnstudio.yearecho.registry.YearEchoItems;

public class CaishenProjectile extends ThrowableItemProjectile {
	public CaishenProjectile(EntityType<? extends CaishenProjectile> type, Level level) {
		super(type, level);
	}

	static void launch(Caishen boss, Item item, Vec3 origin, Vec3 velocity) {
		Level level = boss.level();
		CaishenProjectile shot = new CaishenProjectile(YearEchoEntityTypes.CAISHEN_PROJECTILE.get(), level);
		shot.setOwner(boss);
		shot.setItem(new ItemStack(item));
		shot.setPos(origin);
		shot.setNoGravity(true);
		shot.setDeltaMovement(velocity);
		if (level.hasChunkAt(shot.blockPosition()) && level.noCollision(shot)) {
			level.addFreshEntity(shot);
		}
	}

	@Override
	protected Item getDefaultItem() {
		return YearEchoItems.COPPER_COIN.get();
	}

	@Override
	protected boolean canHitEntity(Entity entity) {
		return entity instanceof Player player && !player.isCreative() && !player.isSpectator() && super.canHitEntity(entity);
	}

	@Override
	public void tick() {
		if (!level().isClientSide() && (tickCount >= 50 || !(getOwner() instanceof Caishen boss) || !boss.isAlive())) {
			discard();
			return;
		}
		super.tick();
	}

	@Override
	protected void onHit(HitResult hit) {
		if (!(level() instanceof ServerLevel server)) {
			return;
		}
		if (getItem().is(YearEchoItems.GOLD_INGOT_SYCEE.get())) {
			Vec3 point = hit.getLocation();
			setPos(point);
			server.sendParticles(ParticleTypes.CRIT, getX(), getY(), getZ(), 24, .8, .25, .8, .12);
			for (Player player : level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(2.5))) {
				if (player.position().distanceToSqr(point) <= 6.25 && player.hasLineOfSight(this)) {
					strike(player, 9);
				}
			}
		} else {
			if (hit instanceof EntityHitResult contact && contact.getEntity() instanceof Player player) {
				if (getItem().is(YearEchoItems.RED_ENVELOPE.get())) {
					if (strike(player, 5)) {
						player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 45, 5));
					}
				} else {
					strike(player, 4);
				}
			}
		}
		discard();
	}

	private boolean strike(Player player, float damage) {
		return !player.isCreative() && !player.isSpectator() && player.hurt(damageSources().thrown(this, getOwner()), damage);
	}
}
