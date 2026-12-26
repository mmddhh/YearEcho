package top.ctnstudio.yearecho.client.instrument;

import top.ctnstudio.yearecho.common.music.InstrumentType;
import top.ctnstudio.yearecho.network.instrument.ModNetwork;
import top.ctnstudio.yearecho.registry.YearEchoSounds;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class PerformanceAudio {
	private static final long FAST_DIZI_INTERVAL_MS = 400;
	private record Voice(ModNetwork.Note note, InstrumentSoundInstance sound, UUID tracking, long startedAt) {}
	private static final Map<UUID, Voice> VOICES = new HashMap<>();

	public static void hear(ModNetwork.HeardNote message) {
		var level = Minecraft.getInstance().level;
		if (message.note().key() == -1) {
			stop(message.player());
		} else if (level != null && level.getPlayerByUUID(message.player()) instanceof Player player) {
			play(player, message.note());
		}
	}

	public static void play(Player player, ModNetwork.Note note) {
		playAt(player.getUUID(), player.position(), player.getUUID(), note);
	}

	public static void playAt(UUID id, net.minecraft.world.phys.Vec3 position, UUID tracking, ModNetwork.Note note) {
		playAt(id, position, tracking, note, false, false);
	}

	public static void playAt(UUID id, net.minecraft.world.phys.Vec3 position, UUID tracking, ModNetwork.Note note, boolean gMajor) {
		playAt(id, position, tracking, note, gMajor, true);
	}

	public static void playAt(UUID id, net.minecraft.world.phys.Vec3 position, UUID tracking, ModNetwork.Note note,
			boolean gMajor, boolean ensemble) {
		if (note.key() == -1) {
			stop(id);
			return;
		}
		InstrumentType type = InstrumentType.byPerformanceId(note.instrument());
		if (type == null) return;
		if (!type.isKeyValid(note.octave(), note.key())) return;

		if (!note.start()) {
			Voice voice = VOICES.get(id);
			if (voice != null && voice.note().instrument() == note.instrument()
					&& voice.note().octave() == note.octave() && voice.note().key() == note.key()) stop(id);
			return;
		}
		long now = Util.getMillis();
		Voice previous = VOICES.get(id);
		// Sheet playback requests a clean attack even on the first note of a phrase.
		boolean fastDizi = type == InstrumentType.DIZI && (ensemble || tracking == null || note.shortBow()
				|| (previous != null && previous.note().instrument() == note.instrument()
						&& now - previous.startedAt() <= FAST_DIZI_INTERVAL_MS));
		if (type.isSustained()) stop(id);
		int index = note.octave() * 7 + note.key();
		boolean shortBow = type == InstrumentType.ERHU && note.shortBow();
		var event = switch (type) {
			case GUZHENG -> YearEchoSounds.GUZHENG.get(index);
			case DIZI -> (fastDizi ? YearEchoSounds.DIZI_FAST : YearEchoSounds.DIZI).get(index);
			case SUONA -> YearEchoSounds.SUONA.get(index);
			case ERHU -> (shortBow ? YearEchoSounds.ERHU_SHORT : YearEchoSounds.ERHU_LONG).get(index);
			case DALUO -> YearEchoSounds.DALUO;
			case XIAOLUO -> YearEchoSounds.XIAOLUO.get(note.key());
			case NAOBO -> YearEchoSounds.NAOBO.get(note.key());
		};
		boolean sustain = type.isSustained() && !shortBow;
		// Lower C by a perfect fourth to keep the G arrangement in the sampled register.
		float pitch = gMajor && type.getOctaveCount() > 1 ? (float) Math.pow(2, -5.0 / 12) : 1.0F;
		var sound = new InstrumentSoundInstance(event.get(), position, sustain, tracking, type.volume(note.key(), ensemble), pitch);
		Minecraft.getInstance().getSoundManager().play(sound);
		if (sustain) VOICES.put(id, new Voice(note, sound, tracking, now));
	}

	public static void stop(UUID id) {
		Voice voice = VOICES.remove(id);
		if (voice != null) {
			voice.sound().stopPlaying();
			Minecraft.getInstance().getSoundManager().stop(voice.sound());
		}
	}

	public static void clear() {
		for (UUID id : java.util.List.copyOf(VOICES.keySet())) stop(id);
	}

	public static void prune() {
		var level = Minecraft.getInstance().level;
		for (UUID id : java.util.List.copyOf(VOICES.keySet())) {
			if (VOICES.get(id).tracking() == null) continue;
			Player player = level == null ? null : level.getPlayerByUUID(id);
			if (player == null || !player.isAlive()
					|| !(player.getMainHandItem().getItem() instanceof top.ctnstudio.yearecho.common.item.instrument.InstrumentItem instrument)
					|| instrument.getType().performanceId() != VOICES.get(id).note().instrument()) stop(id);
		}
	}
}
