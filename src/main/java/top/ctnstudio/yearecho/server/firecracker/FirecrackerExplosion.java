package top.ctnstudio.yearecho.server.firecracker;

import top.ctnstudio.yearecho.world.entity.firecracker.BigRedFirecracker;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.api.physics.BlastField;
import top.ctnstudio.yearecho.events.FirecrackerWorldEvents;
import top.ctnstudio.yearecho.common.gameplay.firecracker.fuse.FuseState;
import top.ctnstudio.yearecho.network.clientbound.FirecrackerBurstPayload;
import top.ctnstudio.yearecho.network.clientbound.FirecrackerBurstPayload.Style;
import top.ctnstudio.yearecho.registry.YearEchoCriteriaTriggers;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypeTags;

import java.util.List;
import java.util.UUID;

public class FirecrackerExplosion {
	public static final float DAMAGE_LIGHT = 1.0F;
	public static final float DAMAGE_SNAP = DAMAGE_LIGHT * 0.5F;
	public static final float SNAP_POWER = 0.6F;
	public static final double SNAP_KNOCKBACK = 0.14;
	public static final double SNAP_LIFT = 0.04;
	public static final float DAMAGE_STANDARD = 3.0F;
	public static final float DAMAGE_LARGE_CRACKER = DAMAGE_STANDARD * 2.0F;
	public static final float DAMAGE_HEAVY = 4.0F;
	public static final float DAMAGE_PEAK = 5.0F;
	private static final float RETREAT_RADIUS = 6.0F;
	private static final int RETREAT_DISTANCE = 8;
	private static final int RETREAT_HEIGHT = 4;
	private static final double RETREAT_SPEED = 1.3;
	private static final double BLAST_FISHING_RADIUS = 4.0;
	private static final float BLAST_FISHING_DAMAGE = 6.0F;
	private static final double KNOCKBACK_RADIUS = 3.0;
	private static final double KNOCKBACK_STRENGTH = 0.32;
	private static final double KNOCKBACK_MIN_LIFT = 0.10;
	private static final float LIGHT_BLAST_RADIUS = 1.2F;
	private static final double LIGHT_KNOCKBACK_RADIUS = 2.5;
	private static final double LIGHT_KNOCKBACK_STRENGTH = 0.28;
	private static final double LIGHT_KNOCKBACK_MIN_LIFT = 0.08;
	private static final double CHAIN_RADIUS = 1.75;
	private static final double BIG_RED_CHAIN_RADIUS = 0.25;

	public static Style ordinaryStyle(@Nullable FuseState fuse) {
		return fuse != null && fuse.isBlastIgnited() ? Style.INSTANT : Style.STANDARD;
	}

	public static void sendEffect(ServerLevel level, Vec3 pos, Style style) {
		var chunk = new ChunkPos(BlockPos.containing(pos));
		var effect = new FirecrackerBurstPayload(pos, style);
		if (!style.isPriming()) {
			PacketDistributor.sendToPlayersTrackingChunk(level, chunk, effect);
			return;
		}
		// 只向支持该消息的客户端发送点火预效，避免误播成普通爆炸。
		for (ServerPlayer player : level.getChunkSource().chunkMap.getPlayers(chunk, false)) {
			if (player.connection.hasChannel(effect)) {
				PacketDistributor.sendToPlayer(player, effect);
			}
		}
	}

	public static void burstLight(ServerLevel level, Vec3 pos, @Nullable Entity source, @Nullable UUID owner) {
		burstLight(level, pos, source, owner, Style.MATCH);
	}

	public static void burstLight(ServerLevel level, Vec3 pos, @Nullable Entity source, @Nullable UUID owner, Style style) {
		if (style == Style.STRING_POP || style == Style.STRING_FINALE) {
			scareNearby(level, pos, owner);
			var field = new BlastField(level, pos, SNAP_POWER, 1.0F);
			if (source instanceof BigRedFirecracker red) {
				FirecrackerWorldEvents.applyBigRedBlast(level, red, field, BIG_RED_CHAIN_RADIUS, owner);
			} else {
				for (var target : BigRedFirecracker.near(level, new AABB(pos, pos).inflate(CHAIN_RADIUS))) {
					target.applyBlastImpulse(field, CHAIN_RADIUS, 0.5F, 1);
				}
			}
			for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos, pos).inflate(CHAIN_RADIUS),
					entity -> canKnockback(entity, pos, CHAIN_RADIUS))) {
				double falloff = 1.0 - living.distanceToSqr(pos) / (CHAIN_RADIUS * CHAIN_RADIUS);
				pushAway(living, field, 0.06, 0.012, falloff);
			}
			sendEffect(level, pos, style);
			return;
		}
		if (style == Style.SNAP) {
			burst(level, pos, source, owner, SNAP_POWER, LIGHT_KNOCKBACK_RADIUS,
					SNAP_KNOCKBACK, SNAP_LIFT, DAMAGE_SNAP, style, 1.0F);
			return;
		}
		burst(level, pos, source, owner, LIGHT_BLAST_RADIUS, LIGHT_KNOCKBACK_RADIUS,
				LIGHT_KNOCKBACK_STRENGTH, LIGHT_KNOCKBACK_MIN_LIFT, DAMAGE_LIGHT, style, 1.0F);
	}

	public static BlastField fieldFor(Explosion explosion, ServerLevel level, Vec3 center, float power) {
		return explosion instanceof Burst burst ? burst.field : new BlastField(level, center, power, 1.0F);
	}

	public static void burstLargeCracker(ServerLevel level, Vec3 pos, @Nullable Entity source, @Nullable UUID owner) {
		burst(level, pos, source, owner, RETREAT_RADIUS / 2.0F, KNOCKBACK_RADIUS,
				KNOCKBACK_STRENGTH, KNOCKBACK_MIN_LIFT, DAMAGE_LARGE_CRACKER, Style.LARGE, 2.0F);
	}

	public static void burst(ServerLevel level, Vec3 pos, @Nullable Entity source, @Nullable UUID owner) {
		burst(level, pos, source, owner, DAMAGE_STANDARD, Style.STANDARD);
	}

	public static void burst(ServerLevel level, Vec3 pos, @Nullable Entity source, @Nullable UUID owner, Style style) {
		burst(level, pos, source, owner, DAMAGE_STANDARD, style);
	}

	public static void burst(ServerLevel level, Vec3 pos, @Nullable Entity source, @Nullable UUID owner, float maxDamage) {
		burst(level, pos, source, owner, maxDamage, Style.STANDARD);
	}

	public static void burst(ServerLevel level, Vec3 pos, @Nullable Entity source, @Nullable UUID owner,
	                         float maxDamage, Style style) {
		burst(level, pos, source, owner, RETREAT_RADIUS / 2.0F, KNOCKBACK_RADIUS,
				KNOCKBACK_STRENGTH, KNOCKBACK_MIN_LIFT, maxDamage, style, 1.0F);
	}

	private static void burst(
			ServerLevel level,
			Vec3 pos,
			@Nullable Entity source,
			@Nullable UUID owner,
			float explosionRadius,
			double knockbackRadius, double knockbackStrength,
			double knockbackMinLift, float maxDamage,
			Style style, float impulseScale) {
		Entity igniter = owner == null ? null : level.getEntity(owner);
		Entity directSource = source == null ? igniter : source;
		DamageSource damageSource = level.damageSources().explosion(directSource, igniter);
		var explosion = new Burst(level, directSource, damageSource, pos, explosionRadius, impulseScale);

		if (EventHooks.onExplosionStart(level, explosion)) {
			return;
		}
		PyroProgress.exploded(level, explosion, source, owner);
		level.gameEvent(directSource, GameEvent.EXPLODE, pos);

		double scanRadius = Math.max(RETREAT_RADIUS, knockbackRadius);
		// 背包爆炸没有投掷实体，不能把负责伤害归属的点燃者排除在外。
		List<Entity> affected = level.getEntities(source, new AABB(pos, pos).inflate(scanRadius),
				entity -> canRetreat(entity, pos) || canKnockback(entity, pos, knockbackRadius));
		var fragile = explosion.getToBlow();
		FragileBlocks.collect(level, pos, explosionRadius, igniter, fragile);
		EventHooks.onExplosionDetonate(level, explosion, affected, scanRadius);
		boolean shattered = FragileBlocks.shatter(level, fragile, directSource);

		boolean inWater = level.getFluidState(BlockPos.containing(pos)).is(FluidTags.WATER);
		for (Entity entity : affected) {
			if (entity instanceof LivingEntity living && living.level() == level
					&& canKnockback(living, pos, knockbackRadius)) {
				applyBlastImpact(level, explosion, living, explosion.field, damageSource, knockbackRadius, knockbackStrength,
						knockbackMinLift, inWater && living instanceof AbstractFish ? 0.0F : maxDamage);
			}
			if (entity instanceof PathfinderMob mob && mob.level() == level && canRetreat(mob, pos)) {
				retreat(level, mob, pos, owner);
			}
		}
		ServerPlayer ownerPlayer = owner == null ? null : level.getServer().getPlayerList().getPlayer(owner);
		if (shattered && ownerPlayer != null) {
			YearEchoCriteriaTriggers.SHATTER_FRAGILE.get().trigger(ownerPlayer);
		}
		handleUnderwaterBlastFishing(level, pos, damageSource, ownerPlayer);
		PyroProgress.afterDamage(level, explosion);

		sendEffect(level, pos, style);
	}

	private static void handleUnderwaterBlastFishing(
			ServerLevel level,
			Vec3 pos,
			DamageSource damageSource,
			@Nullable ServerPlayer ownerPlayer) {
		if (!level.getFluidState(BlockPos.containing(pos)).is(FluidTags.WATER)) {
			return;
		}
		level.sendParticles(ParticleTypes.BUBBLE, pos.x, pos.y, pos.z, 24, 0.8, 0.5, 0.8, 0.15);
		level.sendParticles(ParticleTypes.SPLASH, pos.x, pos.y + 0.3, pos.z, 20, 0.9, 0.4, 0.9, 0.2);

		List<AbstractFish> fishes = level.getEntitiesOfClass(AbstractFish.class,
				new AABB(pos, pos).inflate(BLAST_FISHING_RADIUS),
				fish -> fish.isAlive() && fish.distanceToSqr(pos) <= BLAST_FISHING_RADIUS * BLAST_FISHING_RADIUS);
		boolean hitAny = false;
		for (AbstractFish fish : fishes) {
			if (fish.hurt(damageSource, BLAST_FISHING_DAMAGE)) {
				hitAny = true;
			}
			fish.push(0.0, 0.45, 0.0);
			fish.hurtMarked = true;
		}
		if (hitAny && ownerPlayer != null) {
			YearEchoCriteriaTriggers.BLAST_FISHING.get().trigger(ownerPlayer);
		}
	}

	public static void scareNearby(ServerLevel level, Vec3 pos, UUID owner) {
		for (PathfinderMob mob : level.getEntitiesOfClass(PathfinderMob.class, new AABB(pos, pos).inflate(RETREAT_RADIUS),
				candidate -> canRetreat(candidate, pos))) {
			retreat(level, mob, pos, owner);
		}
	}

	private static void retreat(ServerLevel level, PathfinderMob mob, Vec3 pos, UUID owner) {
		if (!mob.isAlive()) {
			return;
		}
		boolean eligible = !(mob instanceof Creeper creeper) || creeper.getSwellDir() > 0;
		Vec3 destination = DefaultRandomPos.getPosAway(mob, RETREAT_DISTANCE, RETREAT_HEIGHT, pos);
		if (destination != null && destination.distanceToSqr(pos) > mob.distanceToSqr(pos)
				&& mob.getNavigation().moveTo(destination.x, destination.y, destination.z, RETREAT_SPEED) && eligible) {
			if (mob instanceof Creeper creeper) {
				creeper.setSwellDir(-1);
			}
			PyroProgress.award(level, owner, "bamboo_scare_mobs");
		}
	}

	private static boolean canRetreat(Entity entity, Vec3 pos) {
		return entity.getType().is(YearEchoEntityTypeTags.FRIGHTENED_BY_FIRECRACKERS)
				&& entity.isAlive() && entity.distanceToSqr(pos) <= RETREAT_RADIUS * RETREAT_RADIUS;
	}

	private static boolean canKnockback(Entity entity, Vec3 pos, double knockbackRadius) {
		return entity instanceof LivingEntity living && living.isAlive() && !living.isSpectator()
				&& living.distanceToSqr(pos) <= knockbackRadius * knockbackRadius;
	}

	private static void applyBlastImpact(
			ServerLevel level, Explosion explosion,
			LivingEntity living,
			BlastField field,
			DamageSource damageSource,
			double knockbackRadius, double knockbackStrength,
			double knockbackMinLift, float maxDamage) {
		Vec3 pos = field.origin();
		double distance = Math.sqrt(living.distanceToSqr(pos));
		double falloff = 1.0 - distance / knockbackRadius;
		if (falloff <= 0.0) {
			return;
		}
		if (maxDamage > 0.0F) {
			float damage = (float) (maxDamage * falloff);
			if (damage > 0.0F && living.hurt(damageSource, damage)) {
				PyroProgress.harmed(level, explosion, living);
			}
		}
		if (!living.isAlive()) {
			return;
		}
		pushAway(living, field, knockbackStrength, knockbackMinLift, falloff);
	}

	private static void pushAway(LivingEntity living, BlastField field, double knockbackStrength,
	                             double knockbackMinLift, double falloff) {
		Vec3 delta = living.getBoundingBox().getCenter().subtract(field.origin());
		double length = delta.length();
		double strength = knockbackStrength * falloff;
		double pushX = length > 1.0E-4 ? (delta.x / length) * strength : 0.0;
		double pushY = Math.max(knockbackMinLift * falloff, length > 1.0E-4 ? (delta.y / length) * strength : 0.0);
		double pushZ = length > 1.0E-4 ? (delta.z / length) * strength : 0.0;
		Vec3 impulse = field.focus(living.getBoundingBox(), new Vec3(pushX, pushY, pushZ));
		living.push(impulse.x, impulse.y, impulse.z);
		living.hurtMarked = true;
	}

	private static class Burst extends Explosion {
		private final BlastField field;

		private Burst(ServerLevel level, @Nullable Entity directSource, DamageSource damageSource, Vec3 pos,
		              float explosionRadius, float impulseScale) {
			super(level, directSource, damageSource,
					null, pos.x, pos.y, pos.z, explosionRadius, false, Explosion.BlockInteraction.KEEP,
					ParticleTypes.EXPLOSION, ParticleTypes.EXPLOSION, SoundEvents.GENERIC_EXPLODE);
			this.field = new BlastField(level, pos, explosionRadius, impulseScale);
		}
	}
}
