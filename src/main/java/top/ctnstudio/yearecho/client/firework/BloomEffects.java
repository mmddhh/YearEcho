package top.ctnstudio.yearecho.client.firework;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.SimpleAnimatedParticle;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.api.firework.BloomPattern;
import top.ctnstudio.yearecho.api.firework.FireworkProgram;
import top.ctnstudio.yearecho.api.firework.FireworkProgram.Shot;
import top.ctnstudio.yearecho.client.effect.firecracker.FirecrackerEffects;
import top.ctnstudio.yearecho.client.effect.firework.FireworkEffects;
import top.ctnstudio.yearecho.common.firework.ShowItems;
import top.ctnstudio.yearecho.registry.YearEchoSounds;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

@EventBusSubscriber(modid = YearEcho.MOD_ID, value = Dist.CLIENT)
public final class BloomEffects {
	private static final Deque<BloomEffects> ACTIVE = new ArrayDeque<>();
	private final Level world;
	private final Vec3 center;
	private final Vec3 right;
	private final Vec3 forward;
	private final Shot shot;
	private int age;

	private BloomEffects(Level world, Vec3 center, Shot shot) {
		this.world = world;
		this.center = center;
		this.shot = shot;
		var eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
		var delta = eye.subtract(center);
		forward = delta.horizontalDistanceSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : new Vec3(delta.x, 0, delta.z).normalize();
		right = new Vec3(-forward.z, 0, forward.x);
	}

	public static void physical(Entity rocket, ItemStack stack) {
		var level = rocket.level();
		FirecrackerEffects.rocketBurst(level, rocket.position());
		level.playLocalSound(rocket.getX(), rocket.getY(), rocket.getZ(), YearEchoSounds.FIREWORK_BURST.get(),
				SoundSource.AMBIENT, 1.0F, 1, true);
		var program = FireworkProgram.decode(ShowItems.data(stack));
		var fireworks = ShowItems.inherited(stack);
		List<FireworkExplosion> stars = fireworks == null ? List.of() : fireworks.explosions();
		if (program != null && !program.shot(0).usesVanillaBloom()) {
			start(level, rocket.position(), program.shot(0));
			if (stars.size() <= 1) { return; }
			stars = stars.subList(1, stars.size());
		}
		FireworkEffects.stars(level, rocket.position(), rocket.getDeltaMovement(), stars);
	}

	public static void start(Level world, Vec3 center, Shot shot) {
		if (ACTIVE.size() >= 32) {
			ACTIVE.removeFirst();
		}
		ACTIVE.addLast(new BloomEffects(world, center, shot));
	}

	@SubscribeEvent
	public static void tick(ClientTickEvent.Post event) {
		Minecraft client = Minecraft.getInstance();
		if (ACTIVE.isEmpty()) {
			return;
		}
		if (client.level == null) {
			ACTIVE.clear();
			return;
		}
		if (client.isPaused()) {
			return;
		}
		int budget = 960 / ACTIVE.size();
		ACTIVE.removeIf(bloom -> bloom.world != client.level || bloom.draw(budget));
	}

	private boolean draw(int budget) {
		double time = (double) ++age / shot.duration();
		int stride = Math.max(1, (shot.density() + budget - 1) / budget);
		for (int index = age % stride; index < shot.density(); index += stride) {
			if (!BloomPattern.visible(shot, index, time)) {
				continue;
			}
			Vec3 point = BloomPattern.point(shot, index, time);
			Vec3 pos = center.add(right.scale(point.x)).add(0, point.y, 0).add(forward.scale(point.z));
			int color = BloomPattern.color(shot, index, time);
			var spark = Minecraft.getInstance().particleEngine.createParticle(ParticleTypes.FIREWORK, pos.x, pos.y, pos.z, 0, 0, 0);
			if (spark instanceof SimpleAnimatedParticle star) {
				star.setColor(color);
				star.setLifetime(shot.trail() ? 8 : 3);
			}
		}
		if (age == shot.duration() && shot.flicker()) {
			world.playLocalSound(center.x, center.y, center.z,
					SoundEvents.FIREWORK_ROCKET_TWINKLE, SoundSource.AMBIENT, 1.875F, 1, true);
		}
		return age >= shot.duration();
	}
}
