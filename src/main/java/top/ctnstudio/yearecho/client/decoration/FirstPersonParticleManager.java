package top.ctnstudio.yearecho.client.decoration;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.PoseStack;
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
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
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
	private static final Vec3[] INCENSE_TIPS = new Vec3[2];
	private static LocalPlayer owner;

	public static void addParticle(IMolangParticleInstance particle) {
		MANAGER.addParticle(particle);
	}

	public static Queue<IMolangParticleInstance> particles(FirstPersonParticleEmitter emitter) {
		return MANAGER.getParticlesForEmitter(emitter);
	}

	static void syncEmitter(LocalPlayer player, HumanoidArm arm, ResourceLocation effect,
			Vec3 worldTip, float scale, @Nullable PoseStack poses, boolean inertia) {
		for (var emitter : ACTIVE) {
			if (emitter.arm == arm && emitter.particleId.equals(effect) && !emitter.isRemoved()) {
				emitter.follow(worldTip, poses);
				return;
			}
		}
		var emitter = new FirstPersonParticleEmitter(player, arm, effect, worldTip, scale, inertia);
		emitter.follow(worldTip, poses);
		ACTIVE.add(emitter);
		MANAGER.addEmitter(emitter);
	}

	static void emitTip(LocalPlayer player, HumanoidArm arm, Vec3 worldTip, boolean sparkler, PoseStack poses) {
		var minecraft = Minecraft.getInstance();
		long now = player.level().getGameTime();
		// 挂点按帧更新，只有出生频率按游戏刻限制。
		if (!sparkler) {
			INCENSE_TIPS[arm.ordinal()] = worldTip;
		}
		if (minecraft.isPaused() || LAST_TIP[arm.ordinal()] == now) {
			return;
		}
		LAST_TIP[arm.ordinal()] = now;
		if (sparkler) {
			if (now % 2 == 0) {
				var emitter = new FirstPersonParticleEmitter(player, arm, ModParticleEffects.HAND_IGNITION_SPARK,
						worldTip, 0.64F, false);
				emitter.follow(worldTip, poses);
				emitter.getVars().setValue("variable.yearecho_size_reduction", instance -> 0.5F);
				MANAGER.addEmitter(emitter);
			}
			return;
		}
		// 只调用原版工厂，粒子由手部队列独立更新、绘制。
		var factory = (ParticleEngineInvoker) minecraft.particleEngine;
		if (now % 6 == 0 && INCENSE.stream().filter(entry -> entry.arm == arm && entry.followPosition).count() < 2) {
			incense(factory, arm, ParticleTypes.FLAME, true, worldTip, 0, 0.55F);
		}
		if (now % 10 == 0) {
			incense(factory, arm, ParticleTypes.SMOKE, false, worldTip, 0.012, 0.42F);
		}
	}

	private static void incense(ParticleEngineInvoker factory, HumanoidArm arm, SimpleParticleType type,
			boolean followPosition, Vec3 position, double vy, float scale) {
		var particle = factory.yearecho$makeParticle(type, position.x, position.y, position.z, 0, vy, 0);
		if (particle != null) {
			((ParticleAccessor) particle).yearecho$setPhysics(false);
			INCENSE.add(new IncenseParticle(particle.scale(scale), arm, followPosition, position));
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
		if (minecraft.player == null || !HeldEffects.matchesView(minecraft, minecraft.player, true)) {
			return;
		}
		INCENSE.removeIf(entry -> entry.followPosition && INCENSE_TIPS[entry.arm.ordinal()] == null);
		if (INCENSE.isEmpty() && MANAGER.totalParticleCount() == 0) {
			Arrays.fill(INCENSE_TIPS, null);
			return;
		}
		// 两种粒子都自行减去相机位置。此处只应用逆旋转，沿用手部投影和已绘制模型的深度。
		Camera mainCamera = minecraft.gameRenderer.getMainCamera();
		Vec3 camPos = mainCamera.getPosition();
		var viewRotation = new Matrix4f().rotation(mainCamera.rotation().conjugate(new Quaternionf()));
		var handFrustum = new Frustum(viewRotation, RenderSystem.getProjectionMatrix());
		handFrustum.prepare(camPos.x, camPos.y, camPos.z);
		var matrices = RenderSystem.getModelViewStack();
		matrices.pushMatrix().set(viewRotation);
		try {
			RenderSystem.applyModelViewMatrix();
			RenderSystem.enableDepthTest();
			if (!INCENSE.isEmpty()) {
				light.turnOnLightLayer();
				var builder = ParticleRenderType.PARTICLE_SHEET_OPAQUE.begin(Tesselator.getInstance(), textures);
				RenderSystem.setShader(GameRenderer::getParticleShader);
				for (var entry : INCENSE) {
					if (entry.followPosition) {
						entry.follow(INCENSE_TIPS[entry.arm.ordinal()]);
					}
					entry.particle.render(builder, mainCamera, partialTick);
				}
				BufferUploader.drawWithShader(builder.buildOrThrow());
			}
			MANAGER.renderParticles(light, textures, mainCamera, partialTick, handFrustum, type -> true);
		} finally {
			Arrays.fill(INCENSE_TIPS, null);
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
		Arrays.fill(INCENSE_TIPS, null);
		Arrays.fill(LAST_TIP, -1);
		owner = null;
		LighterHandAnimator.clear();
	}

	public static void clear() {
		clearHands();
		HeldEffects.clear();
	}

	private static final class IncenseParticle {
		private final Particle particle;
		private final HumanoidArm arm;
		private final boolean followPosition;
		private Vec3 lastTip;

		private IncenseParticle(Particle particle, HumanoidArm arm, boolean followPosition, Vec3 tip) {
			this.particle = particle;
			this.arm = arm;
			this.followPosition = followPosition;
			this.lastTip = tip;
		}

		private void follow(Vec3 tip) {
			// 两个插值端点一起平移，保留火苗自身的微动，避免再插值一次手部位移。
			Vec3 delta = tip.subtract(lastTip);
			lastTip = tip;
			var access = (ParticleAccessor) particle;
			access.yearecho$setPreviousX(access.yearecho$previousX() + delta.x);
			access.yearecho$setPreviousY(access.yearecho$previousY() + delta.y);
			access.yearecho$setPreviousZ(access.yearecho$previousZ() + delta.z);
			Vec3 position = particle.getPos().add(delta);
			particle.setPos(position.x, position.y, position.z);
		}
	}
}
