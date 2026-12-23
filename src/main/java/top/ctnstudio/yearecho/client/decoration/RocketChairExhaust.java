package top.ctnstudio.yearecho.client.decoration;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.SimpleAnimatedParticle;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import top.ctnstudio.yearecho.client.effect.CrossfadeLoopSound.Layer;
import top.ctnstudio.yearecho.client.render.entity.RocketChairRenderer;
import top.ctnstudio.yearecho.common.entity.firework.RocketChairEngine;
import top.ctnstudio.yearecho.common.entity.firework.RocketChairEntity;
import top.ctnstudio.yearecho.common.resource.ModGeoResources;

public class RocketChairExhaust {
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
		if (!level.isClientSide || Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(chair.position()) > 16384) { return; }
		int mode = chair.mode();
		boolean steam = chair.isInWater() && (chair.heat() > 0 || chair.running() || mode == RocketChairEntity.CHARGE);
		if (mode == RocketChairEntity.IDLE && !steam) { return; }
		var orientation = RocketChairRenderer.rotation(chair, 1);
		var seat = chair.position().add(0, RocketChairEntity.SEAT, 0);
		boolean hot = chair.heat() > 50;
		boolean alarm = chair.heat() >= 75;
		boolean charging = mode == RocketChairEntity.CHARGE;
		boolean fast = chair.heat() > RocketChairEngine.CRUISE_HEAT || mode == RocketChairEntity.OVERHEAT_SPIN;
		boolean skim = chair.skimming();
		var random = level.random;
		float turn = Mth.clamp(chair.bank(1) / 10F, -1, 1);
		Vec3 trail = new Vec3(orientation.transform(new Vector3f(0, -1, 0)));
		Vec3 last = chair.getPosition(0).add(0, RocketChairEntity.SEAT, 0);
		int steps = Mth.clamp(Mth.ceil(last.distanceTo(seat) / 0.36), 1, 28);
		var previous = RocketChairRenderer.rotation(chair, 0);
		for (int i = 0; i < 3; i++) {
			var tip = seat.add(new Vec3(orientation.transform(new Vector3f(NOZZLES[i]))));
			if (!steam && (chair.running() || mode == RocketChairEntity.OVERHEAT_SPIN)) {
				var start = last.add(new Vec3(previous.transform(new Vector3f(NOZZLES[i]))));
				for (int sample = 1; sample <= steps; sample++) {
					var point = start.lerp(tip, (double) sample / steps);
					var jet = trail.scale(fast ? 0.52 : 0.28).offsetRandom(random, 0.09F);
					level.addParticle(hot ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME, point.x, point.y, point.z, jet.x, jet.y, jet.z);
					var smoke = point.add(trail.scale(0.55 + random.nextDouble())).offsetRandom(random, 0.32F);
					level.addParticle(sample == steps ? ParticleTypes.CAMPFIRE_COSY_SMOKE : ParticleTypes.LARGE_SMOKE,
							smoke.x, smoke.y, smoke.z, jet.x * 0.35, jet.y * 0.35, jet.z * 0.35);
					if (fast && sample % 2 == 0) {
						var spark = jet.offsetRandom(random, 0.65F);
						level.addParticle(ParticleTypes.FIREWORK, point.x, point.y, point.z, spark.x, spark.y, spark.z);
					}
				}
			}
			boolean cough = chair.fuel() <= 10 && random.nextFloat() < 0.15 + (10 - chair.fuel()) * 0.06;
			if (steam || skim || charging) {
				for (int j = 0; j < (steam ? 12 : skim ? 6 : 2); j++) {
					double dx = random.nextGaussian() * 0.09, dz = random.nextGaussian() * 0.09;
					level.addParticle(ParticleTypes.CLOUD, tip.x, tip.y, tip.z, dx, 0.08, dz);
					if (skim || steam) { level.addParticle(ParticleTypes.SPLASH, tip.x, chair.getY() - 0.25, tip.z, dx, 0.25, dz); }
				}
			}
			if (steam) { continue; }
			if (cough || alarm || mode == RocketChairEntity.OVERHEAT_FALL) {
				level.addParticle(ParticleTypes.LARGE_SMOKE, tip.x, tip.y, tip.z, 0, 0.04, 0);
				if (cough || mode == RocketChairEntity.OVERHEAT_FALL) { continue; }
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
		if ((charging || chair.running()) && !skim && !steam && chair.tickCount % 2 == 0) {
			emitSurfaceDust(chair, seat, trail);
		}
		if (!steam && fast && chair.tickCount % 8 == 0) {
			for (int i = 0; i < 24; i++) {
				float a = i * Mth.TWO_PI / 24;
				var radial = new Vec3(orientation.transform(new Vector3f(Mth.cos(a), 0, Mth.sin(a))));
				var point = seat.add(radial.scale(0.8)).add(trail);
				level.addParticle(ParticleTypes.CLOUD, point.x, point.y, point.z, radial.x * 0.22, radial.y * 0.22, radial.z * 0.22);
			}
		}
		if (chair.running() || mode == RocketChairEntity.OVERHEAT_SPIN && chair.fuel() > 0) {
			float power = Math.min(1, chair.fuel() / 10) * (1 + chair.boost()) / 5F;
			float heat = chair.heat() / 100;
			Layer.THRUST.sustain(chair, seat, Math.min(1.0F, 0.85F + 0.15F * power + 0.12F * heat),
					0.95F + 0.45F * power + 0.22F * heat);
			if (alarm) {
				Layer.OVERHEAT.sustain(chair, seat, 0.45F + (heat - 0.75F) * 2, 1 + (heat - 0.75F) * 1.6F);
			}
		}
	}

	private static void emitSurfaceDust(RocketChairEntity chair, Vec3 seat, Vec3 trail) {
		var level = chair.level();
		var random = level.random;
		var hit = level.clip(new ClipContext(seat, seat.add(trail.scale(3.5)),
				ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, chair));
		if (hit.getType() == HitResult.Type.BLOCK) {
			var dust = new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(hit.getBlockPos()));
			boolean snow = level.getBiome(hit.getBlockPos()).value().coldEnoughToSnow(hit.getBlockPos());
			var normal = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
			var tangent = normal.y == 0 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
			var bitangent = normal.cross(tangent);
			for (int i = 0; i < 32; i++) {
				float angle = (i + random.nextFloat()) * Mth.TWO_PI / 32;
				var radial = tangent.scale(Mth.cos(angle)).add(bitangent.scale(Mth.sin(angle)));
				var point = hit.getLocation().add(radial.scale(0.8)).add(normal.scale(0.08));
				var velocity = radial.scale(0.35).add(normal.scale(0.12));
				level.addParticle(i % 5 == 0 ? ParticleTypes.FLAME : snow ? ParticleTypes.SNOWFLAKE : dust,
						point.x, point.y, point.z, velocity.x, velocity.y, velocity.z);
			}
		}
	}
}
