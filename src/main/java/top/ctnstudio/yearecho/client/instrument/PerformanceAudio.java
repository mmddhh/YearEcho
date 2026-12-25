package top.ctnstudio.yearecho.client.instrument;

import top.ctnstudio.yearecho.common.music.InstrumentType;
import top.ctnstudio.yearecho.network.instrument.ModNetwork;
import top.ctnstudio.yearecho.registry.YearEchoSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class PerformanceAudio {
	private record Voice(ModNetwork.Note note, InstrumentSoundInstance sound, UUID tracking) {}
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
		if (type.isSustained()) stop(id);
		boolean guzheng = type == InstrumentType.GUZHENG;
		var event = guzheng ? YearEchoSounds.GUZHENG.get(note.octave() * 7 + note.key()).get() : type.placeholder();
		float pitch = guzheng ? 1.0F : type.pitch(note.octave(), note.key());
		var sound = new InstrumentSoundInstance(event, position, type.isSustained(),
				tracking, type.volume(note.key()), pitch);
		Minecraft.getInstance().getSoundManager().play(sound);
		if (type.isSustained()) VOICES.put(id, new Voice(note, sound, tracking));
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
