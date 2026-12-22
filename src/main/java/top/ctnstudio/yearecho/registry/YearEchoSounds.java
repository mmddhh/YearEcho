package top.ctnstudio.yearecho.registry;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredRegister;
import top.ctnstudio.yearecho.YearEcho;

import java.util.function.Supplier;

public final class YearEchoSounds {
	public static final DeferredRegister<SoundEvent> SOUNDS =
			DeferredRegister.create(Registries.SOUND_EVENT, YearEcho.MOD_ID);
	public static final Supplier<SoundEvent> IGNITE = register("ignite");
	public static final Supplier<SoundEvent> BURN = register("burn");
	public static final Supplier<SoundEvent> FIREWORK_SPARKLER = register("sparkler");
	public static final Supplier<SoundEvent> FIRECRACKER_POP = register("firecracker_pop");
	public static final Supplier<SoundEvent> FIRECRACKER_LARGE_BLAST = register("firecracker_large_blast");
	public static final Supplier<SoundEvent> FIRECRACKER_SNAP = register("firecracker_snap");
	public static final Supplier<SoundEvent> FIRECRACKER_STRING_POP = register("firecracker_string_pop");
	public static final Supplier<SoundEvent> FIREWORK_LAUNCH = register("firework_launch");
	public static final Supplier<SoundEvent> FIREWORK_BURST = register("firework_burst");
	public static final Supplier<SoundEvent> ROCKET_CHAIR_IGNITION = register("rocket_chair_ignition");
	public static final Supplier<SoundEvent> ROCKET_CHAIR_THRUST = register("rocket_chair_thrust");
	public static final Supplier<SoundEvent> ROCKET_CHAIR_BOOST = register("rocket_chair_boost");
	public static final Supplier<SoundEvent> ROCKET_CHAIR_OVERHEAT = register("rocket_chair_overheat");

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
