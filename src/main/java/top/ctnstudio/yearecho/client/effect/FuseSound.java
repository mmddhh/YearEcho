package top.ctnstudio.yearecho.client.effect;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import top.ctnstudio.yearecho.registry.YearEchoSounds;

import java.util.Map;
import java.util.WeakHashMap;

public final class FuseSound extends AbstractTickableSoundInstance {
	private static final Map<Object, FuseSound> FUSES = new WeakHashMap<>();
	private static final Map<Object, FuseSound> SPARKLERS = new WeakHashMap<>();
	private int remaining;

	private FuseSound(boolean sparkler) {
		super(sparkler ? YearEchoSounds.FIREWORK_SPARKLER.get() : YearEchoSounds.BURN.get(), SoundSource.BLOCKS, RandomSource.create());
		looping = true;
		volume = sparkler ? 0.55F : 0.38F;
	}

	public static void sustain(Object source, Vec3 position, boolean sparkler) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.player.distanceToSqr(position) > 256.0) {
			return;
		}
		Map<Object, FuseSound> sounds = sparkler ? SPARKLERS : FUSES;
		FuseSound sound = sounds.get(source);
		boolean start = sound == null || sound.isStopped();
		if (start) {
			sound = new FuseSound(sparkler);
			sounds.put(source, sound);
		}
		sound.x = position.x;
		sound.y = position.y;
		sound.z = position.z;
		sound.remaining = 4;
		if (start) {
			client.getSoundManager().play(sound);
		}
	}

	@Override
	public void tick() {
		if (--remaining <= 0) {
			stop();
		}
	}
}
