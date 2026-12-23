package top.ctnstudio.yearecho.client.effect.firework;

import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.FireworkParticles;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.mesdag.particlestorm.particle.MolangParticleEngine;
import org.mesdag.particlestorm.particle.ParticleEmitter;
import top.ctnstudio.yearecho.client.effect.firecracker.FirecrackerEffects;
import top.ctnstudio.yearecho.common.entity.firework.FireworkCarrierEntity;
import top.ctnstudio.yearecho.common.entity.firework.LargeFireworkTubeEntity;
import top.ctnstudio.yearecho.common.resource.ModParticleEffects;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import top.ctnstudio.yearecho.registry.YearEchoSounds;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;
import top.ctnstudio.yearecho.util.firecracker.FireworkFlightUtil;

import java.util.ArrayList;
import java.util.List;

public class FireworkEffects {
	private static final double VANILLA_RANGE_SQUARED = 32.0 * 32.0;
	private static final double MAX_OUTLINE_RANGE_SQUARED = 96.0 * 96.0;
	private static final List<FireworkExplosion> DEFAULT_FESTIVAL_EXPLOSIONS = List.of(
			new FireworkExplosion(
					FireworkExplosion.Shape.BURST,
					IntList.of(0xFF2B2B, 0xFFD23F, 0xFF6B35),
					IntList.of(0xFFF3B0, 0xFF9F1C),
					true,
					true));
	private static final List<FireworkExplosion> DEFAULT_BIG_EXPLOSIONS = List.of(
			new FireworkExplosion(
					FireworkExplosion.Shape.LARGE_BALL,
					IntList.of(0xE61919, 0xFFD700, 0xFF4D6D),
					IntList.of(0xFFF3B0, 0xFFAA00),
					true,
					true),
			new FireworkExplosion(
					FireworkExplosion.Shape.STAR,
					IntList.of(0xFFD700, 0xFF3333),
					IntList.of(0xFFFFFF),
					true,
					true));

	public static void launchSmoke(Level level, Vec3 center) {
		if (cameraDistanceSquared(center) > VANILLA_RANGE_SQUARED) {
			return;
		}
		MolangParticleEngine.INSTANCE.addEmitter(new ParticleEmitter(level, center, ModParticleEffects.TWO_STAGE_SMOKE));
	}

	public static void tickFlightEffects(Entity entity) {
		if (!entity.level().isClientSide()) {
			return;
		}
		if (entity instanceof FireworkRocketEntity rocket) {
			// 近处的尾迹由原版绘制，这里只补绘远处礼花筒发射的尾迹。
			if (!inDistantRange(cameraDistanceSquared(rocket.position()))) {
				return;
			}
			var stack = rocket.getItem();
			if (!stack.has(YearEchoDataComponents.FIREWORK_TUBE_LAUNCH.get())) {
				return;
			}
			Vec3 speed = rocket.getDeltaMovement().scale(-0.5);
			rocket.level().addParticle(ParticleTypes.FIREWORK, true, rocket.getX(), rocket.getY(), rocket.getZ(),
					speed.x, speed.y, speed.z);
			return;
		}
		if (!(entity instanceof FireworkCarrierEntity firework)
				|| firework.isSalvo() || !firework.isIgnited()
				|| firework.getFuseTicks() != 0) {
			return;
		}
		if ((firework.tickCount + firework.getId()) % 4 != 0) {
			return;
		}
		boolean large = firework instanceof LargeFireworkTubeEntity;
		Vec3 bottom = EntityContactBoxes.localToWorldPosition(firework, new Vec3(0.0, large ? -0.06 : -0.04, 0.0), 1.0F);
		double distance = cameraDistanceSquared(bottom);
		if (!inDistantRange(distance)) {
			return;
		}
		Vec3 axis = FireworkFlightUtil.direction(EntityContactBoxes.rotation(firework, 1.0F));
		Vec3 velocity = FireworkFlightUtil.exhaust(axis, large ? 0.43 : 0.32);
		firework.level().addParticle(ParticleTypes.FIREWORK, true, bottom.x, bottom.y, bottom.z,
				velocity.x, velocity.y, velocity.z);
	}

	public static void twoStageBurst(Level level, Vec3 center, boolean aerial) {
		twoStageBurst(level, center, aerial, List.of());
	}

	public static void twoStageBurst(Level level, Vec3 center, boolean aerial, List<FireworkExplosion> explosions) {
		if (!level.isClientSide()) {
			return;
		}
		if (!aerial) {
			MolangParticleEngine.INSTANCE.addEmitter(new ParticleEmitter(level, center, ModParticleEffects.TWO_STAGE_FLASH_1));
			launchSmoke(level, center);
			return;
		}
		MolangParticleEngine.INSTANCE.addEmitter(new ParticleEmitter(level, center, ModParticleEffects.TWO_STAGE_FLASH_2));
		level.addParticle(ParticleTypes.FLASH, center.x, center.y, center.z, 0.0, 0.0, 0.0);
		double distanceSquared = cameraDistanceSquared(center);
		if (distanceSquared <= VANILLA_RANGE_SQUARED) {
			radial(level, center, ParticleTypes.FIREWORK, 36, 0.28, 0.38, false);
		} else {
			if (inDistantRange(distanceSquared)) {
				radial(level, center, ParticleTypes.FIREWORK, 14, 0.28, 0.38, true);
			}
		}
		radial(level, center, ParticleTypes.FLAME, 16, 0.2, 0.14, false);
		if (explosions != null && !explosions.isEmpty()) {
			stars(level, center, Vec3.ZERO, explosions);
		}
	}

	public static void burst(Level level, Vec3 center, boolean large) {
		burst(level, center, large, List.of());
	}

	public static void burst(Level level, Vec3 center, boolean large, List<FireworkExplosion> explosions) {
		if (!level.isClientSide()) {
			return;
		}
		FirecrackerEffects.rocketBurst(level, center);
		if (large) {
			radial(level, center, ParticleTypes.EXPLOSION, 4, 0.6, 0.05, false);
		}
		level.playLocalSound(center.x, center.y, center.z, YearEchoSounds.FIREWORK_BURST.get(),
				SoundSource.AMBIENT, 1.0F, large ? 0.9F : 1, true);
		List<FireworkExplosion> combined = new ArrayList<>(large ? DEFAULT_BIG_EXPLOSIONS : DEFAULT_FESTIVAL_EXPLOSIONS);
		if (explosions != null) {
			combined.addAll(explosions);
		}
		stars(level, center, Vec3.ZERO, combined);
		double distanceSquared = cameraDistanceSquared(center);
		int distantSparks = distantSparkCount(distanceSquared, large);
		if (distantSparks > 0) {
			radial(level, center, ParticleTypes.FIREWORK, distantSparks, large ? 0.5 : 0.25,
					large ? 0.55 : 0.35, true);
		}
		radial(level, center, ParticleTypes.FLAME, large ? 28 : 16, large ? 0.4 : 0.2,
				large ? 0.2 : 0.12, false);
	}

	private static int distantSparkCount(double distanceSquared, boolean large) {
		return inDistantRange(distanceSquared) ? (large ? 18 : 12) : 0;
	}

	private static boolean inDistantRange(double distanceSquared) {
		return distanceSquared > VANILLA_RANGE_SQUARED && distanceSquared <= MAX_OUTLINE_RANGE_SQUARED;
	}

	private static double cameraDistanceSquared(Vec3 position) {
		return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(position);
	}

	private static void radial(
			Level level,
			Vec3 center,
			ParticleOptions particle,
			int count,
			double spread,
			double speed,
			boolean force) {
		RandomSource random = level.getRandom();
		for (int index = 0; index < count; index++) {
			Vec3 direction = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize();
			Vec3 position = center.add(direction.scale(random.nextDouble() * spread));
			Vec3 velocity = direction.scale(speed * (0.5 + random.nextDouble()));
			level.addParticle(particle, force, position.x, position.y, position.z, velocity.x, velocity.y, velocity.z);
		}
	}

	public static void stars(Level level, Vec3 center, Vec3 motion, List<FireworkExplosion> explosions) {
		if (explosions.isEmpty()) {
			level.createFireworks(center.x, center.y, center.z, motion.x, motion.y, motion.z, explosions);
			return;
		}
		Minecraft.getInstance().particleEngine.add(new VisualStarter((ClientLevel) level, center, motion, explosions));
	}

	public static class VisualStarter extends FireworkParticles.Starter {
		private VisualStarter(ClientLevel level, Vec3 center, Vec3 motion, List<FireworkExplosion> explosions) {
			super(level, center.x, center.y, center.z, motion.x, motion.y, motion.z, Minecraft.getInstance().particleEngine, explosions);
		}
	}
}
