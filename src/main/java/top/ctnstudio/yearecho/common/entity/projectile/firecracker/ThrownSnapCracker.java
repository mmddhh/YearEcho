package top.ctnstudio.yearecho.common.entity.projectile.firecracker;

import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.api.firecracker.ChainIgnitable;
import top.ctnstudio.yearecho.api.physics.BlastField;
import top.ctnstudio.yearecho.common.gameplay.festival.FestivalProgress;
import top.ctnstudio.yearecho.common.gameplay.firecracker.fuse.FuseState;
import top.ctnstudio.yearecho.network.clientbound.FirecrackerBurstPayload.Style;
import top.ctnstudio.yearecho.registry.YearEchoCriteriaTriggers;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;
import top.ctnstudio.yearecho.registry.YearEchoItems;
import top.ctnstudio.yearecho.server.firecracker.FirecrackerExplosion;
import top.ctnstudio.yearecho.server.firecracker.FragileBlocks;
import top.ctnstudio.yearecho.server.firecracker.PotTransfer;
import top.ctnstudio.yearecho.server.firecracker.PyroProgress;
import top.ctnstudio.yearecho.util.firecracker.FuseIgnitionUtil;

import java.util.List;
import java.util.UUID;

public class ThrownSnapCracker extends ThrowableItemProjectile implements ChainIgnitable {
	private static final float BLAST_RADIUS = 2.5F;
	private static final long UNSET_CHAIN_DETONATE_TICK = Long.MIN_VALUE;
	private static final String CHAIN_DETONATE_TICK_TAG = "ChainDetonateTick";
	private @Nullable Vec3 launchPoint;
	private long chainDetonateTick = UNSET_CHAIN_DETONATE_TICK;

	public ThrownSnapCracker(EntityType<? extends ThrownSnapCracker> type, Level level) {
		super(type, level);
	}

	public ThrownSnapCracker(Level level, LivingEntity shooter) {
		super(YearEchoEntityTypes.FIRECRACKER_SNAP.get(), shooter, level);
	}

	public ThrownSnapCracker(Level level, double x, double y, double z) {
		super(YearEchoEntityTypes.FIRECRACKER_SNAP.get(), x, y, z, level);
	}

	@Override
	public void onAddedToLevel() {
		super.onAddedToLevel();
		if (!level().isClientSide() && launchPoint == null) {
			launchPoint = position();
		}
	}

	@Override
	public void addAdditionalSaveData(@NotNull CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		if (launchPoint != null) {
			tag.putDouble("LaunchX", launchPoint.x);
			tag.putDouble("LaunchY", launchPoint.y);
			tag.putDouble("LaunchZ", launchPoint.z);
		}
		if (chainDetonateTick != UNSET_CHAIN_DETONATE_TICK) {
			tag.putLong(CHAIN_DETONATE_TICK_TAG, chainDetonateTick);
		}
	}

	@Override
	public void readAdditionalSaveData(@NotNull CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		launchPoint = tag.contains("LaunchX", Tag.TAG_ANY_NUMERIC) && tag.contains("LaunchY", Tag.TAG_ANY_NUMERIC)
				&& tag.contains("LaunchZ", Tag.TAG_ANY_NUMERIC)
				? new Vec3(tag.getDouble("LaunchX"), tag.getDouble("LaunchY"), tag.getDouble("LaunchZ")) : null;
		chainDetonateTick = tag.contains(CHAIN_DETONATE_TICK_TAG, Tag.TAG_LONG)
				? tag.getLong(CHAIN_DETONATE_TICK_TAG) : UNSET_CHAIN_DETONATE_TICK;
	}

	public void armChainDetonation(ServerLevel server, @Nullable UUID owner) {
		igniteForChainDetonation(server, owner);
	}

	@Override
	public void armChainFuse(ServerLevel server, @Nullable UUID owner, long targetTick) {
		if (chainDetonateTick == UNSET_CHAIN_DETONATE_TICK) {
			PyroProgress.entityLit(this, getOwner() == null ? owner : getOwner().getUUID());
		}
		if (getOwner() == null && owner != null) {
			setOwner(server.getEntity(owner));
		}
		if (chainDetonateTick == UNSET_CHAIN_DETONATE_TICK || targetTick < chainDetonateTick) {
			chainDetonateTick = targetTick;
		}
	}

	@Override
	public void tick() {
		if (!isRemoved() && level() instanceof ServerLevel server && chainDetonateTick != UNSET_CHAIN_DETONATE_TICK) {
			if (FuseState.now(server) >= chainDetonateTick) {
				chainDetonateTick = UNSET_CHAIN_DETONATE_TICK;
				detonate(server, position());
				discard();
			}
			return;
		}
		super.tick();
		if (!isRemoved() && level() instanceof ServerLevel server && FuseIgnitionUtil.isInLavaHazard(server, this)) {
			detonate(server, position());
			discard();
		}
	}

	@Override
	public ItemStack getPickedResult(@NotNull HitResult target) {
		ItemStack stack = getItem();
		return stack.isEmpty() ? new ItemStack(YearEchoItems.FIRECRACKER_SNAP.get()) : stack.copyWithCount(1);
	}

	@Override
	protected @NotNull Item getDefaultItem() {
		return YearEchoItems.FIRECRACKER_SNAP.get();
	}

	@Override
	protected void onHit(@NotNull HitResult hit) {
		if (level() instanceof ServerLevel world && hit instanceof BlockHitResult block && block.getDirection() == Direction.UP
				&& PotTransfer.atMouth(world, block.getLocation(), getItem().copyWithCount(1), getOwner())) {
			discard();
			return;
		}
		boolean potHit = hit instanceof BlockHitResult block && level().getBlockState(block.getBlockPos()).is(Blocks.DECORATED_POT);
		if (hit instanceof EntityHitResult direct && direct.getEntity() instanceof LivingEntity
				&& launchPoint != null && launchPoint.distanceToSqr(hit.getLocation()) >= 625.0
				&& getOwner() instanceof ServerPlayer shooter) {
			FestivalProgress.trigger(shooter, "long_range_snap_hit");
		}
		super.onHit(hit);
		if (!(level() instanceof ServerLevel server) || isRemoved()) {
			return;
		}
		if (potHit && hit instanceof BlockHitResult block && !server.getBlockState(block.getBlockPos()).is(Blocks.DECORATED_POT)
				&& getOwner() instanceof ServerPlayer player) {
			YearEchoCriteriaTriggers.SHATTER_FRAGILE.get().trigger(player);
		}
		detonate(server, hit.getLocation());
		discard();
	}

	private void detonate(ServerLevel server, Vec3 impact) {
		Entity owner = getOwner();
		DamageSource damageSource = server.damageSources().explosion(this, owner);
		Explosion explosion = new Explosion(server, this, damageSource,
				null, impact.x, impact.y, impact.z, FirecrackerExplosion.SNAP_POWER, false, Explosion.BlockInteraction.KEEP,
				ParticleTypes.EXPLOSION, ParticleTypes.EXPLOSION, SoundEvents.GENERIC_EXPLODE);

		if (EventHooks.onExplosionStart(server, explosion)) {
			return;
		}
		PyroProgress.exploded(server, explosion, this, owner == null ? null : owner.getUUID());
		server.gameEvent(this, GameEvent.EXPLODE, impact);
		server.playSound(null, impact.x, impact.y, impact.z,
				SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.NEUTRAL, 0.85F, 2.1F);

		List<Entity> affected = server.getEntities(this, new AABB(impact, impact).inflate(BLAST_RADIUS),
				entity -> entity instanceof LivingEntity && entity.isAlive() && !entity.isSpectator()
						&& entity.distanceToSqr(impact) <= BLAST_RADIUS * BLAST_RADIUS);
		var fragile = explosion.getToBlow();
		FragileBlocks.collect(server, impact, FirecrackerExplosion.SNAP_POWER, owner, fragile);
		EventHooks.onExplosionDetonate(server, explosion, affected, BLAST_RADIUS);
		boolean shattered = FragileBlocks.shatter(server, fragile, this);

		BlastField field = new BlastField(server, impact, FirecrackerExplosion.SNAP_POWER, 1.0F);
		for (Entity entity : affected) {
			if (entity instanceof LivingEntity living && living.isAlive() && !living.isSpectator()) {
				Vec3 push = living.position().subtract(impact);
				double distance = Math.max(push.length(), 0.25);
				double falloff = 1.0 - Math.min(distance / BLAST_RADIUS, 1.0);
				if (falloff > 0.0) {
					float damage = (float) (FirecrackerExplosion.DAMAGE_SNAP * falloff);
					if (damage > 0.0F && living.hurt(damageSource, damage)) {
						PyroProgress.harmed(server, explosion, living);
					}
					if (living.isAlive()) {
						// 原版实体命中点取目标位置，正中命中时无法由此计算径向方向。
						Vec3 direction = push.lengthSqr() == 0.0 ? getDeltaMovement() : push;
						Vec3 impulse = direction.normalize().scale(FirecrackerExplosion.SNAP_KNOCKBACK * falloff);
						Vec3 focused = field.focus(living.getBoundingBox(), new Vec3(impulse.x,
								Math.max(impulse.y, FirecrackerExplosion.SNAP_LIFT * falloff), impulse.z));
						living.push(focused.x, focused.y, focused.z);
						living.hurtMarked = true;
					}
				}
			}
		}
		FirecrackerExplosion.sendEffect(server, impact, Style.SNAP);
		PyroProgress.afterDamage(server, explosion);
		FirecrackerExplosion.scareNearby(server, impact, owner == null ? null : owner.getUUID());
		if (owner instanceof ServerPlayer serverPlayer) {
			if (shattered) {
				YearEchoCriteriaTriggers.SHATTER_FRAGILE.get().trigger(serverPlayer);
			}
			YearEchoCriteriaTriggers.SNAP_POP.get().trigger(serverPlayer);
		}
	}
}
