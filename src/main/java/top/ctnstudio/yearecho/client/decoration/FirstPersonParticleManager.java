package top.ctnstudio.yearecho.client.decoration;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.Tesselator;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.mesdag.particlestorm.api.IMolangParticleInstance;
import org.mesdag.particlestorm.api.IntAllocator;
import org.mesdag.particlestorm.particle.MolangParticleManager;
import top.ctnstudio.yearecho.common.resource.ModParticleEffects;
import top.ctnstudio.yearecho.mixin.client.ParticleAccessor;
import top.ctnstudio.yearecho.mixin.client.ParticleEngineInvoker;

import java.util.ArrayList;
import java.util.Arrays;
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
	private static final long[] LAST_TIP = {-1, -1};
	private static final List<IncenseParticle> INCENSE = new ArrayList<>();
	private static final HandCamera INCENSE_CAMERA = new HandCamera();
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

	static void emitTip(LocalPlayer player, HumanoidArm arm, Vector3f tip, boolean sparkler) {
		var minecraft = Minecraft.getInstance();
		long now = player.level().getGameTime();
		if (minecraft.isPaused() || LAST_TIP[arm.ordinal()] == now) {
			return;
		}
		LAST_TIP[arm.ordinal()] = now;
		if (sparkler) {
			if (now % 2 == 0) {
				var emitter = new FirstPersonParticleEmitter(player, arm, ModParticleEffects.HAND_IGNITION_SPARK, 0.64F);
				emitter.follow(tip);
				emitter.getVars().setValue("variable.yearecho_size_reduction", instance -> 0.5F);
				MANAGER.addEmitter(emitter);
			}
			return;
		}
		// 只调用原版工厂，不加入世界队列。以眼睛为光照采样原点，绘制时抵消该偏移。
		var factory = (ParticleEngineInvoker) minecraft.particleEngine;
		Vec3 origin = player.getEyePosition();
		Vec3 position = origin.add(tip.x, tip.y, tip.z);
		incense(factory, ParticleTypes.FLAME, origin, position, 0, 0.75F);
		if (now % 4 == 0) {
			incense(factory, ParticleTypes.SMOKE, origin, position, 0.01, 0.5F);
		}
	}

	private static void incense(ParticleEngineInvoker factory, SimpleParticleType type, Vec3 origin, Vec3 position, double vy, float scale) {
		var particle = factory.yearecho$makeParticle(type, position.x, position.y, position.z, 0, vy, 0);
		if (particle != null) {
			((ParticleAccessor) particle).yearecho$setPhysics(false);
			INCENSE.add(new IncenseParticle(particle.scale(scale), origin));
		}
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
		INCENSE.removeIf(entry -> {
			entry.particle.tick();
			return !entry.particle.isAlive();
		});
	}

	public static void renderHandParticles(LightTexture light, TextureManager textures, float partialTick) {
		var minecraft = Minecraft.getInstance();
		if (minecraft.player == null || !HeldEffects.matchesView(minecraft, minecraft.player, true)
				|| (INCENSE.isEmpty() && MANAGER.totalParticleCount() == 0)) {
			return;
		}
		// GameRenderer 将手部变换分别放在姿态栈和模型视图栈中。
		// 挂点已包含两部分变换，此处只保留手部投影和深度，避免重复变换。
		var matrices = RenderSystem.getModelViewStack();
		matrices.pushMatrix().identity();
		RenderSystem.applyModelViewMatrix();
		RenderSystem.enableDepthTest();
		try {
			if (!INCENSE.isEmpty()) {
				light.turnOnLightLayer();
				var builder = ParticleRenderType.PARTICLE_SHEET_OPAQUE.begin(Tesselator.getInstance(), textures);
				RenderSystem.setShader(GameRenderer::getParticleShader);
				for (var entry : INCENSE) {
					INCENSE_CAMERA.moveTo(entry.origin);
					entry.particle.render(builder, INCENSE_CAMERA, partialTick);
				}
				BufferUploader.drawWithShader(builder.buildOrThrow());
			}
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
		INCENSE.clear();
		Arrays.fill(LAST_TIP, -1);
		owner = null;
		LighterHandAnimator.clear();
	}

	public static void clear() {
		clearHands();
		HeldEffects.clear();
	}

	private record IncenseParticle(Particle particle, Vec3 origin) {
	}

	private static final class HandCamera extends Camera {
		void moveTo(Vec3 origin) {
			setPosition(origin);
		}
	}
}
