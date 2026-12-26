package top.ctnstudio.yearecho.network.instrument;

import top.ctnstudio.yearecho.common.item.instrument.InstrumentItem;
import top.ctnstudio.yearecho.common.item.instrument.EnsembleScoreItem;
import top.ctnstudio.yearecho.common.block.festival.GuzhengStandBlock;
import top.ctnstudio.yearecho.common.music.InstrumentType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import top.ctnstudio.yearecho.common.music.EnsembleScore;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class EnsembleSession {
	private record Seat(UUID player, boolean ready) {}

	private static final Map<ServerLevel, EnsembleSession> SESSIONS = new HashMap<>();
	private static final int RANGE = 32;
	private static final int VILLAGER_RANGE = 12;
	private static final ResourceLocation VILLAGER_FREEZE =
			ResourceLocation.fromNamespaceAndPath("yearecho", "performing_villager");
	private final Map<Integer, Villager> villagers = new HashMap<>();
	private boolean quick;
	private BlockPos stand;
	private final UUID host;
	private final EnsembleScore score;
	private final Map<Integer, Seat> seats = new HashMap<>();
	private final java.util.Set<UUID> listeners = new java.util.HashSet<>();
	private boolean fillMissing;
	private long duration;
	private long startTick = -1;
	private long expires;
	private int lastCountdown = 4;

	private EnsembleSession(ServerPlayer host, EnsembleScore score) {
		this.host = host.getUUID();
		this.score = score;
		expires = host.serverLevel().getGameTime() + 12_000;
	}

	public static void host(ServerPlayer player, EnsembleScore score) {
		if (score.tracks().isEmpty() || SESSIONS.containsKey(player.serverLevel())) {
			player.displayClientMessage(text("cannot_host"), true);
			return;
		}
		EnsembleSession session = new EnsembleSession(player, score);
		SESSIONS.put(player.serverLevel(), session);
		session.show(player);
		for (ServerPlayer nearby : player.serverLevel().players()) {
			if (nearby != player && nearby.distanceToSqr(player) <= RANGE * RANGE) {
				nearby.displayClientMessage(text("invitation", player.getDisplayName()), false);
			}
		}
	}

	public static void quickStart(ServerPlayer player, BlockPos stand) {
		var level = player.serverLevel();
		if (!(player.getOffhandItem().getItem() instanceof EnsembleScoreItem)) { quickEnded(player); return; }
		InstrumentType instrument = stand != null && GuzhengStandBlock.playable(level, stand, player)
				? InstrumentType.GUZHENG
				: stand == null && player.getMainHandItem().getItem() instanceof InstrumentItem held
						&& held.canPlayInHand() ? held.getType() : null;
		if (instrument == null) { quickEnded(player); return; }
		EnsembleScore score = EnsembleScoreItem.read(player.getOffhandItem());
		if (score.tracks().isEmpty() || SESSIONS.containsKey(level)) {
			player.displayClientMessage(text("cannot_host"), true);
			quickEnded(player);
			return;
		}
		EnsembleSession session = new EnsembleSession(player, score);
		session.quick = true;
		session.stand = stand;
		for (int i = 0; i < score.tracks().size(); i++) {
			if (score.tracks().get(i).instrument() == instrument) {
				session.seats.put(i, new Seat(player.getUUID(), true));
				break;
			}
		}
		session.assignVillagers(player);
		if (session.seats.isEmpty() && session.villagers.isEmpty()) {
			player.displayClientMessage(text("no_matching_parts"), true);
			quickEnded(player);
			return;
		}
		SESSIONS.put(level, session);
		session.begin(player);
	}

	private void assignVillagers(ServerPlayer host) {
		List<Villager> nearby = host.serverLevel().getEntitiesOfClass(Villager.class,
				host.getBoundingBox().inflate(VILLAGER_RANGE),
				villager -> villager.isAlive() && !villager.isSleeping()
						&& villager.distanceToSqr(host) <= VILLAGER_RANGE * VILLAGER_RANGE);
		nearby.sort(java.util.Comparator.<Villager>comparingDouble(villager -> villager.distanceToSqr(host))
				.thenComparingInt(Villager::getId));
		for (int i = 0; i < score.tracks().size(); i++) {
			if (seats.containsKey(i)) continue;
			var part = score.tracks().get(i);
			for (var candidate = nearby.iterator(); candidate.hasNext();) {
				Villager villager = candidate.next();
				if (!(villager.getMainHandItem().getItem() instanceof InstrumentItem item)
						|| item.getType() != part.instrument()) continue;
				candidate.remove();
				villagers.put(i, villager);
				villager.getNavigation().stop();
				villager.setDeltaMovement(0, villager.getDeltaMovement().y, 0);
				villager.getAttribute(Attributes.MOVEMENT_SPEED).addOrUpdateTransientModifier(
						new AttributeModifier(VILLAGER_FREEZE, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
				break;
			}
		}
	}

	private static void releaseVillager(Villager villager) {
		villager.getAttribute(Attributes.MOVEMENT_SPEED).removeModifier(VILLAGER_FREEZE);
	}

	public static void action(ServerPlayer player, String action, int argument) {
		var level = player.serverLevel();
		var session = SESSIONS.get(level);
		if (session != null && session.nearby(player)) {
			session.apply(player, action, argument);
		} else if (action.equals("status")) {
			PacketDistributor.sendToPlayer(player, new EnsembleNetwork.Status(new CompoundTag()));
		}
	}

	private boolean nearby(ServerPlayer player) {
		ServerPlayer leader = player.serverLevel().getServer().getPlayerList().getPlayer(host);
		return leader != null && leader.serverLevel() == player.serverLevel() && leader.distanceToSqr(player) <= RANGE * RANGE;
	}

	private boolean holdsTrack(ServerPlayer player, int track) {
		return player.getMainHandItem().getItem() instanceof InstrumentItem item
				&& item.canPlayInHand() && item.getType() == score.tracks().get(track).instrument();
	}

	private void apply(ServerPlayer player, String action, int track) {
		UUID id = player.getUUID();
		if (id.equals(host) && (action.equals("cancel") || quick && action.equals("quick_stop"))) {
			finish(player.serverLevel());
			SESSIONS.remove(player.serverLevel());
			return;
		}
		if (startTick < 0) {
			switch (action) {
				case "claim" -> {
					if (track >= 0 && track < score.tracks().size() && !seats.containsKey(track) && holdsTrack(player, track)) {
						seats.values().removeIf(seat -> seat.player().equals(id));
						seats.put(track, new Seat(id, false));
					} else {
						player.displayClientMessage(text("wrong_part"), true);
					}
				}
				case "ready" -> seats.replaceAll((index, seat) -> seat.player().equals(id) && holdsTrack(player,index)
						? new Seat(id, !seat.ready()) : seat);
				case "leave" -> seats.values().removeIf(seat -> seat.player().equals(id));
				case "fill" -> { if (id.equals(host)) fillMissing = !fillMissing; }
				case "start" -> {
					if (id.equals(host)) start(player);
				}
				default -> {}
			}
		} else if (action.equals("leave") && seats.values().stream().anyMatch(seat -> seat.player().equals(id))) {
			seats.values().removeIf(seat -> seat.player().equals(id));
			removeVoice(player.serverLevel(), id);
		}
		show(player);
	}

	private void start(ServerPlayer player) {
		if (seats.size() < 2 || seats.values().stream().anyMatch(seat -> !seat.ready())) {
			player.displayClientMessage(text("need_ready"), true);
			return;
		}
		begin(player);
	}

	private void begin(ServerPlayer player) {
		var level = player.serverLevel();
		startTick = level.getGameTime() + Math.round(4 * 1200.0 / score.bpm());
		CompoundTag schedule = new CompoundTag();
		schedule.putLong("start", startTick);
		schedule.putBoolean("g_major", score.gMajor());
		ListTag parts = new ListTag();
		for (int index = 0; index < score.tracks().size(); index++) {
			Seat seat = seats.get(index);
			Villager villager = villagers.get(index);
			if (seat == null && villager == null && !fillMissing) continue;
			var track = score.tracks().get(index);
			CompoundTag part = new CompoundTag();
			part.putInt("instrument", track.instrument().performanceId());
			boolean mounted = seat != null && seat.player().equals(host) && stand != null;
			UUID voice = seat != null ? seat.player() : villager != null ? villager.getUUID() : UUID.randomUUID();
			Vec3 position = mounted ? stand.getCenter() : villager != null ? villager.position() : player.position();
			part.putUUID("voice", voice);
			part.putBoolean("fixed", seat == null || mounted);
			part.putDouble("x", position.x);
			part.putDouble("y", position.y);
			part.putDouble("z", position.z);
			List<Integer> events = new ArrayList<>();
			for (var event : track.sequence().getEvents()) {
				if (event.getKey() == 0) continue;
				events.add((int) score.time(track, event.getTimestamp()));
				events.add(event.getOctave());
				events.add(event.getKey() - 1);
				events.add((event.isStart() ? 1 : 0) | (event.isShortBow() ? 2 : 0));
			}
			part.putIntArray("events", events);
			parts.add(part);
			duration = Math.max(duration, score.time(track, track.sequence().getTotalDurationMillis()));
		}
		schedule.put("parts", parts);
		for (ServerPlayer nearby : level.players()) {
			if (nearby(nearby)) {
				listeners.add(nearby.getUUID());
				PacketDistributor.sendToPlayer(nearby, new EnsembleNetwork.Playback(schedule));
				nearby.displayClientMessage(text("countdown"), true);
			}
		}
	}

	private void show(ServerPlayer player) {
		CompoundTag tag = new CompoundTag();
		tag.putBoolean("host", host.equals(player.getUUID()));
		tag.putBoolean("playing", startTick >= 0);
		tag.putBoolean("fill", fillMissing);
		ListTag tracks = new ListTag();
		for (int i = 0; i < score.tracks().size(); i++) {
			var track = score.tracks().get(i);
			CompoundTag part = new CompoundTag();
			part.putInt("instrument", track.instrument().performanceId());
			part.putString("title", track.title());
			Seat seat = seats.get(i);
			if (seat != null) {
				part.putBoolean("own", seat.player().equals(player.getUUID()));
				part.putBoolean("ready", seat.ready());
				ServerPlayer member = player.serverLevel().getServer().getPlayerList().getPlayer(seat.player());
				if (member != null) part.putString("player", member.getGameProfile().getName());
			}
			tracks.add(part);
		}
		tag.put("tracks", tracks);
		PacketDistributor.sendToPlayer(player, new EnsembleNetwork.Status(tag));
	}

	public static void tick(ServerTickEvent.Post event) {
		var iterator = SESSIONS.entrySet().iterator();
		while (iterator.hasNext()) {
			var entry = iterator.next();
			ServerLevel level = entry.getKey();
			if (level.getServer() == event.getServer() && !entry.getValue().advance(level)) iterator.remove();
		}
	}

	public static void clear(net.minecraft.server.MinecraftServer server) {
		SESSIONS.entrySet().removeIf(entry -> {
			if (entry.getKey().getServer() != server) return false;
			entry.getValue().releaseVillagers();
			return true;
		});
	}

	private boolean advance(ServerLevel level) {
		long now = level.getGameTime();
		var leader = level.getServer().getPlayerList().getPlayer(host);
		if (leader == null || !leader.isAlive() || leader.serverLevel() != level || (startTick < 0 && now >= expires)) {
			finish(level);
			return false;
		}
		if (quick && (!(leader.getOffhandItem().getItem() instanceof EnsembleScoreItem)
				|| stand != null && !GuzhengStandBlock.playable(level, stand, leader))) {
			finish(level);
			return false;
		}
		var villageIterator = villagers.entrySet().iterator();
		while (villageIterator.hasNext()) {
			var entry = villageIterator.next();
			Villager villager = entry.getValue();
			if (villager.isAlive() && villager.level() == level
					&& villager.distanceToSqr(leader) <= VILLAGER_RANGE * VILLAGER_RANGE
					&& villager.getMainHandItem().getItem() instanceof InstrumentItem item
					&& item.getType() == score.tracks().get(entry.getKey()).instrument()) {
				villager.getNavigation().stop();
				villager.setDeltaMovement(0, villager.getDeltaMovement().y, 0);
				continue;
			}
			releaseVillager(villager);
			removeVoice(level, villager.getUUID());
			villageIterator.remove();
		}
		var iterator = seats.entrySet().iterator();
		while (iterator.hasNext()) {
			var entry = iterator.next();
			var player = level.getServer().getPlayerList().getPlayer(entry.getValue().player());
			if (player != null && player.isAlive() && nearby(player) && (stand != null && player.getUUID().equals(host) || holdsTrack(player, entry.getKey()))) continue;
			if (quick && entry.getValue().player().equals(host)) {
				finish(level);
				return false;
			}
			if (startTick >= 0) removeVoice(level, entry.getValue().player());
			iterator.remove();
		}
		if (startTick < 0) return true;
		if (now < startTick) {
			int beats = (int) Math.ceil((startTick - now) * score.bpm() / 1200.0);
			if (beats < lastCountdown) {
				lastCountdown = beats;
				for (ServerPlayer player : level.players()) {
					if (nearby(player)) player.displayClientMessage(text("beat", beats), true);
				}
			}
			return true;
		}
		if ((!seats.isEmpty() || !villagers.isEmpty()) && (now - startTick) * 50 < duration + 50) return true;
		finish(level);
		return false;
	}

	private void releaseVillagers() {
		villagers.values().forEach(EnsembleSession::releaseVillager);
		villagers.clear();
	}

	private static void quickEnded(ServerPlayer player) {
		CompoundTag message = new CompoundTag();
		message.putBoolean("quick_ended", true);
		PacketDistributor.sendToPlayer(player, new EnsembleNetwork.Playback(message));
	}

	private void finish(ServerLevel level) {
		if (quick) {
			ServerPlayer player = level.getServer().getPlayerList().getPlayer(host);
			if (player != null) quickEnded(player);
		}
		releaseVillagers();
		CompoundTag stop = new CompoundTag();
		stop.putBoolean("stop", true);
		broadcast(level, stop);
		for (ServerPlayer player : level.players()) {
			PacketDistributor.sendToPlayer(player, new EnsembleNetwork.Status(new CompoundTag()));
		}
	}

	private void removeVoice(ServerLevel level, UUID voice) {
		CompoundTag stop = new CompoundTag();
		stop.putUUID("remove", voice);
		broadcast(level, stop);
	}

	private void broadcast(ServerLevel level, CompoundTag data) {
		for (ServerPlayer player : level.players()) {
			if (listeners.contains(player.getUUID())) PacketDistributor.sendToPlayer(player, new EnsembleNetwork.Playback(data));
		}
	}

	private static Component text(String id, Object... args) {
		return Component.translatable("ensemble.yearecho." + id, args);
	}
}
