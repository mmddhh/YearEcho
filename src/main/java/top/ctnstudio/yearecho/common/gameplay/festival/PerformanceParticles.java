package top.ctnstudio.yearecho.common.gameplay.festival;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class PerformanceParticles {
	private static final DustParticleOptions RED = new DustParticleOptions(new Vector3f(1, 0.06F, 0.01F), 1.15F);
	private static final DustParticleOptions GOLD = new DustParticleOptions(new Vector3f(1, 0.75F, 0.08F), 0.95F);

	private PerformanceParticles() {
	}

	public static void ironFlower(Level level, LivingEntity artist, int tick) {
		int phase = tick % 20;
		if (phase > 14 || phase % 2 != 0) {
			return;
		}
		Vec3 origin = artist.position().add(forward(artist).scale(1.5));
		for (int spoke = 0; spoke < 16; spoke++) {
			double angle = spoke * Math.PI / 8 + (tick / 20) * 0.25;
			double radius = phase * (spoke % 2 == 0 ? 0.15 : 0.1);
			double height = 0.9 + (0.65 + 0.1 * Math.sin(3 * angle)) * phase - 0.045 * phase * phase;
			Vec3 point = origin.add(radius * Math.cos(angle), height, radius * Math.sin(angle));
			dot(level, point, GOLD);
			level.addParticle(ParticleTypes.SMALL_FLAME, point.x, point.y, point.z,
					0.05 * Math.cos(angle), 0.12 - 0.015 * phase, 0.05 * Math.sin(angle));
		}
	}

	public static void dragon(Level level, LivingEntity artist, int tick) {
		if (tick % 2 != 0) {
			return;
		}
		for (int link = 0; link < 24; link++) {
			double angle = tick * 0.085 - link * 0.16;
			double height = 2.3 + 0.6 * Math.sin(angle * 3 - tick * 0.1);
			Vec3 joint = artist.position().add(2 * Math.cos(angle), height, 2 * Math.sin(angle));
			dot(level, joint, RED);
			dot(level, joint.add(0, 0.18, 0), GOLD);
			if (link == 0) {
				Vec3 side = new Vec3(Math.cos(angle), 0, Math.sin(angle));
				face(level, joint, side);
				dot(level, joint.add(-0.8 * side.z, 0.2, 0.8 * side.x), ParticleTypes.END_ROD);
			}
		}
	}

	public static void lion(Level level, LivingEntity artist, int tick) {
		if (tick % 2 != 0) {
			return;
		}
		Vec3 direction = forward(artist);
		Vec3 side = new Vec3(direction.z, 0, -direction.x);
		double jump = Math.abs(Math.sin(tick * Math.PI / 18));
		Vec3 head = artist.position().add(direction.scale(1.8)).add(side.scale(0.5 * Math.sin(tick * 0.21)))
				.add(0, 1 + 1.25 * jump, 0);
		for (int tuft = 0; tuft < 20; tuft++) {
			double angle = tuft * Math.PI / 10 + tick * 0.04;
			double radius = tuft % 2 == 0 ? 0.6 : 0.5;
			Vec3 point = head.add(side.scale(radius * Math.cos(angle))).add(0, radius * Math.sin(angle), 0);
			dot(level, point, tuft % 2 == 0 ? GOLD : RED);
		}
		face(level, head, side);
		for (int tooth = -2; tooth <= 2; tooth++) {
			dot(level, head.add(side.scale(tooth * 0.12)).add(0, -0.15 - 0.18 * jump, 0), GOLD);
		}
	}

	private static void face(Level level, Vec3 head, Vec3 side) {
		for (int sign = -1; sign <= 1; sign += 2) {
			Vec3 eye = head.add(side.scale(0.2 * sign)).add(0, 0.1, 0);
			dot(level, eye, ParticleTypes.END_ROD);
			dot(level, eye.add(side.scale(0.15 * sign)).add(0, 0.28, 0), GOLD);
		}
		dot(level, head, RED);
	}

	private static Vec3 forward(LivingEntity artist) {
		double yaw = Math.toRadians(artist.getYRot());
		return new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
	}

	private static void dot(Level level, Vec3 point, ParticleOptions particle) {
		level.addParticle(particle, point.x, point.y, point.z, 0, 0, 0);
	}
}
