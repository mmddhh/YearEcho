package top.ctnstudio.yearecho.client.decoration;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4x3f;
import org.joml.Vector3f;
import org.mesdag.particlestorm.particle.ParticleEmitter;

public final class FirstPersonParticleEmitter extends ParticleEmitter {
	final HumanoidArm arm;
	private final LocalPlayer player;
	long lastTouched;

	FirstPersonParticleEmitter(LocalPlayer player, HumanoidArm arm, ResourceLocation effect, float scale) {
		super(player.level(), Vec3.ZERO, effect);
		this.player = player;
		this.arm = arm;
		setLocalSpace(new Matrix4x3f().scaling(scale), false);
	}

	void follow(Vector3f tip) {
		// 手部姿态已按当前帧插值，无需再次插值。
		posO = pos = new Vec3(tip);
		lastTouched = level.getGameTime();
	}

	@Override
	public Vec3 getPosition() {
		// ParticleStorm 以玩家位置检查距离，局部空间渲染则直接读取 pos 和 posO。
		return player.position();
	}
}
