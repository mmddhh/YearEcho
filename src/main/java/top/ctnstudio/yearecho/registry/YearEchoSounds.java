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
	public static final List<Supplier<SoundEvent>> GUZHENG = registerScale("guzheng", 2, 3);
	public static final List<Supplier<SoundEvent>> DIZI = registerScale("dizi", 4, 3);
	public static final List<Supplier<SoundEvent>> DIZI_FAST = registerScale("dizi_fast", 4, 3);
	public static final List<Supplier<SoundEvent>> SUONA = registerScale("suona", 4, 3);
	public static final List<Supplier<SoundEvent>> ERHU_LONG = registerScale("erhu_sus", 3, 3);
	public static final List<Supplier<SoundEvent>> ERHU_SHORT = registerScale("erhu_stac", 3, 3);
	public static final Supplier<SoundEvent> DALUO = register("daluo.hit");
	public static final List<Supplier<SoundEvent>> XIAOLUO = List.of(register("xiaoluo.low"), register("xiaoluo.high"));
	public static final List<Supplier<SoundEvent>> NAOBO = List.of(register("naobo.low"), register("naobo.high"));

	private static List<Supplier<SoundEvent>> registerScale(String name, int first, int count) {
		List<Supplier<SoundEvent>> samples = new ArrayList<>();
		for (int octave = first; octave < first + count; octave++) {
			for (char note : "cdefgab".toCharArray()) {
				samples.add(register(name + "." + note + octave));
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
