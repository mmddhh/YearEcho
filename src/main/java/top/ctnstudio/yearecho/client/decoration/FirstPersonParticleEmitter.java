package top.ctnstudio.yearecho.client.decoration;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4x3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.mesdag.particlestorm.particle.MolangParticleManager;
import org.mesdag.particlestorm.particle.ParticleEmitter;

public class FirstPersonParticleEmitter extends ParticleEmitter {
	private static final float MAX_SLOPE = (float) Math.tan(0.55);
	final HumanoidArm arm;
	private final boolean inertia;
	private final float scale;
	private final Vector3f drag = new Vector3f();
	private final Quaternionf tiltRotation = new Quaternionf();
	private long lastFrame;
	long lastTouched;

	FirstPersonParticleEmitter(LocalPlayer player, HumanoidArm arm, ResourceLocation effect,
			Vec3 worldTip, float scale, boolean inertia) {
		super(player.level(), worldTip, effect);
		this.arm = arm;
		this.inertia = inertia;
		this.scale = scale;
		setLocalSpace(new Matrix4x3f().scaling(scale), false);
	}

	@Override
	public MolangParticleManager getManager() {
		return FirstPersonParticleManager.MANAGER;
	}

	@Override
	public void local2World(Vector3f vec, float partialTick) {
		// 未开启局部旋转时，惯性只倾斜运动轨迹，公告板仍面向相机。
		if (isLocalPosition() && !isLocalRotation()) {
			if (inertia) {
				vec.rotate(tiltRotation);
			}
			if (isLocalScale()) {
				vec.mul(getLocalSpaceScale());
			}
		}
		super.local2World(vec, partialTick);
	}

	void follow(Vec3 worldTip, @Nullable PoseStack poses) {
		var space = getLocalSpace();
		if (isLocalPosition() && isLocalRotation() && poses != null) {
			// 先剥离物品和骨骼的缩放，再把视图旋转变换到世界空间。
			var modelView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(poses.last().pose());
			var rotation = modelView.getUnnormalizedRotation(new Quaternionf());
			rotation.premul(Minecraft.getInstance().gameRenderer.getMainCamera().rotation()).normalize();
			space.rotation(rotation).scale(scale);
		} else {
			if (isLocalPosition() && inertia && !isLocalRotation()) {
				space.rotation(tilt(worldTip)).scale(scale);
			} else {
				space.scaling(scale);
			}
		}
		setLocalSpace(space, false);
		// 挂点已经按当前帧插值，下一帧计算气流时 pos 即上一帧的挂点。
		posO = pos = worldTip;
		lastTouched = level.getGameTime();
	}

	private Quaternionf tilt(Vec3 worldTip) {
		long now = Util.getNanos();
		float dt = Mth.clamp((now - lastFrame) * 1.0E-9F, 1F / 240, 0.1F);
		lastFrame = now;
		Vec3 delta = worldTip.subtract(pos);
		if (delta.lengthSqr() > 4) {
			drag.zero();
			return tiltRotation.identity();
		}
		var wind = delta.toVector3f().mul(-0.06F / dt);
		wind.y *= 0.5F;
		drag.lerp(wind, 1 - (float) Math.exp(-12 * dt));
		if (drag.lengthSquared() > 1) {
			drag.normalize();
		}
		// 垂直气流改变倾斜幅度，限制水平斜率，避免跳跃时翻转火苗。
		var direction = new Vector3f(drag.x, 0, drag.z);
		float up = Math.max(0.5F, 1 + drag.y);
		float limit = MAX_SLOPE * up;
		if (direction.lengthSquared() > limit * limit) {
			direction.normalize(limit);
		}
		direction.y = up;
		return tiltRotation.rotationTo(0, 1, 0, direction.x, direction.y, direction.z);
	}
}
