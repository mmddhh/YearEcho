package top.ctnstudio.yearecho.client.decoration;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.mesdag.particlestorm.api.IMolangParticleInstance;
import org.mesdag.particlestorm.api.IntAllocator;
import org.mesdag.particlestorm.particle.MolangParticleManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Queue;

public final class FirstPersonParticleManager {
	private static final MolangParticleManager MANAGER = new MolangParticleManager(new IntAllocator()) {
		@Override
		public int totalParticleCount() {
			// 瞬时发射器结束时，最后一批火星可能仍在渲染队列中。
			int count = 0;
			for (var particles : groupedParticles.values()) {
				count += particles.size();
			}
			return count;
		}
	};
	private static final List<FirstPersonParticleEmitter> ACTIVE = new ArrayList<>();
	private static final Camera CAMERA = new Camera();
	private static final Frustum FRUSTUM = new Frustum(new Matrix4f(), new Matrix4f().setOrtho(-4, 4, -4, 4, -4, 4));
	private static LocalPlayer owner;

	public static void addParticle(IMolangParticleInstance particle) {
		MANAGER.addParticle(particle);
	}

	public static Queue<IMolangParticleInstance> particles(FirstPersonParticleEmitter emitter) {
		return MANAGER.getParticlesForEmitter(emitter);
	}

	static void syncEmitter(LocalPlayer player, HumanoidArm arm, ResourceLocation effect, Vector3f tip, float scale) {
		// 按手臂和特效复用发射器，每帧只更新挂点，避免双手串位或重复生成粒子。
		for (var emitter : ACTIVE) {
			if (emitter.arm == arm && emitter.particleId.equals(effect) && !emitter.isRemoved()) {
				emitter.follow(tip);
				return;
			}
		}
		var emitter = new FirstPersonParticleEmitter(player, arm, effect, scale);
		emitter.follow(tip);
		ACTIVE.add(emitter);
		MANAGER.addEmitter(emitter);
	}

	static void stopHand(HumanoidArm arm) {
		for (var emitter : ACTIVE) {
			if (emitter.arm == arm) {
				emitter.remove();
			}
		}
	}

	static void stopEffect(HumanoidArm arm, ResourceLocation effect) {
		for (var emitter : ACTIVE) {
			if (emitter.arm == arm && emitter.particleId.equals(effect)) {
				emitter.remove();
			}
		}
	}

	public static void tick(Minecraft minecraft, LocalPlayer player) {
		HeldEffects.tick(minecraft);
		if (!HeldEffects.matchesView(minecraft, player, true)) {
			if (owner != null) {
				clearHands();
			}
			return;
		}
		if (owner != player) {
			clearHands();
			owner = player;
		}
		LighterHandAnimator.tick(player);
		long now = player.level().getGameTime();
		ACTIVE.removeIf(emitter -> {
			if (now - emitter.lastTouched > 2) {
				emitter.remove();
			}
			return emitter.isRemoved();
		});
		MANAGER.tick(minecraft, player);
	}

	public static void renderHandParticles(LightTexture light, TextureManager textures, float partialTick) {
		var minecraft = Minecraft.getInstance();
		if (minecraft.player == null || !HeldEffects.matchesView(minecraft, minecraft.player, true)
				|| MANAGER.totalParticleCount() == 0) {
			return;
		}
		// GameRenderer 将手部变换分别放在姿态栈和模型视图栈中。
		// 挂点已包含两部分变换，此处只保留手部投影和深度，避免重复变换。
		var matrices = RenderSystem.getModelViewStack();
		matrices.pushMatrix().identity();
		RenderSystem.applyModelViewMatrix();
		RenderSystem.enableDepthTest();
		try {
			MANAGER.renderParticles(light, textures, CAMERA, partialTick, FRUSTUM, type -> true);
		} finally {
			matrices.popMatrix();
			RenderSystem.applyModelViewMatrix();
			RenderSystem.depthMask(true);
			RenderSystem.defaultBlendFunc();
		}
	}

	private static void clearHands() {
		MANAGER.removeAll();
		ACTIVE.clear();
		owner = null;
		LighterHandAnimator.clear();
	}

	public static void clear() {
		clearHands();
		HeldEffects.clear();
	}
}
