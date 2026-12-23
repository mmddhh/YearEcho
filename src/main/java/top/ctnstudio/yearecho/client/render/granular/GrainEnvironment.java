package top.ctnstudio.yearecho.client.render.granular;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import top.ctnstudio.yearecho.world.entity.firecracker.FlyingBasinEntity;
import top.ctnstudio.yearecho.world.entity.physics.PhysicsPropEntity;
import top.ctnstudio.yearecho.network.clientbound.FirecrackerBurstPayload.Blast;
import top.ctnstudio.yearecho.registry.YearEchoBlocks;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;
import top.ctnstudio.yearecho.common.collision.OrientedBox;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 所有发射器共用一份按世界坐标对齐的稀疏地形缓存。表结构见 world.glsl。
 */
class GrainEnvironment {
	static final int BODY = 1, SLIME = 2, STICKY = 3, ICE = 4, WATER = 5, LAVA = 6, BIN = 7;
	static final int BRUSH = 8, FOOT = 9, BLAST = 10, VESSEL = 11, DUSTPAN = 12;
	static final Quaternionf IDENTITY = new Quaternionf();
	private static final int TILE_LIMIT = 3072;
	private final Long2ObjectOpenHashMap<Tile> cache = new Long2ObjectOpenHashMap<>();
	private final LongOpenHashSet requested = new LongOpenHashSet();
	private final LongOpenHashSet touched = new LongOpenHashSet();
	private final List<Tile> active = new ArrayList<>();
	private final Level level;
	private float[] values = new float[32768];
	private int length;
	private Vec3 base;

	GrainEnvironment(Level level) {
		this.level = level;
	}

	static Box impulse(Vec3 center, Blast blast) {
		return new Box(center, new Vec3(blast.radius, blast.radius, blast.radius), IDENTITY,
				new Vec3(blast.grainSpeed, 0, 0), BLAST);
	}

	static long key(double x, double y, double z) {
		return BlockPos.asLong(Mth.floor(x) >> 2, Mth.floor(y) >> 2, Mth.floor(z) >> 2);
	}

	private static void limb(ToolScene tools, Vec3 start, Vec3 end, Vec3 velocity, double radius) {
		Vec3 axis = end.subtract(start);
		if (axis.lengthSqr() < .0001) {
			return;
		}
		Quaternionf rotation = new Quaternionf().rotationTo(0, 1, 0, (float) axis.x, (float) axis.y, (float) axis.z);
		tools.boxes.add(new Box(start.lerp(end, .5), new Vec3(radius, axis.length() * .5, radius), rotation, velocity, BODY));
	}

	void request(long key) {
		requested.add(key);
	}

	void request(Vec3 center, double reach) {
		int x = Mth.floor(center.x - reach) >> 2, y = Mth.floor(center.y - reach) >> 2, z = Mth.floor(center.z - reach) >> 2;
		for (var pos : BlockPos.betweenClosed(x, y, z, Mth.floor(center.x + reach) >> 2,
				Mth.floor(center.y + reach) >> 2, Mth.floor(center.z + reach) >> 2)) {
			requested.add(pos.asLong());
		}
	}

	void prepare(Vec3 eye, float partial, int distance, ToolScene tools) {
		long now = level.getGameTime();
		base = new Vec3(Mth.floor(eye.x) & ~3, Mth.floor(eye.y) & ~3, Mth.floor(eye.z) & ~3);
		active.clear();
		touched.clear();
		for (long key : requested) {
			if (active.size() >= TILE_LIMIT) {
				break;
			}
			int x = BlockPos.getX(key) * 4, y = BlockPos.getY(key) * 4, z = BlockPos.getZ(key) * 4;
			if (eye.distanceToSqr(x + 2, y + 2, z + 2) > (distance + 6.) * (distance + 6.) || !level.hasChunk(x >> 4, z >> 4)) {
				continue;
			}
			Tile tile = cache.computeIfAbsent(key, Tile::new);
			// 将地形读取分散到多个游戏刻，避免一次刷新所有刚进入视野的分区。
			if (tile.refreshed == Long.MIN_VALUE || now < tile.refreshed || now - tile.refreshed > 4
					|| tile.refreshed != now && ((now + (tile.start.hashCode() >> 2)) & 3) == 0) {
				tile.read(level, now);
			}
			tile.used = now;
			tile.moving.clear();
			tile.hasDustpan = false;
			active.add(tile);
			if (tile.observed != now) {
				tile.observed = now;
				tile.nearby = level.getEntities((Entity) null, tile.bounds.inflate(1), e -> e.isAlive() && !e.isSpectator());
			}
			for (Entity entity : tile.nearby) {
				if (touched.add(entity.getId())) {
					collect(entity, partial, tools);
				}
			}
		}
		requested.clear();
		if ((now & 31) == 0 || cache.size() > TILE_LIMIT * 2) {
			cache.values().removeIf(tile -> now - tile.used > 40);
		}
		for (var box : tools.boxes) {
			double r = box.half.length() + .09;
			if (box.rotation == IDENTITY) {
				r = Math.max(box.half.x, Math.max(box.half.y, box.half.z)) + .09;
			}
			var lo = BlockPos.containing(box.center.subtract(r, r, r));
			var hi = BlockPos.containing(box.center.add(r, r, r));
			for (var cell : BlockPos.betweenClosed(lo.getX() >> 2, lo.getY() >> 2, lo.getZ() >> 2,
					hi.getX() >> 2, hi.getY() >> 2, hi.getZ() >> 2)) {
				Tile tile = cache.get(cell.asLong());
				if (tile != null && tile.used == now) {
					tile.moving.add(box);
					tile.hasDustpan |= box.kind == DUSTPAN;
				}
			}
		}
	}

	private void collect(Entity entity, float partial, ToolScene tools) {
		if (entity instanceof LivingEntity living) {
			Vec3 motion = living.position().subtract(living.xo, living.yo, living.zo);
			if (motion.lengthSqr() > 4) {
				motion = Vec3.ZERO;
			}
			if (living instanceof Player player && !player.isSwimming() && !player.isFallFlying() && !player.isSleeping()) {
				playerParts(player, partial, motion, tools);
				return;
			}
			double h = living.getBbHeight(), r = living.getBbWidth() * .5;
			Vec3 center = living.getPosition(partial).add(0, h * .5, 0);
			Vec3 half = new Vec3(r + Math.abs(motion.x) * .25, h * .5, r + Math.abs(motion.z) * .25);
			tools.boxes.add(new Box(center, half, IDENTITY, motion, BODY));
		} else {
			if (entity instanceof PhysicsPropEntity prop && prop.participatesInObbContact() && !(entity instanceof FlyingBasinEntity)) {
				for (OrientedBox part : EntityContactBoxes.at(prop, partial).parts()) {
					var basis = new Matrix3f(part.axisX().toVector3f(), part.axisY().toVector3f(), part.axisZ().toVector3f());
					var q = new Quaternionf().setFromNormalized(basis).normalize();
					tools.boxes.add(new Box(part.center(), part.halfExtents(), q, prop.velocityAt(part.center()), 0));
				}
			}
		}
	}

	private void playerParts(Player player, float partial, Vec3 motion, ToolScene tools) {
		Vec3 feet = player.getPosition(partial);
		float yaw = Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot);
		var facing = new Quaternionf().rotationY((float) Math.toRadians(-yaw));
		double height = player.getBbHeight();
		double scale = player.getBbWidth() / .6;
		Vec3 right = Vec3.directionFromRotation(0, yaw + 90);
		Vec3 forward = Vec3.directionFromRotation(0, yaw);
		double lean = player.isCrouching() ? .16 * scale : 0;
		Vec3 shoulders = feet.add(0, height * .79, 0).add(forward.scale(lean));
		tools.boxes.add(new Box(feet.add(0, height * .585, 0).add(forward.scale(lean * .5)),
				new Vec3(.26 * scale, height * .195, .16 * scale), facing, motion, BODY));
		tools.boxes.add(new Box(feet.add(0, height * .89, 0).add(forward.scale(lean)),
				new Vec3(.25 * scale, .25 * scale, .25 * scale), facing, motion, BODY));
		float cycle = player.walkAnimation.position(partial) * .6662f;
		float amplitude = Math.min(1, player.walkAnimation.speed(partial));
		for (int sign : new int[]{-1, 1}) {
			float stride = sign * Mth.cos(cycle) * amplitude;
			Vec3 hip = feet.add(right.scale(sign * .135 * scale)).add(0, height * .41, 0);
			Vec3 foot = hip.add(forward.scale(stride * .36 * scale)).add(0, -height * .41
					+ Math.max(0, sign * Mth.sin(cycle)) * amplitude * .17 * scale, 0);
			Vec3 kick = motion.add(forward.scale(-sign * Mth.sin(cycle) * amplitude * .13));
			limb(tools, hip, foot, kick, .12 * scale);
			tools.boxes.add(new Box(foot.add(0, .065 * scale, 0), new Vec3(.12, .085, .17).scale(scale), facing, kick, FOOT));
			Vec3 shoulder = shoulders.add(right.scale(.34 * scale * sign));
			Vec3 hand = shoulder.add(0, -.64 * scale, 0).subtract(forward.scale(stride * .36 * scale));
			double swing = player.getAttackAnim(partial);
			if ((player.getMainArm() == HumanoidArm.RIGHT) == (sign > 0) && (swing > 0 || player.isUsingItem())) {
				hand = shoulder.add(player.getViewVector(partial).scale(.64 * scale)).add(0, -.3 * Math.cos(Math.PI * swing), 0);
			}
			limb(tools, shoulder, hand, motion.add(forward.scale(stride * .11)), .115 * scale);
		}
	}

	boolean needsStep() {
		for (Tile tile : active) {
			for (Box box : tile.moving) {
				if (box.kind == BRUSH || box.kind == BLAST || box.kind == DUSTPAN || box.velocity.lengthSqr() > .0001
						|| box.kind == VESSEL && (box.velocity.lengthSqr() > 1e-10 || box.angular.lengthSqr() > 1e-10)) {
					return true;
				}
			}
		}
		return false;
	}

	void upload(GrainBatch batch, Vec3 eye, ToolScene tools, float seconds, int distance) {
		int slots = Integer.highestOneBit(Math.max(2, active.size() * 4));
		int header = 8 + tools.changes.size() * 16;
		int required = header + slots;
		for (Tile t : active) {
			required += 133 + 16 * (t.moving.size() + t.surfaces.size());
		}
		if (required > values.length) {
			values = new float[Integer.highestOneBit(required - 1) * 2];
		}
		length = 0;
		vector(eye.subtract(base), 1, slots - 1);
		values[length++] = distance;
		values[length++] = tools.changes.size();
		values[length++] = seconds;
		values[length++] = (float) ((level.getMinBuildHeight() - base.y - 2) * 16);
		for (var change : tools.changes) {
			var vessel = change.vessel();
			vector(vessel.center().subtract(base), 16, vessel.id());
			rotation(vessel.rotation());
			vector(vessel.inside(), 16, change.kind());
			vector(Vec3.ZERO, 1, 0);
		}
		Arrays.fill(values, header, header + slots, 0);
		length += slots;
		for (Tile tile : active) {
			int x = (tile.start.getX() - (int) base.x) >> 2;
			int y = (tile.start.getY() - (int) base.y) >> 2;
			int z = (tile.start.getZ() - (int) base.z) >> 2;
			int bucket = header + ((x * 73856093 ^ y * 19349663 ^ z * 83492791) & (slots - 1));
			float link = values[bucket];
			values[bucket] = length;
			values[length++] = x;
			values[length++] = y;
			values[length++] = z;
			values[length++] = link;
			values[length++] = tile.moving.size() + tile.surfaces.size();
			values[length++] = tile.rain;
			values[length++] = tile.heat;
			values[length++] = tile.hasDustpan ? 2 : !tile.moving.isEmpty() || tile.refreshed == tile.used ? 1 : 0;
			System.arraycopy(tile.lights, 0, values, length, tile.lights.length);
			length += tile.lights.length;
			for (var box : tile.moving) {
				write(box);
			}
			for (var box : tile.surfaces) {
				write(box);
			}
		}
		batch.world(values, length);
	}

	private void write(Box box) {
		vector(box.center.subtract(base), 16, 0);
		vector(box.half, 16, 0);
		if (box.kind == VESSEL) {
			// 用两个空闲的 w 分量存储角速度，单位为弧度每刻，避免增大每个碰撞体的记录。
			int x = Short.toUnsignedInt(Float.floatToFloat16((float) box.angular.x));
			int y = Float.floatToFloat16((float) box.angular.y);
			values[length - 5] = Float.intBitsToFloat(x | y << 16);
			values[length - 1] = (float) box.angular.z;
		}
		rotation(box.rotation);
		vector(box.velocity, 320, box.kind);
	}

	private void rotation(Quaternionf rotation) {
		values[length++] = rotation.x;
		values[length++] = rotation.y;
		values[length++] = rotation.z;
		values[length++] = rotation.w;
	}

	private void vector(Vec3 v, float scale, int value) {
		values[length++] = (float) v.x * scale;
		values[length++] = (float) v.y * scale;
		values[length++] = (float) v.z * scale;
		values[length++] = value;
	}

	record Box(Vec3 center, Vec3 half, Vec3 velocity, Vec3 angular, Quaternionf rotation, int kind) {
		Box(Vec3 center, Vec3 half, Quaternionf rotation, Vec3 velocity, int kind) {
			this(center, half, rotation, velocity, kind, Vec3.ZERO);
		}

		Box(Vec3 center, Vec3 half, Quaternionf rotation, Vec3 velocity, int kind, Vec3 angular) {
			this(center, half, velocity, angular, rotation, kind);
		}

		Box(AABB box, Vec3 velocity, int kind) {
			this(box.getCenter(), new Vec3(box.getXsize(), box.getYsize(), box.getZsize()).scale(.5), IDENTITY, velocity, kind);
		}
	}

	private static class Tile {
		final BlockPos start;
		final AABB bounds;
		final float[] lights = new float[125];
		final List<Box> surfaces = new ArrayList<>();
		final List<Box> moving = new ArrayList<>();
		boolean hasDustpan;
		long refreshed = Long.MIN_VALUE, used, observed = Long.MIN_VALUE;
		List<Entity> nearby = List.of();
		float rain, heat;

		Tile(long key) {
			start = new BlockPos(BlockPos.getX(key) << 2, BlockPos.getY(key) << 2, BlockPos.getZ(key) << 2);
			bounds = new AABB(Vec3.atLowerCornerOf(start), Vec3.atLowerCornerOf(start.offset(4, 4, 4))).inflate(.09);
		}

		void read(Level level, long tick) {
			refreshed = tick;
			surfaces.clear();
			AABB run = null;
			int last = 0;
			for (var shape : level.getBlockCollisions(null, bounds)) {
				for (AABB box : shape.toAabbs()) {
					if (!bounds.intersects(box)) {
						continue;
					}
					BlockPos pos = BlockPos.containing(box.getCenter());
					var state = level.getBlockState(pos);
					int kind = 0;
					if (state.is(Blocks.SLIME_BLOCK)) {
						kind = SLIME;
					} else {
						if (state.is(Blocks.HONEY_BLOCK) || state.is(Blocks.SOUL_SAND)) {
							kind = STICKY;
						} else {
						if (state.getFriction(level, pos, null) > .9f) {
								kind = ICE;
							}
					}
					}
					if (run != null && last == kind && run.maxX == box.minX && run.minY == box.minY
							&& run.maxY == box.maxY && run.minZ == box.minZ && run.maxZ == box.maxZ) {
						run = run.minmax(box);
					} else {
						if (run != null) {
							surfaces.add(new Box(run, Vec3.ZERO, last));
						}
						run = box;
						last = kind;
					}
				}
			}
			if (run != null) {
				surfaces.add(new Box(run, Vec3.ZERO, last));
			}
			rain = level.isRainingAt(start.offset(2, 0, 2)) ? 1 : 0;
			heat = level.dimensionType().ultraWarm() ? 1 : level.getBiome(start).value().coldEnoughToSnow(start) ? -.15f : 0;
			int index = 0;
			var trashBin = YearEchoBlocks.TRASH_BIN.get();
			for (var pos : BlockPos.betweenClosed(start, start.offset(4, 4, 4))) {
				int blockLight = level.getBrightness(LightLayer.BLOCK, pos);
				lights[index++] = blockLight + 16 * level.getBrightness(LightLayer.SKY, pos);
				if (blockLight >= 14 && heat < 1) {
					heat = .65f;
				}
				var state = level.getBlockState(pos);
				var fluid = state.getFluidState();
				if (!fluid.isEmpty()) {
					var box = new AABB(pos).contract(0, 1 - fluid.getHeight(level, pos), 0);
					surfaces.add(new Box(box, fluid.getFlow(level, pos).scale(.08), fluid.is(FluidTags.WATER) ? WATER : LAVA));
				}
				if (state.is(trashBin)) {
					surfaces.add(new Box(new AABB(pos).deflate(.14), Vec3.ZERO, BIN));
				}
			}
		}
	}
}
