package top.ctnstudio.yearecho.registry;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import top.ctnstudio.yearecho.YearEcho;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public final class YearEchoSounds {
	public static final DeferredRegister<SoundEvent> SOUNDS =
			DeferredRegister.create(Registries.SOUND_EVENT, YearEcho.MOD_ID);
	public static final Supplier<SoundEvent> IGNITE = register("ignite");
	public static final Supplier<SoundEvent> BURN = register("burn");
	public static final Supplier<SoundEvent> FIREWORK_SPARKLER = register("sparkler");
	public static final List<Supplier<SoundEvent>> GUZHENG = registerGuzheng();

	private static List<Supplier<SoundEvent>> registerGuzheng() {
		List<Supplier<SoundEvent>> samples = new ArrayList<>();
		for (int octave = 2; octave <= 4; octave++) {
			for (char note : "cdefgab".toCharArray()) {
				samples.add(register("guzheng." + note + octave));
			}
		}
		return List.copyOf(samples);
	}

	public static void ignite(ServerLevel level, Entity entity) {
		SoundSource channel = entity instanceof Player ? SoundSource.PLAYERS : SoundSource.BLOCKS;
		level.playSound(null, entity.getX(), entity.getY(), entity.getZ(), IGNITE.get(), channel, 0.85F, 1.0F);
	}

	public static void ignite(ServerLevel level, BlockPos position) {
		level.playSound(null, position, IGNITE.get(), SoundSource.BLOCKS, 0.85F, 1.0F);
	}

	public static void ignite(ServerLevel level, Vec3 origin) {
		level.playSound(null, origin.x, origin.y, origin.z, IGNITE.get(), SoundSource.BLOCKS, 0.85F, 1.0F);
	}

	private static Supplier<SoundEvent> register(String name) {
		return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(YearEcho.id(name)));
	}
}
