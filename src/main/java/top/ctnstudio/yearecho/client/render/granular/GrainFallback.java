package top.ctnstudio.yearecho.client.render.granular;

import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import top.ctnstudio.yearecho.client.render.entity.GranularRenderer;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainClear;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainTool;
import top.ctnstudio.yearecho.common.gameplay.granular.RegionLedger;
import top.ctnstudio.yearecho.registry.YearEchoBlocks;

import java.util.ArrayList;
import java.util.List;

/**
 * 图形后端无法运行计算着色器时，使用低密度的独立颗粒模拟。
 */
class GrainFallback {
	private final List<Particle> particles = new ArrayList<>();
	private final Long2ObjectOpenHashMap<Particle> nearby = new Long2ObjectOpenHashMap<>();
	private final List<GrainEnvironment.Box> blasts = new ArrayList<>();
	private long lastTick = -1;

	void blast(GrainEnvironment.Box impulse) {
		if (blasts.size() < 64) {
			blasts.add(impulse);
		}
	}

	void clear(int mask, ToolScene tools) {
		particles.removeIf(p -> !p.hidden() && GrainClear.matches(mask, p.state) && !tools.contains(p.position));
		nearby.clear();
	}

	void restore(GrainWorld.Spawn source, ClientLevel level, int vessel) {
		if (particles.size() >= 2304) {
			return;
		}
		var p = new Particle(source, level);
		p.position = p.previous = source.origin();
		p.velocity = source.velocity();
		p.stored = vessel;
		particles.add(p);
	}

	private void settle(Particle grain, ClientLevel level) {
		if (grain.hidden()) {
			return;
		}
		int x = Mth.floor(grain.position.x * 10);
		int y = Mth.floor(grain.position.y * 10);
		int z = Mth.floor(grain.position.z * 10);
		Vec3 movement = Vec3.ZERO;
		int hits = 0;
		for (var cell : BlockPos.betweenClosed(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1)) {
			for (Particle other = nearby.get(cell.asLong()); other != null; other = other.next) {
				Vec3 delta = grain.position.subtract(other.position);
				double length = delta.length();
				if (grain.snow && other.snow && length < .098 && grain.support == null && other.support == null) {
					Vec3 drift = grain.velocity.subtract(other.velocity);
					if (drift.lengthSqr() < .003 && drift.dot(delta) > 0) {
						grain.velocity = grain.velocity.subtract(drift.scale(.28));
						other.velocity = other.velocity.add(drift.scale(.28));
					}
				}
				if (length > .084 || length < 1e-6 || grain.support != null) {
					continue;
				}
				movement = movement.add(delta.scale((.084 - length) / length));
				hits++;
			}
		}
		if (hits > 0) {
			Vec3 correction = movement.scale(1. / hits);
			var bounds = new AABB(grain.position, grain.position).inflate(.04);
			grain.position = grain.position.add(Entity.collideBoundingBox(null, correction, bounds, level, List.of()));
			if (correction.y > 0) {
				Vec3 normal = correction.normalize();
				double approach = Math.min(0, grain.velocity.dot(normal));
				grain.velocity = grain.velocity.subtract(normal.scale(approach));
			}
		}
		grain.next = nearby.put(BlockPos.asLong(x, y, z), grain);
	}

	void observe(GrainArchive.Capture capture) {
		for (var p : particles) {
			if (!p.hidden() && p.scale(0) >= 1) {
				capture.sample(p.position.x, p.position.y, p.position.z, p.state, p.weight, (int) Math.clamp(p.expires - capture.time, 1, RegionLedger.LIFETIME), p.face(), false);
			}
		}
	}

	void render(ClientLevel level, GrainWorld world, Vec3 eye, PoseStack poses, MultiBufferSource buffers, float partial, Matrix4f view) {
		for (var spawn : world.pending()) {
			for (int i = 0; i < spawn.count() && particles.size() < 2304; i += 4) {
				var p = new Particle(spawn, level);
				p.weight = Math.min(4, spawn.count() - i);
				if (spawn.impact()) {
					Vec3 normal = spawn.velocity().normalize();
					Vec3 jitter = Vec3.ZERO.offsetRandom(level.random, .24f);
					p.position = p.previous = spawn.origin().add(jitter.subtract(normal.scale(normal.dot(jitter))));
					p.velocity = spawn.velocity();
				} else {
					if (spawn.restored()) {
						p.position = p.previous = spawn.origin().offsetRandom(level.random, .11f);
						p.velocity = Vec3.ZERO;
					}
				}
				particles.add(p);
			}
		}
		world.pending().clear();
		int excess = particles.size() - 2048;
		for (var particle : particles) {
			if (excess <= 0) {
				break;
			}
			if (particle.hidden() || world.tools.contains(particle.position)) {
				continue;
			}
			particle.retire();
			excess--;
		}
		if (!world.tools.changes.isEmpty()) {
			for (var p : particles) {
				p.transfer();
			}
		}
		if (lastTick != level.getGameTime()) {
			lastTick = level.getGameTime();
			particles.removeIf(p -> p.tick(level, world.tools, blasts));
			blasts.clear();
			nearby.clear();
			for (var particle : particles) {
				settle(particle, level);
			}
		}
		if (world.tools.hasDustpans()) {
			particles.removeIf(p -> !p.hidden() && world.tools.inDustpan(p.position));
		}
		for (var p : particles) {
			if (p.hidden() || p.position.distanceToSqr(eye) > 48 * 48) {
				continue;
			}
			Vec3 at = p.previous.lerp(p.position, partial).subtract(eye);
			if (!view.testSphere((float) at.x, (float) at.y, (float) at.z, .09f)) {
				continue;
			}
			poses.pushPose();
			poses.translate(at.x, at.y, at.z);
			poses.mulPose(p.rotation);
			int light = LevelRenderer.getLightColor(level, BlockPos.containing(p.position));
			GranularRenderer.grain(p.state, poses, buffers, light, 1.35f * p.scale(partial));
			poses.popPose();
		}
	}

	private static class Particle extends ToolParticle {
		final BlockState state;
		final boolean snow;
		final Quaternionf rotation;
		Vec3 support;
		int weight = 1;
		long expires;
		Particle next;

		Particle(GrainWorld.Spawn source, ClientLevel level) {
			expires = source.expires() > 0 ? source.expires() : level.getGameTime() + RegionLedger.LIFETIME;
			state = source.material();
			snow = GrainTool.isSnow(state);
			position = previous = source.origin().offsetRandom(level.random, snow ? .18f : .24f);
			velocity = source.velocity().offsetRandom(level.random, snow ? .024f : .07f);
			rotation = new Quaternionf().rotationXYZ(level.random.nextFloat(), level.random.nextFloat(), level.random.nextFloat());
		}

		int face() {
			if (support == null) {
				return 0;
			}
			if (support.x != 0) {
				return support.x < 0 ? 1 : 2;
			}
			return support.z < 0 ? 3 : 4;
		}

		boolean tick(ClientLevel level, ToolScene tools, List<GrainEnvironment.Box> blasts) {
			if (expired() || position.y < level.getMinBuildHeight() - 3 || !hidden() && tools.inDustpan(position)) {
				return true;
			}
			if (hidden() || tools.contains(position)) {
				expires = level.getGameTime() + RegionLedger.LIFETIME;
			}
			if (hidden()) {
				return false;
			}
			if (expires - level.getGameTime() <= 10) {
				retire();
			}
			previous = position;
			BlockPos pos = BlockPos.containing(position);
			if (!level.hasChunkAt(pos)) {
				return false;
			}
			if (level.getBlockState(pos).is(YearEchoBlocks.TRASH_BIN.get())) {
				retire();
			}
			var fluid = level.getFluidState(pos);
			if (!fluid.isEmpty()) {
				if (snow || fluid.is(FluidTags.LAVA)) {
					retire();
				}
				velocity = velocity.scale(.72).add(fluid.getFlow(level, pos).scale(.025));
			}
			for (var blast : blasts) {
				Vec3 delta = position.subtract(blast.center());
				double falloff = 1 - delta.length() / blast.half().x;
				if (falloff <= 0) {
					continue;
				}
				support = null;
				double speed = blast.velocity().x * falloff * (fluid.isEmpty() ? 1 : .4);
				Vec3 direction = delta.normalize();
				if (resting && delta.y < 0) {
					direction = delta.multiply(1, 0, 1).scale(1 / Math.max(1.0 / 16, delta.horizontalDistance()));
				}
				velocity = velocity.add(direction.scale(speed)).add(0, speed * .6, 0);
			}
			var player = level.getNearestPlayer(position.x, position.y, position.z, 2, false);
			if (player != null && player.getBoundingBox().inflate(.05).contains(position)) {
				velocity = velocity.add(position.subtract(player.position()).multiply(1, 0, 1).normalize().scale(.12));
			}
			if (support != null) {
				contacts(.04);
				var probe = new AABB(position, position).inflate(.04).move(support);
				if (velocity.lengthSqr() < .0001 && level.getBlockCollisions(null, probe).iterator().hasNext()) {
					return false;
				}
				support = null;
			}
			if (!contacts(.04, true)) {
				velocity = velocity.scale(snow ? .93 : .985);
			}
			velocity = velocity.add(0, snow ? -.021 : -.04, 0);
			var box = new AABB(position, position).inflate(.04);
			Vec3 motion = Entity.collideBoundingBox(null, velocity, box, level, List.of());
			position = position.add(motion);
			resting = motion.y != velocity.y && velocity.y < 0;
			if (snow && (motion.x != velocity.x || motion.z != velocity.z) && velocity.horizontalDistanceSqr() > .0005) {
				support = motion.x != velocity.x ? new Vec3(Math.copySign(.004, velocity.x), 0, 0)
						: new Vec3(0, 0, Math.copySign(.004, velocity.z));
				velocity = Vec3.ZERO;
				return false;
			}
			velocity = new Vec3(motion.x == velocity.x ? motion.x : 0, resting ? 0 : motion.y, motion.z == velocity.z ? motion.z : 0);
			if (resting) {
				velocity = velocity.scale(.68);
			} else {
				rotation.rotateX((float) motion.z).rotateZ((float) -motion.x);
			}
			contacts(.04);
			return false;
		}
	}
}
