package top.ctnstudio.yearecho.client.effect.firecracker;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.mesdag.particlestorm.particle.MolangParticleEngine;
import org.mesdag.particlestorm.particle.ParticleEmitter;
import top.ctnstudio.yearecho.client.effect.FuseSound;
import top.ctnstudio.yearecho.client.effect.IgnitionSparks;
import top.ctnstudio.yearecho.client.effect.firework.FireworkEffects;
import top.ctnstudio.yearecho.common.item.firecracker.SparklerItem;
import top.ctnstudio.yearecho.common.resource.ModParticleEffects;
import top.ctnstudio.yearecho.network.clientbound.FirecrackerBurstPayload.Style;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import top.ctnstudio.yearecho.registry.YearEchoSounds;

public class FirecrackerEffects {

	public static void burst(Level level, Vec3 pos) {
		burst(level, pos, Style.STANDARD);
	}

	public static void burst(Level level, Vec3 pos, Style style) {
		if (!level.isClientSide()) {
			return;
		}
		Style resolved = style == null ? Style.STANDARD : style;
		if (resolved.isPriming()) {
			var fragments = resolved == Style.PRIME ? ModParticleEffects.FIRECRACKER_SNAP_FRAGMENTS : ModParticleEffects.FIRECRACKER_BURST;
			MolangParticleEngine.INSTANCE.addEmitter(new ParticleEmitter(level, pos, fragments));
			return;
		}
		if (resolved != Style.LAUNCH && resolved != Style.TUBE_LAUNCH) {
			int scraps = switch (resolved) {
				case STANDARD, WATER, INSTANT, LARGE, FIREWORK -> 20;
				case MATCH -> 6;
				case STRING_POP -> 10;
				case STRING_FINALE -> 24;
				default -> 0;
			};
			PaperDebris.burst(level, pos, scraps, resolved.blast());
		}
		switch (resolved) {
			case MATCH -> burstMatch(level, pos);
			case SNAP -> burstSnap(level, pos);
			case STRING_POP -> burstString(level, pos, false);
			case STRING_FINALE -> burstString(level, pos, true);
			case TUBE_LAUNCH ->
					MolangParticleEngine.INSTANCE.addEmitter(new ParticleEmitter(level, pos, ModParticleEffects.FIREWORK_LAUNCH_SPARK));
			case LAUNCH -> FireworkEffects.launchSmoke(level, pos);
			case STANDARD, WATER, INSTANT, LARGE, FIREWORK -> {
				boolean large = resolved == Style.LARGE;
				boolean water = level.getFluidState(BlockPos.containing(pos)).is(FluidTags.WATER);
				if (resolved == Style.FIREWORK) {
					level.playLocalSound(pos.x, pos.y, pos.z, YearEchoSounds.FIREWORK_BURST.get(),
							SoundSource.AMBIENT, 1.0F, water ? 0.8F : 1, true);
				} else {
					var sound = large ? YearEchoSounds.FIRECRACKER_LARGE_BLAST : YearEchoSounds.FIRECRACKER_POP;
					float pitch = large
							? (water ? 0.85F : 0.94F + level.random.nextFloat() * 0.10F)
							: (water ? 0.9F : 0.97F + level.random.nextFloat() * 0.14F);
					level.playLocalSound(pos.x, pos.y, pos.z, sound.get(), SoundSource.BLOCKS,
							large ? 1.0F : 0.92F, pitch, false);
				}
				if (water) {
					burstWater(level, pos, large);
				} else {
					burstStandard(level, pos, resolved == Style.INSTANT, large);
				}
			}
		}
	}

	public static void rocketBurst(Level level, Vec3 pos) {
		flash(level, pos);
		PaperDebris.rocketBurst(level, pos);
	}

	private static void emit(Level level, Vec3 pos, ResourceLocation effect, boolean large) {
		ParticleEmitter emitter = new ParticleEmitter(level, pos, effect);
		if (large) {
			emitter.getVars().setValue("variable.yearecho_large", instance -> 1.0F);
		}
		MolangParticleEngine.INSTANCE.addEmitter(emitter);
	}

	private static void burstStandard(Level level, Vec3 pos, boolean instant, boolean large) {
		emit(level, pos.add(0, 0.08, 0), ModParticleEffects.COMMON_FLASH, large);
		var fragments = instant ? ModParticleEffects.FIRECRACKER_SNAP_FRAGMENTS : ModParticleEffects.FIRECRACKER_BURST;
		emit(level, pos, fragments, large);
		emit(level, pos, ModParticleEffects.FIRECRACKER_SPARK, large);
		scatter(level, pos, ParticleTypes.SMOKE, large ? 12 : 7, large ? 0.22 : 0.14, large ? 0.08 : 0.05, 0.04);
	}

	private static void burstWater(Level level, Vec3 pos, boolean large) {
		emit(level, pos.add(0, 0.1, 0), ModParticleEffects.COMMON_FLASH, large);
		emit(level, pos, ModParticleEffects.WATER_FIRECRACKER_BURST, large);
		level.playLocalSound(pos.x, pos.y, pos.z, SoundEvents.GENERIC_SPLASH,
				SoundSource.BLOCKS, large ? 1.45F : 1.1F, large ? 1.0F : 1.15F, false);
		double spread = large ? 0.52 : 0.35;
		scatter(level, pos.add(0, 0.15, 0), ParticleTypes.SPLASH, large ? 33 : 22, spread, 0.18, 0.24);
		scatter(level, pos, ParticleTypes.BUBBLE, large ? 24 : 16, spread, 0.12, 0.12);
		scatter(level, pos.add(0, 0.1, 0), ParticleTypes.CLOUD, large ? 9 : 6, 0.2, 0.06, 0.08);
	}

	private static void burstMatch(Level level, Vec3 pos) {
		level.playLocalSound(pos.x, pos.y, pos.z, YearEchoSounds.FIRECRACKER_SNAP.get(),
				SoundSource.BLOCKS, 0.96F, 1.24F, false);
		flash(level, pos.add(0.0, 0.06, 0.0));
		MolangParticleEngine.INSTANCE.addEmitter(new ParticleEmitter(level, pos, ModParticleEffects.FIRECRACKER_MATCH_BURST));
		MolangParticleEngine.INSTANCE.addEmitter(new ParticleEmitter(level, pos, ModParticleEffects.FIRECRACKER_SNAP_FRAGMENTS));
		scatter(level, pos, ParticleTypes.CRIT, 8, 0.12, 0.14, 0.08);
		scatter(level, pos, ParticleTypes.SMOKE, 5, 0.10, 0.04, 0.04);
	}

	private static void burstSnap(Level level, Vec3 pos) {
		level.playLocalSound(pos.x, pos.y, pos.z, YearEchoSounds.FIRECRACKER_SNAP.get(),
				SoundSource.NEUTRAL, 0.95F, 1.12F, false);
		flash(level, pos);
		MolangParticleEngine.INSTANCE.addEmitter(new ParticleEmitter(level, pos, ModParticleEffects.FIRECRACKER_SNAP_BURST));
		MolangParticleEngine.INSTANCE.addEmitter(new ParticleEmitter(level, pos, ModParticleEffects.FIRECRACKER_SNAP_FRAGMENTS));
		scatter(level, pos, ParticleTypes.CRIT, 5, 0.08, 0.10, 0.06);
		scatter(level, pos, ParticleTypes.WHITE_SMOKE, 4, 0.08, 0.03, 0.03);
	}

	private static void burstString(Level level, Vec3 pos, boolean finale) {
		RandomSource random = level.getRandom();
		level.playLocalSound(pos.x, pos.y, pos.z, YearEchoSounds.FIRECRACKER_STRING_POP.get(),
				SoundSource.BLOCKS, finale ? 0.82F : 0.88F,
				finale ? 0.94F : 0.94F + random.nextFloat() * 0.16F, false);
		if (finale) {
			level.playLocalSound(pos.x, pos.y, pos.z, YearEchoSounds.FIRECRACKER_LARGE_BLAST.get(),
					SoundSource.BLOCKS, 1.0F, 0.91F, false);
			flash(level, pos.add(0.0, 0.12, 0.0));
		} else {
			if (random.nextFloat() < 0.65F) {
				flash(level, pos.add(0.0, 0.08, 0.0));
			}
		}
		MolangParticleEngine.INSTANCE.addEmitter(new ParticleEmitter(level, pos, ModParticleEffects.FIRECRACKER_SPARK));
		MolangParticleEngine.INSTANCE.addEmitter(new ParticleEmitter(level, pos, ModParticleEffects.FIRECRACKER_CHAIN_BURST));
		scatter(level, pos, ParticleTypes.SMOKE, finale ? 12 : 6, 0.18, 0.06, 0.06);
		if (finale) {
			scatter(level, pos.add(0.0, 0.15, 0.0), ParticleTypes.CAMPFIRE_COSY_SMOKE, 4, 0.15, 0.02, 0.05);
		}
	}

	private static void flash(Level level, Vec3 position) {
		MolangParticleEngine.INSTANCE.addEmitter(new ParticleEmitter(level, position, ModParticleEffects.COMMON_FLASH));
	}

	private static void scatter(Level level, Vec3 pos, ParticleOptions particle, int count,
	                            double spread, double speed, double upward) {
		RandomSource random = level.getRandom();
		for (int index = 0; index < count; index++) {
			double dx = (random.nextDouble() - 0.5) * 2.0;
			double dy = random.nextDouble();
			double dz = (random.nextDouble() - 0.5) * 2.0;
			level.addParticle(particle,
					pos.x + dx * spread, pos.y + dy * spread, pos.z + dz * spread,
					dx * speed, upward + dy * speed, dz * speed);
		}
	}

	public static void tickSparks(Entity entity) {
		Level level = entity.level();
		if (!level.isClientSide()) {
			return;
		}
		if (entity instanceof ItemEntity drop) {
			if (SparklerItem.isLit(drop.getItem())) {
				FuseSound.sustain(drop, drop.position(), true);
				if (entity.tickCount % 2 == 0) { IgnitionSparks.emitSparkler(level, drop.position().add(0, 0.20, 0)); }
			} else {
				if (lit(drop.getItem())) {
					FuseSound.sustain(drop, drop.position(), false);
					if (entity.tickCount % 2 == 0) { IgnitionSparks.emit(level, drop.position().add(0, 0.20, 0)); }
				}
			}
		} else {
			if (entity instanceof Player player && !player.isSpectator()) {
				if (SparklerItem.isLit(player.getMainHandItem()) || SparklerItem.isLit(player.getOffhandItem())) {
					FuseSound.sustain(player, player.position(), true);
				}
				boolean mainLit = lit(player.getMainHandItem());
				boolean offLit = lit(player.getOffhandItem());
				if (!mainLit && !offLit) {
					return;
				}
				FuseSound.sustain(player, player.position(), false);
				// 第一人称引线粒子由 SparklerHand 在手部渲染阶段提交。
				// 如果这里再交给世界粒子引擎，火星会被第一人称手臂和物品遮挡，
				// 还会和手部局部空间中的粒子重复显示。
			}
		}
	}

	private static boolean lit(ItemStack stack) {
		return stack.has(YearEchoDataComponents.FUSE.get()) && !(stack.getItem() instanceof SparklerItem);
	}
}
