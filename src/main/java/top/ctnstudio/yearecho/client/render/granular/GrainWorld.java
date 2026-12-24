package top.ctnstudio.yearecho.client.render.granular;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import org.joml.Matrix4f;
import top.ctnstudio.yearecho.client.effect.firecracker.PaperDebris;
import top.ctnstudio.yearecho.client.granular.GrainOptions;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainClear;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainMessage;
import top.ctnstudio.yearecho.world.item.granular.GrainTool;
import top.ctnstudio.yearecho.common.gameplay.granular.RegionLedger;

import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;

/**
 * 同一分配页的颗粒只共用发射变换，各自维护位置、支撑、速度和碰撞体。
 */
class GrainWorld {
	private static final int MAX_PAGES = 32000;
	private static final int RETIRE_TICKS = 10;
	final GrainArchive archive;
	final ToolScene tools = new ToolScene();
	private final ClientLevel level;
	private final Matrix4f sampleView = new Matrix4f();
	private final Matrix4f measuredView = new Matrix4f();
	private final GrainEnvironment terrain;
	private final ArrayList<Page> pages = new ArrayList<>();
	private final List<Page> sampling = new ArrayList<>();
	private final LongOpenHashSet occupied = new LongOpenHashSet();
	private final IdentityHashMap<BlockState, TextureAtlasSprite> sprites = new IdentityHashMap<>();
	private final List<Spawn> pending = new ArrayList<>();
	private GrainArchive.Capture capture;
	private long nextObservation;
	private boolean observed;
	private boolean moving = true;
	private long blastUntil;
	private boolean awake = true;
	private long lastStep = Long.MIN_VALUE;
	private Vec3 sampleEye;
	private AABB bounds;
	private boolean visible = true;
	private boolean inView = true, fastMotion = true;
	private Vec3 measuredEye;
	private boolean clearing;
	private long sampleTick = -1;
	private BlockPos sampleBase;
	private int nextId = 1, live, slots;
	private int budget;
	private int exactRange = 12;
	private int slow, fast;

	GrainWorld(ClientLevel level) {
		this.level = level;
		archive = new GrainArchive(level, this);
		terrain = new GrainEnvironment(level);
	}

	boolean visible() {
		return visible;
	}

	void clear(int mask, GrainBatch batch) {
		if (batch != null) {
			batch.cancelSample();
		}
		sampling.clear();
		capture = null;
		observed = false;
		nextObservation = sampleTick = 0;
		pending.removeIf(spawn -> GrainClear.matches(mask, spawn.material) && !tools.contains(spawn.origin));
		for (Page page : pages) {
			if (GrainClear.matches(mask, page.start.material)) {
				page.clear = true;
			}
		}
		clearing = true;
	}

	void resume(Vec3 point, BlockState material, int count) {
		resume(point, material, count, 0);
	}

	void resume(Vec3 point, BlockState material, int count, long expires) {
		if (pending.size() < 4096) {
			pending.add(new Spawn(point, Vec3.ZERO, material, count, true, false, expires));
		}
	}

	void snowPatch(Vec3 point, Vec3 normal, BlockState state, int count, long expires) {
		if (pending.size() < 4096) {
			pending.add(new Spawn(point.add(normal.scale(.18)), normal.scale(-.15),
					state, count, false, true, expires));
		}
	}

	void observe(GrainFallback fallback, boolean gpu) {
		long now = level.getGameTime();
		if (gpu && !pages.isEmpty() && !observed) {
			return;
		}
		if (!observed) {
			if (now < nextObservation) {
				return;
			}
			capture = archive.new Capture();
			nextObservation = now + 6;
		}
		fallback.observe(capture);
		PaperDebris.observe(level, (p, life) -> capture.sample(p.x, p.y, p.z, Blocks.AIR.defaultBlockState(), 1, life, 0, false));
		capture.finish();
		capture = null;
		observed = false;
	}

	void action(GrainMessage.Action action) {
		if (action.kind() == GrainMessage.SWEEP) {
			tools.action(action, level.getGameTime());
			return;
		}
		if (pending.size() >= 4096) {
			return;
		}
		if (action.kind() == GrainMessage.SNOW_IMPACT) {
			Vec3 normal = action.direction().normalize();
			Vec3 start = action.position().add(normal.scale(.18));
			snowPatch(action.position(), normal, Blocks.SNOW_BLOCK.defaultBlockState(), Math.clamp(action.extra(), 8, 48) - 6, 0);
			pending.add(new Spawn(start, normal.scale(.052).add(0, .04, 0), Blocks.SNOW_BLOCK.defaultBlockState(), 6));
			return;
		}
		if (action.kind() != GrainMessage.SPRINKLE && action.kind() != GrainMessage.TOSS) {
			return;
		}
		BlockState material = Block.stateById(action.value());
		if (!GrainTool.isPowder(material)) {
			return;
		}
		boolean toss = action.kind() == GrainMessage.TOSS;
		Vec3 at = toss ? action.position() : tools.outlet(action, level);
		Vec3 velocity = toss ? action.direction().scale(.65).add(0, .12, 0) : action.direction().scale(.055).add(0, -.045, 0);
		var user = level.getEntity(action.actor());
		if (user != null) {
			Vec3 movement = user.position().subtract(user.xo, user.yo, user.zo);
			if (movement.lengthSqr() < 1) {
				velocity = velocity.add(movement.scale(.48));
			}
			Vec3 last = Vec3.directionFromRotation(user.xRotO, user.yRotO);
			velocity = velocity.add(action.direction().subtract(last).scale(.065));
		}
		int count = Math.clamp(action.extra(), 1, 352);
		pending.add(new Spawn(at, velocity, material, count));
		if (toss) {
			dust(action.position(), material, GrainTool.isSnow(material));
		}
	}

	private void dust(Vec3 point, BlockState state, boolean snow) {
		if (Minecraft.getInstance().player == null || Minecraft.getInstance().player.distanceToSqr(point) > 24 * 24) {
			return;
		}
		boolean wet = level.isRainingAt(BlockPos.containing(point));
		boolean gravel = state.is(Tags.Blocks.GRAVELS);
		var particle = snow ? ParticleTypes.SNOWFLAKE : new BlockParticleOption(ParticleTypes.BLOCK, state);
		double spread = wet ? .016 : snow ? .048 : .034;
		int count = wet || gravel ? 2 : snow ? 5 : 3;
		for (int i = 0; i < count; i++) {
			level.addParticle(particle, point.x, point.y, point.z, level.random.nextGaussian() * spread,
					(gravel ? .09 : .025) + level.random.nextDouble() * spread, level.random.nextGaussian() * spread);
		}
	}

	List<Spawn> pending() {
		return pending;
	}

	void fallback(GrainBatch batch, GrainFallback fallback) {
		if (!pages.isEmpty()) {
			float[] data = batch.fallbackSnapshot();
			int stride = Math.max(1, (data.length / 8 + 2047) / 2048);
			for (int i = 0; i < data.length; i += 8 * stride) {
				int owner = (int) data[i + 7];
				if (owner < 0 || owner >= pages.size() || data[i + 5] < -1e8) {
					continue;
				}
				var page = pages.get(owner);
				if (page.retiring >= 0) {
					continue;
				}
				boolean held = data[i + 4] < -1e8;
				Vec3 local = new Vec3(data[i], data[i + 1], data[i + 2]).scale(1. / 16);
				Vec3 position = held ? local : page.start.origin.add(local);
				Vec3 motion = held ? Vec3.ZERO : new Vec3(data[i + 4], data[i + 5], data[i + 6]).scale(1. / 320);
				fallback.restore(new Spawn(position, motion, page.start.material, 1, false, false, page.expires), level, held ? (int) data[i + 6] : 0);
			}
		}
		pages.clear();
		sampling.clear();
		capture = null;
		occupied.clear();
		slots = live = 0;
	}

	private void receive(GrainBatch batch, long now) {
		IntBuffer snapshot = batch.pollSample();
		if (snapshot == null) {
			return;
		}
		occupied.clear();
		int width = GrainBatch.WIDTH;
		for (int i = 0; i < GrainBatch.COVERAGE_WORDS; i++) {
			int bits = snapshot.get();
			while (bits != 0) {
				int index = i * 32 + Integer.numberOfTrailingZeros(bits);
				int x = index % width - width / 2;
				int y = index / width % width - width / 2;
				int z = index / (width * width) - width / 2;
				occupied.add(BlockPos.asLong((sampleBase.getX() >> 2) + x, (sampleBase.getY() >> 2) + y, (sampleBase.getZ() >> 2) + z));
				bits &= bits - 1;
			}
		}
		int effects = 4;
		boolean active = false;
		boolean simulated = sampling.size() != pages.size();
		for (Page page : sampling) {
			int flags = snapshot.get();
			page.sampled = true;
			simulated |= (flags & 8) != 0;
			page.dead = (flags & 1) == 0;
			page.carried = (flags & 2) != 0;
			page.nearest = 1048576 - snapshot.get();
			if ((flags & 4) != 0) {
				active = true;
			}
			int hit = snapshot.get();
			if (hit != 0 && effects-- > 0) {
				Vec3 local = new Vec3((hit & 1023) - 512, ((hit >> 10) & 1023) - 512, ((hit >> 20) & 1023) - 512);
				dust(Vec3.atLowerCornerOf(sampleBase).add(local.scale(1. / 16)), page.start.material,
						GrainTool.isSnow(page.start.material));
			}
		}
		int end = snapshot.limit() - 8;
		inView = snapshot.get(end + 6) != 0;
		fastMotion = snapshot.get(end + 7) > 0;
		measuredView.set(sampleView);
		measuredEye = sampleEye;
		bounds = snapshot.get(end) == 0 ? null : new AABB(
				sampleEye.x + (1048576 - snapshot.get(end)) / 64., sampleEye.y + (1048576 - snapshot.get(end + 1)) / 64.,
				sampleEye.z + (1048576 - snapshot.get(end + 2)) / 64., sampleEye.x + (snapshot.get(end + 3) - 1048576) / 64.,
				sampleEye.y + (snapshot.get(end + 4) - 1048576) / 64., sampleEye.z + (snapshot.get(end + 5) - 1048576) / 64.);
		if (active && !moving) {
			nextObservation = now;
		}
		moving = active;
		awake = simulated;
		if (capture != null && snapshot.hasRemaining()) {
			for (var page : sampling) {
				var start = page.start;
				int life = (int) Math.clamp(page.expires - capture.time, 1, RegionLedger.LIFETIME);
				boolean far = !page.carried && page.nearest > 96 * 96 && archive.ready();
				for (int i = 0; i < start.count; i++) {
					int xy = snapshot.get(), z = snapshot.get();
					if (z == 0 || page.retiring >= 0) {
						continue;
					}
					capture.sample(start.origin.x + (short) xy / 64., start.origin.y + (xy >> 16) / 64.,
							start.origin.z + (short) z / 64., start.material, 1, life, z >>> 17, far);
				}
				if (far) {
					page.dead = true;
				}
			}
			observed = true;
		}
		sampling.clear();
	}

	private void retire(GrainBatch batch, long now, int demand) {
		boolean protect = !tools.vessels.isEmpty() || !tools.changes.isEmpty();
		int retiring = releaseExpired(batch, now, protect);
		int excess = live - retiring + demand - budget;
		if (excess <= 0 && pages.size() < MAX_PAGES && slots + pending.size() * 3 < batch.pageLimit()) return;

		// 保持创建顺序，优先淘汰最早的可回收批次。
		for (Page page : pages) {
			if (page.retiring >= 0 || page.carried || page.expire) continue;

			if (protect) {
				page.expire = true;
			} else {
				page.retiring = now;
			}
			excess -= page.start.count;
			if (excess <= 0) break;
		}
	}

	private int releaseExpired(GrainBatch batch, long now, boolean protect) {
		int retiring = 0;
		int kept = 0;
		// 原地压紧存活页，避免批量到期时每删除一页都搬移后续元素。
		for (int i = 0; i < pages.size(); i++) {
			Page page = pages.get(i);
			if (page.expires - now <= RETIRE_TICKS && page.retiring < 0) {
				if (page.carried || protect) {
					page.expire = true;
					page.expires = now + RegionLedger.LIFETIME;
				} else {
					page.retiring = Math.max(0, page.expires - RETIRE_TICKS);
				}
			}
			if (page.dead || page.retiring >= 0 && now - page.retiring >= RETIRE_TICKS) {
				live -= page.start.count;
				slots -= (page.start.count + 127) / 128;
				batch.release(page.id);
				continue;
			}

			if (page.retiring >= 0) {
				retiring += page.start.count;
			}
			if (kept != i) {
				pages.set(kept, page);
			}
			kept++;
		}
		if (kept < pages.size()) {
			pages.subList(kept, pages.size()).clear();
		}
		return retiring;
	}

	float submit(GrainBatch batch, Vec3 eye, GrainOptions options, float partial, float seconds, Matrix4f view) {
		long now = level.getGameTime();
		receive(batch, now);
		int maximum = Math.min(options.limit(), batch.hardwareLimit());
		budget = maximum;
		adaptRange(options, seconds);
		int range = options.distance();
		int detail = options.adaptive() ? Math.min(range, exactRange) : range;
		int distance = Math.max(32, range);
		boolean changed = !pending.isEmpty() || !tools.changes.isEmpty() || clearing;
		clearing = false;
		if (changed) {
			awake = true;
			nextObservation = Math.min(nextObservation, now + 4);
		}
		int demand = 0;
		for (var spawn : pending) {
			demand += spawn.count;
		}
		int skip = Math.max(0, demand - budget);
		retire(batch, now, Math.min(demand, budget));
		int capacity = Math.min(batch.hardwareLimit(), Math.max(maximum + Math.min(4096, maximum / 4), live));
		batch.quality(capacity, options.detail());
		allocatePages(batch, now, skip, capacity);
		if (pages.isEmpty()) {
			bounds = null;
			occupied.clear();
			return 0;
		}
		boolean filtering = protectVessels();
		// 地形视锥会扩展到包含相机所在区块，颗粒可见性应按实际投影判断。
		boolean sameView = measuredEye != null && measuredEye.distanceToSqr(eye) < .0025 && measuredView.equals(view, .002f);
		visible = changed || bounds == null || bounds.distanceToSqr(eye) < (distance + 8.) * (distance + 8.)
				&& (!sameView || inView || fastMotion);
		boolean idle = now >= blastUntil && !fastMotion && !changed && !filtering && tools.boxes.isEmpty();
		if (!visible && idle && lastStep == now) {
			return 0;
		}
		prepareTerrain(eye, partial, distance);
		seconds = simulationStep(now, seconds, changed || filtering);
		terrain.upload(batch, eye, tools, seconds, distance);
		submitPages(batch, eye, now, partial, detail, distance);
		requestObservation(batch, now, eye, view);
		return seconds;
	}

	private boolean protectVessels() {
		for (Page page : pages) {
			if (!page.clear && !page.expire) continue;

			for (var vessel : tools.vessels.values()) {
				tools.changes.add(new ToolScene.Change(vessel, ToolScene.PROTECT));
			}
			return true;
		}
		return false;
	}

	private void prepareTerrain(Vec3 eye, float partial, int distance) {
		for (var page : pages) {
			if (!page.sampled) {
				terrain.request(page.start.origin, 1.5);
				terrain.request(page.start.origin.add(page.start.velocity.scale(3)), 1.5);
			}
		}
		for (long key : occupied) {
			terrain.request(key);
		}
		for (var change : tools.changes) {
			if (change.kind() == ToolScene.RESTORE) {
				terrain.request(change.vessel().center(), 1);
			}
		}
		terrain.prepare(eye, partial, distance, tools);
	}

	private float simulationStep(long now, float seconds, boolean changed) {
		if (tools.hasBlasts()) {
			blastUntil = now + 20;
		}
		// 静止时每刻只推进一次，零步长仍绘制缓存姿态。爆炸后的回读可能尚未完成。
		boolean idle = !changed && now >= blastUntil && !terrain.needsStep() && (!awake || !fastMotion);
		if (idle && lastStep == now) return 0;
		if (seconds <= 0) return seconds;

		lastStep = now;
		return idle ? 1f / 120 : seconds;
	}

	private void adaptRange(GrainOptions options, float seconds) {
		if (options.adaptive() && seconds > 0 && seconds < .25f) {
			slow = seconds > .025 ? slow + 1 : Math.max(0, slow - 1);
			fast = seconds < .019 ? fast + 1 : 0;
			if (slow >= 8) {
				exactRange = Math.max(3, exactRange - 2);
				slow = 0;
			}
			if (fast >= 90) {
				exactRange = Math.min(24, exactRange + 2);
				fast = 0;
			}
		}
	}

	private void allocatePages(GrainBatch batch, long now, int skip, int capacity) {
		for (var request : pending) {
			if (skip >= request.count) {
				skip -= request.count;
				continue;
			}
			int count = Math.min(request.count - skip, capacity - live);
			skip = 0;
			if (count <= 0) {
				break;
			}
			Spawn spawn = count == request.count ? request : new Spawn(request.origin, request.velocity, request.material, count, request.restored, request.impact, request.expires);
			int required = (spawn.count + 127) / 128;
			if (pages.size() >= MAX_PAGES || slots + required > batch.pageLimit()) {
				break;
			}
			slots += required;
			pages.add(new Page(nextId++, spawn, now));
			live += spawn.count;
		}
		pending.clear();
	}

	private void submitPages(GrainBatch batch, Vec3 eye, long now, float partial, int detail, int distance) {
		var models = Minecraft.getInstance().getBlockRenderer();
		sprites.clear();
		for (var page : pages) {
			Spawn start = page.start;
			Vec3 at = start.origin, velocity = start.velocity;
			TextureAtlasSprite sprite = sprites.get(start.material);
			if (sprite == null) {
				sprite = models.getBlockModel(start.material).getParticleIcon();
				sprites.put(start.material, sprite);
			}
			boolean added = batch.add(page.id, start.count, GrainBatch.WORLD,
					(float) (at.x - eye.x), (float) (at.y - eye.y), (float) (at.z - eye.z), 0, 0, 0, 1,
					sprite.getU0(), sprite.getV0(), sprite.getU1(), sprite.getV1(), .7f, GrainTool.isSnow(start.material),
					start.origin.x, start.origin.y, start.origin.z, 1, -1, (float) velocity.x, (float) velocity.y, (float) velocity.z, null, 0);
			if (!added) {
				throw new IllegalStateException("Unable to allocate a particle history page");
			}
			if (page.clear || page.expire) {
				batch.clearLoose(!page.clear);
				page.clear = page.expire = false;
			}
			if (start.restored) {
				batch.restored();
			}
			if (start.impact) {
				batch.snowImpact();
			}
			if (start.material.is(Tags.Blocks.GRAVELS)) {
				batch.gravel();
			}
			float size = page.retiring < 0 ? 1 : Math.clamp(1 - (now - page.retiring + partial) / RETIRE_TICKS, 0, 1);
			batch.appearance(size * size * (3 - 2 * size), detail, distance);
		}
	}

	private void requestObservation(GrainBatch batch, long now, Vec3 eye, Matrix4f view) {
		boolean observe = now >= nextObservation && capture == null;
		if (now >= sampleTick && batch.requestSample(observe, true)) {
			if (observe) {
				capture = archive.new Capture();
				nextObservation = now + (!tools.vessels.isEmpty() ? 6 : moving ? 20 : 60);
			}
			sampling.addAll(pages);
			sampleEye = eye;
			sampleView.set(view);
			BlockPos camera = BlockPos.containing(eye);
			sampleBase = new BlockPos(camera.getX() & ~3, camera.getY() & ~3, camera.getZ() & ~3);
			sampleTick = now + 2;
		}
	}

	record Spawn(Vec3 origin, Vec3 velocity, BlockState material, int count, boolean restored, boolean impact,
	             long expires) {
		Spawn(Vec3 origin, Vec3 velocity, BlockState material, int count) {
			this(origin, velocity, material, count, false, false, 0);
		}
	}

	private static class Page {
		final int id;
		final Spawn start;
		long retiring = -1;
		long expires;
		boolean clear, expire;
		double nearest;
		boolean carried, dead, sampled;

		Page(int id, Spawn start, long now) {
			this.id = id;
			this.start = start;
			expires = start.expires > 0 ? start.expires : now + RegionLedger.LIFETIME;
		}
	}
}
