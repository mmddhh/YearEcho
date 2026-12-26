package top.ctnstudio.yearecho.client.instrument;

import top.ctnstudio.yearecho.network.instrument.ModNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class EnsemblePlayback {
	private static final class Part {
		final UUID voice;
		final int instrument;
		final int[] events;
		final Vec3 position;
		final boolean fixed;
		int cursor;

		Part(CompoundTag tag) {
			voice = tag.getUUID("voice");
			instrument = tag.getInt("instrument");
			events = tag.getIntArray("events");
			position = new Vec3(tag.getDouble("x"), tag.getDouble("y"), tag.getDouble("z"));
			fixed = tag.getBoolean("fixed");
		}
	}

	private static final List<Part> parts = new ArrayList<>();
	private static long startTick;
	private static boolean gMajor;
	private static net.minecraft.client.multiplayer.ClientLevel activeLevel;

	public static void receive(CompoundTag tag) {
		if (tag.getBoolean("quick_ended")) {
			ClientEventHandler.finishQuickEnsemble();
			return;
		}
		if (tag.getBoolean("stop")) {
			clear();
			return;
		}
		if (tag.hasUUID("remove")) {
			UUID voice = tag.getUUID("remove");
			stopPart(voice);
			return;
		}
		clear();
		startTick = tag.getLong("start");
		gMajor = tag.getBoolean("g_major");
		activeLevel = Minecraft.getInstance().level;
		var tracks = tag.getList("parts", Tag.TAG_COMPOUND);
		for (int i = 0; i < tracks.size(); i++) parts.add(new Part(tracks.getCompound(i)));
	}

	public static void stopPart(UUID voice) {
		parts.removeIf(part -> part.voice.equals(voice));
		PerformanceAudio.stop(voice);
	}

	public static boolean isPlaying(UUID player) {
		return parts.stream().anyMatch(part -> part.voice.equals(player));
	}

	public static boolean isPlayingGuzheng(UUID player) {
		return parts.stream().anyMatch(part -> part.voice.equals(player)
				&& part.instrument == top.ctnstudio.yearecho.common.music.InstrumentType.GUZHENG.performanceId());
	}

	public static void tick() {
		if (parts.isEmpty()) return;
		var level = Minecraft.getInstance().level;
		if (level == null || level != activeLevel) {
			clear();
			return;
		}
		long elapsed = (level.getGameTime() - startTick) * 50;
		for (Part part : parts) {
			while (part.cursor < part.events.length && part.events[part.cursor] <= elapsed) {
				int index = part.cursor;
				part.cursor += 4;
				var note = new ModNetwork.Note(part.instrument, part.events[index + 1],
						part.events[index + 2], (part.events[index + 3] & 1) != 0, (part.events[index + 3] & 2) != 0);
				if (part.fixed) {
					PerformanceAudio.playAt(part.voice, part.position, null, note, gMajor);
				} else if (level.getPlayerByUUID(part.voice) instanceof net.minecraft.world.entity.player.Player player) {
					PerformanceAudio.playAt(part.voice, player.position(), part.voice, note, gMajor);
				}
			}
			if (part.cursor == part.events.length) PerformanceAudio.stop(part.voice);
		}
		parts.removeIf(part -> part.cursor == part.events.length);
	}

	public static void clear() {
		parts.forEach(part -> PerformanceAudio.stop(part.voice));
		parts.clear();
		activeLevel = null;
	}
}
