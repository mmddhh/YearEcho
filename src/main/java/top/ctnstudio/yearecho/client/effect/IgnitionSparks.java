package top.ctnstudio.yearecho.client.effect;

import top.ctnstudio.yearecho.client.decoration.BigRedModel;
import top.ctnstudio.yearecho.common.entity.firecracker.BigRedFirecracker;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.mesdag.particlestorm.particle.MolangParticleEngine;
import org.mesdag.particlestorm.particle.ParticleEmitter;
import top.ctnstudio.yearecho.common.entity.firework.FirecrackerChainEntity;
import top.ctnstudio.yearecho.common.entity.firework.FireworkCarrierEntity;
import top.ctnstudio.yearecho.common.entity.firework.FireworkTubeEntity;
import top.ctnstudio.yearecho.common.entity.firework.TwoStageFirecrackerEntity;
import top.ctnstudio.yearecho.common.entity.projectile.firecracker.ThrownFirecracker;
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
		if (!entity.level().isClientSide()) {
			return;
		}
		boolean particles = (entity.tickCount + entity.getId()) % 2 == 0;
		if (entity instanceof BigRedFirecracker red) {
			for (int i = 0; i < red.size(); i++) {
				if (red.section(i).burning()) {
					var spark = BigRedModel.spark(red, i);
					FuseSound.sustain(red.section(i), spark, false);
					if (particles) { emit(entity.level(), spark); }
				}
			}
			return;
		}
		Vec3 tip;
		if (entity instanceof ThrownFirecracker cracker && cracker.isLit() && !cracker.shouldHideFuse()) {
			String model = cracker.isLarge() ? "firecracker_large" : "firecracker_normal";
			Vec3 local = FireworkLocators.fuseTip(model, cracker.fuseRemainingRatio(1));
			tip = EntityContactBoxes.localToWorldPosition(cracker, local, 1.0F);
		} else {
			if (entity instanceof FireworkCarrierEntity carrier && carrier.isIgnited() && !carrier.shouldHideFuse()) {
				if (carrier instanceof TwoStageFirecrackerEntity twoStage) {
					tip = twoStage.fuseTipWorldPosition(1.0F);
				} else {
					String model = "firework_tube_large";
					if (carrier instanceof FireworkTubeEntity firework) {
						model = firework.isRocket() ? "firework_rocket"
								: firework.isLongTube() ? "firework_tube_long" : "firework_tube_normal";
					}
					Vec3 local = FireworkLocators.fuseTip(model, carrier.fuseRemainingRatio(1));
					tip = EntityContactBoxes.localToWorldPosition(carrier, local, 1.0F);
				}
			} else {
			if (entity instanceof FirecrackerChainEntity chain && chain.isBurning() && chain.getPoppedCount() == 0) {
					tip = chain.sparkPosition();
				} else {
					return;
				}
		}
		}
		FuseSound.sustain(entity, tip, false);
		if (particles) { emit(entity.level(), tip); }
	}
}
