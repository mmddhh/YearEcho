package top.ctnstudio.yearecho.server.firecracker;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import top.ctnstudio.yearecho.api.physics.BlastField;

class BlastDamage {
	static final float DAMAGE_LIGHT = 1.0F;
	static final float DAMAGE_SNAP = DAMAGE_LIGHT * 0.5F;
	static final float SNAP_POWER = 0.6F;
	static final double SNAP_KNOCKBACK = 0.14;
	static final double SNAP_LIFT = 0.04;
	static final float DAMAGE_STANDARD = 3.0F;
	static final float DAMAGE_LARGE_CRACKER = DAMAGE_STANDARD * 2.0F;
	static final float DAMAGE_HEAVY = 4.0F;
	static final float DAMAGE_PEAK = 5.0F;
	static final double BLAST_FISHING_RADIUS = 4.0;
	static final float BLAST_FISHING_DAMAGE = 6.0F;

	static final double STRING_RADIUS = 1.75;

	static void pushStringTargets(ServerLevel level, BlastField field) {
		Vec3 pos = field.origin();
		for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos, pos).inflate(STRING_RADIUS),
				entity -> canKnockback(entity, pos, STRING_RADIUS))) {
			double falloff = 1.0 - living.distanceToSqr(pos) / (STRING_RADIUS * STRING_RADIUS);
			pushAway(living, field, 0.06, 0.012, falloff);
		}
	}

	static float ordinaryDamage(float maximum, boolean inWater, boolean fish) {
		return inWater && fish ? 0.0F : maximum;
	}

	static boolean canKnockback(Entity entity, Vec3 pos, double knockbackRadius) {
		return entity instanceof LivingEntity living && living.isAlive() && !living.isSpectator()
				&& living.distanceToSqr(pos) <= knockbackRadius * knockbackRadius;
	}

	static void applyBlastImpact(
			ServerLevel level, Explosion explosion,
			LivingEntity living,
			BlastField field,
			DamageSource damageSource,
			double knockbackRadius, double knockbackStrength,
			double knockbackMinLift, float maxDamage) {
		Vec3 pos = field.origin();
		double falloff = falloff(living.distanceToSqr(pos), knockbackRadius);
		if (falloff <= 0.0) {
			return;
		}
		if (maxDamage > 0.0F) {
			float damage = damage(maxDamage, falloff);
			if (damage > 0.0F && FirecrackerExplosion.hurt(level, living, damageSource, damage)) {
				PyroProgress.harmed(level, explosion, living);
			}
		}
		if (!living.isAlive()) {
			return;
		}

		pushAway(living, field, knockbackStrength, knockbackMinLift, falloff);
	}

	static void pushAway(LivingEntity living, BlastField field, double knockbackStrength,
	                             double knockbackMinLift, double falloff) {
		Vec3 delta = living.getBoundingBox().getCenter().subtract(field.origin());
		Vec3 impulse = field.focus(living.getBoundingBox(), impulse(delta, knockbackStrength, knockbackMinLift, falloff));
		living.push(impulse.x, impulse.y, impulse.z);
		living.hurtMarked = true;
	}

	static double falloff(double distanceSquared, double radius) {
		return Math.max(0.0, 1.0 - Math.sqrt(distanceSquared) / radius);
	}

	static float damage(float maximum, double falloff) {
		return (float) (maximum * falloff);
	}

	static Vec3 impulse(Vec3 delta, double knockbackStrength, double knockbackMinLift, double falloff) {
		double length = delta.length();
		double strength = knockbackStrength * falloff;
		double pushX = length > 1.0E-4 ? (delta.x / length) * strength : 0.0;
		double pushY = Math.max(knockbackMinLift * falloff, length > 1.0E-4 ? (delta.y / length) * strength : 0.0);
		double pushZ = length > 1.0E-4 ? (delta.z / length) * strength : 0.0;
		return new Vec3(pushX, pushY, pushZ);
	}
}
