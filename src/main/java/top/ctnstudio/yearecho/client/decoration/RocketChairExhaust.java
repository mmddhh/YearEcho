package top.ctnstudio.yearecho.client.decoration;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.SimpleAnimatedParticle;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import top.ctnstudio.yearecho.client.render.entity.RocketChairRenderer;
import top.ctnstudio.yearecho.common.entity.firework.RocketChairEntity;
import top.ctnstudio.yearecho.common.resource.ModGeoResources;

public final class RocketChairExhaust {
	private static final Vector3f[] NOZZLES = new Vector3f[3];

	public static void reload(ResourceManager resources) {
		var geo = FixtureMesh.geometry(resources, ModGeoResources.model("rocket_chair"));
		var seat = FixtureMesh.locator(geo, "chair", "seat");
		for (var entry : geo.getAsJsonArray("bones")) {
			var bone = entry.getAsJsonObject();
			String name = bone.get("name").getAsString();
			if (!name.startsWith("rocket_")) continue;
			String side = name.substring(7);
			var point = FixtureMesh.locator(geo, name, "nozzle_" + side);
			var pivot = FixtureMesh.pivot(geo, name);
			var angle = FixtureMesh.vector(bone, "rotation").mul(Mth.DEG_TO_RAD);
			var rotation = new Quaternionf().rotationZYX(angle.z, angle.y, angle.x);
			// Convert the Bedrock back axis to Minecraft forward after applying the bone pivot.
			NOZZLES[side.equals("left") ? 0 : side.equals("right") ? 2 : 1] =
					point.sub(pivot).rotate(rotation).add(pivot).sub(seat).mul(1, 1, -1);
		}
	}

	public static void tick(RocketChairEntity chair) {
		var level = chair.level();
		if (!level.isClientSide || Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(chair.position()) > 16384) return;
		int mode = chair.mode();
		boolean steam = chair.isInWater() && chair.heat() > 0;
		if (mode == RocketChairEntity.IDLE && !steam) return;
		var orientation = RocketChairRenderer.rotation(chair, 1);
		var seat = chair.position().add(0, RocketChairEntity.SEAT, 0);
		boolean hot = chair.heat() > 50;
		boolean alarm = chair.heat() >= 80;
		boolean charging = mode == RocketChairEntity.CHARGE;
		boolean fast = mode == RocketChairEntity.ROCKET || mode == RocketChairEntity.OVERHEAT_SPIN;
		boolean skim = chair.skimming();
		var random = level.random;
		float turn = Mth.clamp(chair.bank(1) / 18, -1, 1);
		Vec3 trail = new Vec3(orientation.transform(new Vector3f(0, -0.35F, -1)));
		for (int i = 0; i < 3; i++) {
			var tip = seat.add(new Vec3(orientation.transform(new Vector3f(NOZZLES[i]))));
			boolean cough = chair.fuel() <= 10 && random.nextFloat() < 0.15 + (10 - chair.fuel()) * 0.06;
			if (steam || skim || charging) {
				for (int j = 0; j < (steam ? 6 : 2); j++) {
					double dx = random.nextGaussian() * 0.09, dz = random.nextGaussian() * 0.09;
					level.addParticle(ParticleTypes.CLOUD, tip.x, tip.y, tip.z, dx, 0.08, dz);
					if (skim) level.addParticle(ParticleTypes.SPLASH, tip.x, chair.getY() - 0.25, tip.z, dx, 0.25, dz);
				}
			}
			if (steam) continue;
			if (cough || alarm || mode == RocketChairEntity.OVERHEAT_FALL) {
				level.addParticle(ParticleTypes.LARGE_SMOKE, tip.x, tip.y, tip.z, 0, 0.04, 0);
				if (cough || mode == RocketChairEntity.OVERHEAT_FALL) continue;
			}
			float bias = (1 - i) * turn;
			float count = (fast ? 8 : mode == RocketChairEntity.CRUISE && i != 1 ? 1 : 3) * (1 + bias * (bias > 0 ? 0.4F : 0.3F));
			for (int j = 0; j < (int) (count + random.nextFloat()); j++) {
				var pos = tip.add(trail.scale(charging ? 0 : random.nextFloat() * (fast ? 1.6 : 0.32)));
				var velocity = trail.scale(fast ? 0.4 : 0.12).offsetRandom(random, alarm ? 0.45F : 0.13F);
				if (j == 0 && !charging) {
					level.addParticle(hot ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME, pos.x, pos.y, pos.z, velocity.x, velocity.y, velocity.z);
				}
				var particle = Minecraft.getInstance().particleEngine.createParticle(ParticleTypes.FIREWORK, pos.x, pos.y, pos.z, velocity.x, velocity.y, velocity.z);
				if (particle instanceof SimpleAnimatedParticle star) {
					star.setColor(chair.color() >= 0 ? chair.color() : hot && j % 2 == 0 ? 0xfffaff : 0xffba35);
					star.setLifetime(fast ? 10 : 5);
				}
			}
		}
		if (fast && chair.tickCount % 8 == 0) {
			for (int i = 0; i < 24; i++) {
				float a = i * Mth.TWO_PI / 24;
				var radial = new Vec3(orientation.transform(new Vector3f(Mth.cos(a), Mth.sin(a), 0)));
				var point = seat.add(radial.scale(0.8)).add(trail);
				level.addParticle(ParticleTypes.CLOUD, point.x, point.y, point.z, radial.x * 0.22, radial.y * 0.22, radial.z * 0.22);
			}
		}
		if (hot && chair.tickCount % (alarm ? 5 : 16) == 0) {
			var sound = mode == RocketChairEntity.OVERHEAT_SPIN ? SoundEvents.FIREWORK_ROCKET_LAUNCH
					: alarm ? SoundEvents.FIRE_EXTINGUISH : SoundEvents.ELYTRA_FLYING;
			level.playLocalSound(chair.getX(), chair.getY(), chair.getZ(), sound, SoundSource.NEUTRAL, alarm ? 0.55F : 0.22F, alarm ? 1.8F : 1, false);
		}
	}
}
