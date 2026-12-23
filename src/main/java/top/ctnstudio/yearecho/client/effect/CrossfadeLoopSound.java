package top.ctnstudio.yearecho.client.effect;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import top.ctnstudio.yearecho.registry.YearEchoSounds;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

public class CrossfadeLoopSound {
	public enum Layer {
		BURN(() -> YearEchoSounds.BURN.get(), SoundSource.BLOCKS, 20, 6, 12),
		SPARKLER(() -> YearEchoSounds.FIREWORK_SPARKLER.get(), SoundSource.BLOCKS, 50, 10, 16),
		THRUST(() -> YearEchoSounds.ROCKET_CHAIR_THRUST.get(), SoundSource.NEUTRAL, 80, 14, 48),
		OVERHEAT(() -> YearEchoSounds.ROCKET_CHAIR_OVERHEAT.get(), SoundSource.NEUTRAL, 60, 12, 48);

		private final Supplier<SoundEvent> event;
		private final SoundSource category;
		private final int duration, overlap, maxDistance;
		private final Map<Object, CrossfadeLoopSound> active = new HashMap<>();

		Layer(Supplier<SoundEvent> event, SoundSource category, int duration, int overlap, int maxDistance) {
			this.event = event;
			this.category = category;
			this.duration = duration;
			this.overlap = overlap;
			this.maxDistance = maxDistance;
		}

		public void sustain(Object source, Vec3 position, float volume, float pitch) {
			var player = Minecraft.getInstance().player;
			if (player == null) { return; }
			boolean riding = (this == THRUST || this == OVERHEAT) && source == player.getVehicle();
			if (!riding && player.distanceToSqr(position) > maxDistance * maxDistance) { return; }
			var loop = active.get(source);
			if (loop == null || loop.riding != riding) {
				if (loop != null) { loop.stop(); }
				loop = new CrossfadeLoopSound(this, riding);
				active.put(source, loop);
			}
			loop.position = position;
			loop.targetVolume = volume;
			loop.targetPitch = pitch;
			loop.updated = true;
		}

		public int durationTicks() {
			return duration;
		}

		public float progress(float elapsed) {
			return Mth.clamp((elapsed - duration + overlap) / overlap, 0, 1);
		}
	}

	private final Layer layer;
	private final boolean riding;
	private Channel current, next;
	private Vec3 position;
	private float volume, targetVolume, pitch, targetPitch;
	private boolean updated;
	private int quietTicks;

	private CrossfadeLoopSound(Layer layer, boolean riding) {
		this.layer = layer;
		this.riding = riding;
	}

	public static float outgoing(float progress) {
		return (float) Math.cos(progress * Math.PI / 2);
	}

	public static float incoming(float progress) {
		return (float) Math.sin(progress * Math.PI / 2);
	}

	public static float release(int ticks) {
		return Math.max(0, 1 - ticks / 5F);
	}

	public static void tick() {
		var client = Minecraft.getInstance();
		if (client.isPaused()) { return; }
		for (var layer : Layer.values()) {
			layer.active.values().removeIf(loop -> loop.advance(client.getSoundManager()));
		}
	}

	public static void clear() {
		for (var layer : Layer.values()) {
			for (var loop : layer.active.values()) { loop.stop(); }
			layer.active.clear();
		}
	}

	private void stop() {
		if (current != null) { current.finish(); }
		if (next != null) { next.finish(); }
	}

	private boolean advance(SoundManager sounds) {
		if (updated) {
			volume = current == null && layer == Layer.THRUST ? targetVolume
					: Mth.lerp(0.35F, volume * release(quietTicks), targetVolume);
			pitch = current == null ? targetPitch : Mth.lerp(0.25F, pitch, targetPitch);
			quietTicks = 0;
			updated = false;
		} else {
			if (release(++quietTicks) == 0) {
				stop();
				return true;
			}
		}
		float gain = volume * release(quietTicks);
		if (current == null || !sounds.isActive(current)) {
			current = next;
			next = null;
			if (current == null) {
				if (quietTicks > 0) { return true; }
				current = new Channel(layer, riding);
				current.mix(position, gain, pitch);
				sounds.play(current);
				return false;
			}
		}
		float progress = layer.progress(current.elapsed);
		current.mix(position, gain * outgoing(progress), pitch);
		if (current.elapsed < layer.duration - layer.overlap) { return false; }
		boolean start = next == null || !sounds.isActive(next);
		if (start) { next = new Channel(layer, riding); }
		next.mix(position, gain * incoming(progress), pitch);
		if (start) { sounds.play(next); }
		if (progress >= 1) {
			current.finish();
			current = next;
			next = null;
		}
		return false;
	}

	private static class Channel extends AbstractTickableSoundInstance {
		private final float variation;
		private float elapsed;

		Channel(Layer layer, boolean riding) {
			super(layer.event.get(), layer.category, RandomSource.create());
			attenuation = riding ? Attenuation.NONE : Attenuation.LINEAR;
			relative = riding;
			variation = 0.97F + random.nextFloat() * 0.06F;
		}

		void mix(Vec3 position, float gain, float frequency) {
			if (!relative) {
				x = position.x;
				y = position.y;
				z = position.z;
			}
			volume = gain;
			pitch = frequency * variation;
		}

		@Override public boolean canStartSilent() { return true; }
		@Override public void tick() { elapsed += pitch; }
		void finish() { stop(); }
	}
}
