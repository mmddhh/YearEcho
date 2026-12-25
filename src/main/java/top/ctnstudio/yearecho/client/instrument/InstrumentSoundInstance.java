package top.ctnstudio.yearecho.client.instrument;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public class InstrumentSoundInstance extends AbstractTickableSoundInstance {
	private boolean stopped = false;
	@Nullable
	private final UUID trackPlayerId;

	public InstrumentSoundInstance(SoundEvent sound, Vec3 pos, boolean looping, @Nullable UUID trackPlayerId, float volume, float pitch) {
		super(sound, SoundSource.PLAYERS, RandomSource.create());
		this.x = pos.x;
		this.y = pos.y;
		this.z = pos.z;
		this.looping = looping;
		this.volume = volume;
		this.pitch = pitch;
		this.delay = 0;
		this.trackPlayerId = trackPlayerId;
	}

	public void stopPlaying() {
		stopped = true;
	}

	@Override
	public void tick() {
		if (stopped) {
			this.looping = false;
			this.stop();
			return;
		}
		if (trackPlayerId != null) {
			Minecraft mc = Minecraft.getInstance();
			if (mc.level != null) {
				Player p = mc.level.getPlayerByUUID(trackPlayerId);
				if (p != null) {
					this.x = p.getX();
					this.y = p.getY();
					this.z = p.getZ();
				}
			}
		}
	}
}
