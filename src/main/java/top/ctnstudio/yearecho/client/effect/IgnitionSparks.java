package top.ctnstudio.yearecho.client.effect;

import top.ctnstudio.yearecho.client.decoration.BigRedModel;
import top.ctnstudio.yearecho.world.entity.firecracker.BigRedFirecracker;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.mesdag.particlestorm.particle.MolangParticleEngine;
import org.mesdag.particlestorm.particle.ParticleEmitter;
import top.ctnstudio.yearecho.world.entity.firework.FirecrackerChainEntity;
import top.ctnstudio.yearecho.world.entity.firework.FireworkCarrierEntity;
import top.ctnstudio.yearecho.world.entity.firework.FireworkTubeEntity;
import top.ctnstudio.yearecho.world.entity.firework.TwoStageFirecrackerEntity;
import top.ctnstudio.yearecho.world.entity.projectile.firecracker.ThrownFirecracker;
import top.ctnstudio.yearecho.common.resource.FireworkLocators;
import top.ctnstudio.yearecho.common.resource.ModParticleEffects;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;

public class IgnitionSparks {
	public static void emit(Level level, Vec3 position) {
		if (!level.isClientSide()) {
			return;
		}
		MolangParticleEngine.INSTANCE.addEmitter(new ParticleEmitter(level, position, ModParticleEffects.IGNITION_SPARK));
	}

	public static void emitSparkler(Level level, Vec3 position) {
		if (!level.isClientSide()) {
			return;
		}
		ParticleEmitter emitter = new ParticleEmitter(level, position, ModParticleEffects.IGNITION_SPARK);
		emitter.getVars().setValue("variable.yearecho_size_reduction", instance -> 0.5F);
		MolangParticleEngine.INSTANCE.addEmitter(emitter);
	}

	public static void tick(Entity entity) {
		boolean particles = (entity.tickCount + entity.getId()) % 2 == 0;
		if (entity instanceof BigRedFirecracker red) {
			for (int i = 0; i < red.size(); i++) {
				var section = red.section(i);
				if (!section.burning()) continue;

				Vec3 spark = BigRedModel.spark(red, i);
				FuseSound.sustain(section, spark, false);
				if (particles) {
					emit(red.level(), spark);
				}
			}
			return;
		}

		Vec3 tip = burningTip(entity);
		if (tip == null) return;

		FuseSound.sustain(entity, tip, false);
		if (particles) {
			emit(entity.level(), tip);
		}
	}

	private static @Nullable Vec3 burningTip(Entity entity) {
		if (entity instanceof ThrownFirecracker cracker && cracker.isLit() && !cracker.shouldHideFuse()) {
			String model = cracker.isLarge() ? "firecracker_large" : "firecracker_normal";
			Vec3 local = FireworkLocators.fuseTip(model, cracker.fuseRemainingRatio(1));
			return EntityContactBoxes.localToWorldPosition(cracker, local, 1.0F);
		}
		if (entity instanceof FirecrackerChainEntity chain && chain.isBurning() && chain.getPoppedCount() == 0) {
			return chain.sparkPosition();
		}
		if (!(entity instanceof FireworkCarrierEntity carrier) || !carrier.isIgnited() || carrier.shouldHideFuse()) return null;
		if (carrier instanceof TwoStageFirecrackerEntity twoStage) return twoStage.fuseTipWorldPosition(1.0F);

		String model = "firework_tube_large";
		if (carrier instanceof FireworkTubeEntity tube) {
			model = tube.isRocket() ? "firework_rocket" : tube.isLongTube() ? "firework_tube_long" : "firework_tube_normal";
		}
		Vec3 local = FireworkLocators.fuseTip(model, carrier.fuseRemainingRatio(1));
		return EntityContactBoxes.localToWorldPosition(carrier, local, 1.0F);
	}
}
