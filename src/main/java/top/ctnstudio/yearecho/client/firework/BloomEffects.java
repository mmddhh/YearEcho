package top.ctnstudio.yearecho.client.firework;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.SimpleAnimatedParticle;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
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
import top.ctnstudio.yearecho.common.firework.ShowItems;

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
		FirecrackerEffects.rocketBurst(rocket.level(), rocket.position());
		var program = FireworkProgram.decode(ShowItems.data(stack));
		if (program != null && !program.shot(0).usesVanillaBloom()) {
			start(rocket, stack, program.shot(0));
			return;
		}
		var fireworks = ShowItems.inherited(stack);
		var movement = rocket.getDeltaMovement();
		rocket.level().createFireworks(rocket.getX(), rocket.getY(), rocket.getZ(), movement.x, movement.y, movement.z,
				fireworks == null ? List.of() : fireworks.explosions());
	}

	public static void start(Entity rocket, ItemStack stack, Shot shot) {
		var inherited = ShowItems.inherited(stack);
		if (inherited != null && inherited.explosions().size() > 1) {
			var extra = inherited.explosions().subList(1, inherited.explosions().size());
			var movement = rocket.getDeltaMovement();
			Minecraft.getInstance().level.createFireworks(rocket.getX(), rocket.getY(), rocket.getZ(), movement.x, movement.y, movement.z, extra);
		}
		start(rocket.level(), rocket.position(), shot);
		rocket.level().playLocalSound(rocket.getX(), rocket.getY(), rocket.getZ(), SoundEvents.FIREWORK_ROCKET_LARGE_BLAST,
				SoundSource.AMBIENT, 3, 1, true);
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
					SoundEvents.FIREWORK_ROCKET_TWINKLE, SoundSource.AMBIENT, 2, 1, true);
		}
		return age >= shot.duration();
	}
}
