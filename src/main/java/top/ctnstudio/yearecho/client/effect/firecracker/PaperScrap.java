package top.ctnstudio.yearecho.client.effect.firecracker;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import top.ctnstudio.yearecho.client.render.granular.ToolParticle;
import top.ctnstudio.yearecho.registry.YearEchoBlocks;

import java.util.List;

class PaperScrap extends ToolParticle {
	private static final int REST_LIFETIME = 60 * 20;
	private static final int[] REDS = {0xe72c1e, 0xc41b18, 0xd92418, 0xfb4932, 0xa71412};
	final int color;
	final double halfWidth, halfLength, lift;
	private final double flutter, phase;
	private final int checkOffset;
	double oldYaw, yaw, oldTilt, tilt;
	int light;
	private double spin;
	private int age;
	private int nextContact;
	private int expires = REST_LIFETIME;
	private float wetness;

	PaperScrap(Vec3 origin, RandomSource random, int light) {
		previous = position = origin;
		this.light = light;
		color = REDS[random.nextInt(REDS.length)];
		checkOffset = random.nextInt(5);
		halfWidth = 0.013 + random.nextDouble() * 0.017;
		halfLength = halfWidth * (1.2 + random.nextDouble() * 1.1);
		lift = 0.002 + random.nextDouble() * 0.003;
		flutter = 0.25 + random.nextDouble() * 0.25;
		phase = random.nextDouble() * Math.PI * 2;
		oldYaw = yaw = random.nextDouble() * Math.PI * 2;
		oldTilt = tilt = phase;
		velocity = new Vec3(Math.cos(phase), 0, Math.sin(phase)).scale(0.08 + random.nextDouble() * 0.31)
				.add(0, 0.09 + random.nextDouble() * 0.23, 0);
		spin = random.nextDouble() * 1.5 - 0.75;
	}

	static boolean touches(AABB bounds, Vec3 from, Vec3 to) {
		return bounds.contains(to) || bounds.contains(from) || bounds.clip(from, to).isPresent();
	}

	static int lightAt(Level level, BlockPos pos) {
		return LightTexture.pack(level.getBrightness(LightLayer.BLOCK, pos), level.getBrightness(LightLayer.SKY, pos));
	}

	int remaining() {
		return Math.max(1, expires - age);
	}

	void resumeLifetime() {
		expires = age + REST_LIFETIME;
	}

	void resume(int lifetime) {
		expires = age + lifetime;
		velocity = Vec3.ZERO;
		oldTilt = tilt = 0;
		spin = 0;
	}

	float bend() {
		return (float) ((resting ? .05 : .22 + .12 * Math.sin(phase + age * flutter)) * (1 - wetness));
	}

	void kick(Vec3 delta, double strength) {
		resting = false;
		strength *= 1 - .8 * wetness;
		velocity = velocity.add(delta.normalize().scale(strength)).add(0, strength * 0.8, 0);
		spin = Math.copySign(2.5 * strength, Math.sin(phase));
	}

	boolean contact(AABB bounds, Vec3 movement) {
		if (age < nextContact) {
			return false;
		}
		double speedSquared = movement.lengthSqr();
		if (speedSquared < 0.0001 && (resting || bounds.contains(previous))) {
			return false;
		}
		// 在实体的参考系内做扫掠检测，防止高速投射物一步跨过纸屑。
		if (!touches(bounds, previous.add(movement), position)) {
			return false;
		}
		Vec3 away = position.subtract(bounds.getCenter()).add(movement);
		velocity = velocity.scale(0.35);
		kick(new Vec3(away.x, 0, away.z), Math.min(0.22, 0.045 + Math.sqrt(speedSquared) * 0.35));
		nextContact = age + 5;
		return true;
	}

	float drawScale(float partial) {
		float t = Math.clamp((expires - age - partial) / 10f, 0, 1);
		return Math.min(scale(partial), t * t * (3 - 2 * t));
	}

	// 返回 true 表示客户端可以移除这片纸屑。
	boolean tick(Level level) {
		if (hidden()) {
			return false;
		}
		age++;
		if (expired() || age >= expires) {
			return true;
		}
		previous = position;
		oldYaw = yaw;
		oldTilt = tilt;
		boolean supported = contacts(.013);
		if (resting && (age + checkOffset) % 5 != 0) {
			return false;
		}
		BlockPos pos = BlockPos.containing(position);
		if (!level.hasChunkAt(pos)) {
			return true;
		}
		if (level.getBlockState(pos).is(BlockTags.FIRE) || level.getBlockState(pos).is(YearEchoBlocks.TRASH_BIN.get())) {
			retire();
		}
		light = lightAt(level, pos);
		var fluid = level.getFluidState(pos);
		if (fluid.is(FluidTags.WATER)) {
			wetness = 1;
			resting = false;
			velocity = velocity.lerp(fluid.getFlow(level, pos).scale(.12), .35).add(0, .017, 0);
		} else {
			if ((age + checkOffset) % 5 == 0) {
				wetness = Math.clamp(wetness + (level.isRainingAt(pos) ? .085f : -.015f), 0f, 1f);
			}
		}
		if (fluid.is(FluidTags.LAVA) && position.y < pos.getY() + fluid.getHeight(level, pos)) {
			retire();
		}
		AABB box = new AABB(position.x - halfWidth, position.y, position.z - halfWidth,
				position.x + halfWidth, position.y + 0.008, position.z + halfWidth);
		if (resting) {
			if (level.getBlockCollisions(null, box.move(0, -0.012, 0)).iterator().hasNext()) {
				return false;
			}
			resting = false;
		}
		if (supported) {
			velocity = velocity.add(0, -.018, 0);
		} else {
			fly();
		}
		Vec3 motion = Entity.collideBoundingBox(null, velocity, box, level, List.of());
		position = position.add(motion);
		if (motion.y != velocity.y && velocity.y < 0) {
			velocity = new Vec3(motion.x * (0.42 - wetness * .36), 0, motion.z * (0.42 - wetness * .36));
			spin = 0;
			tilt = Math.rint(tilt / Math.PI) * Math.PI;
			if (velocity.horizontalDistanceSqr() < 0.0001) {
				velocity = Vec3.ZERO;
				resting = true;
			}
		} else {
			velocity = new Vec3(motion.x == velocity.x ? motion.x : -velocity.x * 0.2,
					motion.y, motion.z == velocity.z ? motion.z : -velocity.z * 0.2);
		}
		// 先用地形裁剪位移，再处理容器碰撞，避免接触前的运动抵消碰撞冲量。
		contacts(.013);
		return false;
	}

	private void fly() {
		spin *= 0.93 - .16 * wetness;
		yaw += spin * 0.33;
		tilt += spin + 0.22 * Math.sin(age * flutter + phase);
		Vec3 normal = new Vec3(-Math.cos(yaw) * Math.sin(tilt), Math.cos(tilt), -Math.sin(yaw) * Math.sin(tilt));
		// 纸屑沿法线运动时受到的空气阻力大于沿纸面运动时的阻力。
		velocity = velocity.add(0, -0.018, 0).scale(0.92);
		velocity = velocity.subtract(normal.scale(0.32 * velocity.dot(normal)));
	}
}
