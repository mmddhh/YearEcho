package top.ctnstudio.yearecho.client.effect.firecracker;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import top.ctnstudio.yearecho.client.render.granular.GranularPass;
import top.ctnstudio.yearecho.world.entity.firecracker.FlyingBasinEntity;
import top.ctnstudio.yearecho.network.clientbound.BlastProfile;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

public class PaperDebris {
	private static final int MAX_SCRAPS = 4096;
	private static final int MAX_FLYING = 512;
	private static final int RANGE = 32;
	private static final int AIR_RANGE = 96;
	private static final List<PaperScrap> SCRAPS = new ArrayList<>();
	private static Level world;

	public static void clear() {
		SCRAPS.clear();
		world = null;
	}

	public static void clearLoose(Predicate<Vec3> contained) {
		SCRAPS.removeIf(scrap -> !scrap.hidden() && !contained.test(scrap.position));
	}

	private static int flyingSlots() {
		int slots = MAX_FLYING;
		for (PaperScrap scrap : SCRAPS) {
			if (!scrap.hidden() && !scrap.resting) {
				slots--;
			}
		}
		return Math.max(0, slots);
	}

	static void rocketBurst(Level level, Vec3 origin) {
		burst(level, origin, 20, AIR_RANGE, BlastProfile.DEFAULT);
	}

	public static void burst(Level level, Vec3 origin, int count) {
		burst(level, origin, count, RANGE, BlastProfile.DEFAULT);
	}

	static void burst(Level level, Vec3 origin, int count, BlastProfile blast) {
		burst(level, origin, count, RANGE, blast);
	}

	private static void burst(Level level, Vec3 origin, int count, int range, BlastProfile blast) {
		Minecraft client = Minecraft.getInstance();
		if (level != client.level || client.player == null) {
			return;
		}
		GranularPass.blast(level, origin, blast);
		if (count == 0 && SCRAPS.isEmpty()) {
			return;
		}
		if (client.player.distanceToSqr(origin) > range * range) {
			return;
		}
		if (world != level) {
			clear();
			world = level;
		}
		if (level.getFluidState(BlockPos.containing(origin)).is(FluidTags.WATER)) {
			return;
		}
		ParticleStatus detail = client.options.particles().get();
		if (detail == ParticleStatus.MINIMAL) {
			return;
		}
		if (detail == ParticleStatus.DECREASED) {
			count /= 2;
		}
		int slots = flyingSlots();
		count = reserveScraps(Math.min(count, slots));
		disturb(SCRAPS, origin, slots - count, blast);
		if (count == 0) {
			return;
		}
		Vec3 spawn = origin.add(0, 0.04, 0);
		int light = PaperScrap.lightAt(level, BlockPos.containing(spawn));
		for (int index = 0; index < count; index++) {
			SCRAPS.add(new PaperScrap(spawn, level.getRandom(), light));
		}
	}

	private static int reserveScraps(int count) {
		if (count == 0 || SCRAPS.size() + count <= MAX_SCRAPS) {
			return count;
		}
		// 退出模拟的纸屑仍会显示 10 刻，每片只补位一次。
		count = Math.min(count, MAX_SCRAPS + MAX_FLYING - SCRAPS.size());
		int available = MAX_SCRAPS - SCRAPS.size();
		for (var scrap : SCRAPS) {
			if (scrap.retiring()) {
				available++;
			}
		}
		for (var scrap : SCRAPS) {
			if (available >= count) {
				break;
			}
			if (scrap.retiring() || scrap.hidden() || GranularPass.inVessel(scrap.position)) {
				continue;
			}
			scrap.retire();
			available++;
		}
		return Math.min(count, available);
	}

	static int disturb(List<PaperScrap> scraps, Vec3 origin, int slots, BlastProfile blast) {
		List<PaperScrap> resting = new ArrayList<>();
		for (PaperScrap scrap : scraps) {
			if (scrap.hidden() || scrap.position.distanceToSqr(origin) >= blast.radius * blast.radius) {
				continue;
			}
			if (!scrap.resting) {
				blast(scrap, origin, blast);
			} else {
				if (slots > 0 && !scrap.retiring()) {
					resting.add(scrap);
				}
			}
		}
		if (resting.size() > slots) {
			resting.sort(Comparator.comparingDouble(scrap -> scrap.position.distanceToSqr(origin)));
		}
		int count = Math.min(slots, resting.size());
		for (int i = 0; i < count; i++) {
			blast(resting.get(i), origin, blast);
		}
		return slots - count;
	}

	private static void blast(PaperScrap scrap, Vec3 origin, BlastProfile blast) {
		Vec3 delta = scrap.position.subtract(origin);
		scrap.kick(delta.multiply(1, 0, 1), (blast == BlastProfile.DEFAULT ? .4 : blast.speed) * (1 - delta.length() / blast.radius));
	}

	public static void tick() {
		Minecraft client = Minecraft.getInstance();
		if (world == null) {
			return;
		}
		if (world != client.level || client.player == null) {
			clear();
			return;
		}
		if (client.isPaused()) {
			return;
		}
		SCRAPS.removeIf(scrap -> scrap.tick(world));
		if (!SCRAPS.isEmpty()) {
			interactWithEntities();
		}
	}

	private static void interactWithEntities() {
		// 同一个四格分区内的纸屑共用一次实体查询，查询也涵盖非实心投射物。
		var nearby = new Long2ObjectOpenHashMap<List<Contact>>();
		int slots = flyingSlots();
		for (PaperScrap scrap : SCRAPS) {
			if (scrap.hidden() || scrap.resting && slots == 0) {
				continue;
			}
			int x = Mth.floor(scrap.position.x) >> 2;
			int y = Mth.floor(scrap.position.y) >> 2;
			int z = Mth.floor(scrap.position.z) >> 2;
			long key = BlockPos.asLong(x, y, z);
			List<Contact> contacts = nearby.get(key);
			if (contacts == null) {
				AABB cell = new AABB(x * 4, y * 4, z * 4, x * 4 + 4, y * 4 + 4, z * 4 + 4);
				contacts = contactsIn(cell);
				nearby.put(key, contacts);
			}
			boolean resting = scrap.resting;
			for (Contact contact : contacts) {
				if (scrap.contact(contact.bounds(), contact.movement())) {
					break;
				}
			}
			if (resting && !scrap.resting) {
				slots--;
			}
		}
	}

	private static List<Contact> contactsIn(AABB cell) {
		var contacts = new ArrayList<Contact>();
		AABB padded = cell.inflate(0.5);
		for (Entity entity : world.getEntities((Entity) null, padded.inflate(4), entity -> entity.isAlive() && !entity.isSpectator() && !(entity instanceof FlyingBasinEntity))) {
			Vec3 movement = entity.position().subtract(entity.xo, entity.yo, entity.zo);
			if (movement.lengthSqr() > 16) {
				continue; // 传送造成的位置跳变不产生扫掠效果。
			}
			AABB bounds = entity.getBoundingBox().inflate(0.08);
			if (bounds.expandTowards(movement.scale(-1)).intersects(padded)) {
				contacts.add(new Contact(bounds, movement));
			}
		}
		return contacts;
	}

	public static void restore(Level level, Vec3 at, int count, int lifetime) {
		if (world != level) {
			clear();
			world = level;
		}
		int light = PaperScrap.lightAt(level, BlockPos.containing(at));
		for (int i = 0; i < count && SCRAPS.size() < MAX_SCRAPS; i++) {
			var scrap = new PaperScrap(at.offsetRandom(level.random, .11f), level.random, light);
			scrap.resume(lifetime);
			SCRAPS.add(scrap);
		}
	}

	public static void observe(Level level, BiPredicate<Vec3, Integer> inside) {
		if (level != world) {
			return;
		}
		for (var scrap : SCRAPS) {
			if (!scrap.hidden() && scrap.drawScale(0) >= 1 && inside.test(scrap.position, scrap.remaining())) {
				scrap.resumeLifetime();
			}
		}
	}

	public static void clearInDustpans(Predicate<Vec3> inside) {
		SCRAPS.removeIf(scrap -> !scrap.hidden() && inside.test(scrap.position));
	}

	public static void transfer() {
		for (var scrap : SCRAPS) {
			scrap.transfer();
		}
	}

	static boolean visible(PaperScrap scrap, Vec3 camera) {
		int range = scrap.resting ? RANGE : AIR_RANGE;
		return !scrap.hidden() && scrap.position.distanceToSqr(camera) <= range * range;
	}

	static List<PaperScrap> visibleIn(Level level) {
		return level == world ? SCRAPS : List.of();
	}

	private record Contact(AABB bounds, Vec3 movement) {
	}
}
