package top.ctnstudio.yearecho.client.decoration;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import top.ctnstudio.yearecho.client.effect.IgnitionSparks;
import top.ctnstudio.yearecho.client.effect.firecracker.FirecrackerEffects;
import top.ctnstudio.yearecho.world.item.decoration.IncenseItem;
import top.ctnstudio.yearecho.world.item.firework.LongFireworkTubeItem;
import top.ctnstudio.yearecho.world.item.firecracker.FirecrackerItem;
import top.ctnstudio.yearecho.world.item.firecracker.SparklerItem;
import top.ctnstudio.yearecho.common.resource.ModParticleEffects;
import top.ctnstudio.yearecho.network.clientbound.FirecrackerBurstPayload.Style;
import top.ctnstudio.yearecho.network.clientbound.HeldTubeLaunchPayload;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import top.ctnstudio.yearecho.registry.YearEchoItems;

import java.util.Map;
import java.util.WeakHashMap;

public class HeldEffects {
	private static final Map<Player, TubeMouth[]> TUBE_MOUTHS = new WeakHashMap<>();
	private static final Map<Player, long[]> LAST_EMISSION = new WeakHashMap<>();
	private static final Map<Player, long[]> LAST_RECOIL = new WeakHashMap<>();

	public static void pose(ModelPart arm, ItemStack stack, boolean left, float time, float pitch) {
		if (stack.is(YearEchoItems.FIRECRACKER_CHAIN.get())) {
			arm.xRot = (float) Math.toRadians(-90.0F + pitch * 0.25F);
			arm.yRot = 0;
			arm.zRot = 0;
			return;
		}
		if (stack.getItem() instanceof LongFireworkTubeItem) {
			arm.xRot = (float) Math.toRadians(pitch - 90.0F);
			arm.yRot = left ? -0.06F : 0.06F;
			arm.zRot = 0;
			return;
		}
		if (!(stack.getItem() instanceof SparklerItem) && !(stack.getItem() instanceof IncenseItem)) {
			return;
		}
		float wave = SparklerItem.isLit(stack) ? (float) Math.sin(time * 0.15F) : 0;
		arm.xRot = -1.25F + wave * 0.11F;
		arm.yRot = (left ? -1 : 1) * (0.12F + wave * 0.23F);
	}

	public static boolean matchesView(CameraType camera, boolean localCamera, boolean firstPersonPass) {
		return firstPersonPass == (localCamera && camera.isFirstPerson());
	}

	public static boolean matchesView(Minecraft minecraft, Player player, boolean firstPersonPass) {
		boolean localCamera = player == minecraft.player && minecraft.getCameraEntity() == player;
		return matchesView(minecraft.options.getCameraType(), localCamera, firstPersonPass);
	}

	public static boolean thirdPerson(Player player, ItemStack stack, HumanoidArm arm, PoseStack poses,
	                                  MultiBufferSource buffers, int light) {
		if (stack.is(YearEchoItems.FIRECRACKER_CHAIN.get())) {
			poses.translate(0.0, -0.1875, 0.09375);
			var tip = SparklerModel.chain.render(player, arm, false, poses, buffers, light);
			if (stack.has(YearEchoDataComponents.FUSE)) {
				emit(player, arm, tip, Effect.CRACKER);
			}
			return true;
		}
		if (stack.getItem() instanceof LongFireworkTubeItem) {
			int side = arm == HumanoidArm.LEFT ? -1 : 1;
			poses.translate(-side / 16.0, -2.0 / 16, 10.0 / 16);
			poses.mulPose(Axis.YP.rotationDegrees(-180));
			poses.mulPose(Axis.XP.rotationDegrees(90));
			poses.translate(-side * 0.025, -0.34, -0.215);
			poses.scale(1.0F, 1.18F, 1.0F);
			SparklerModel.drawTube(stack, player.level().getGameTime(), Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true),
					poses, buffers, light);
			tubeMouth(player, arm, poses, false);
			return true;
		}
		boolean sparkler = stack.getItem() instanceof SparklerItem;
		if (sparkler || stack.getItem() instanceof IncenseItem) {
			poses.translate(0, 5.0F / 16, 1.0F / 16);
			poses.scale(0.85F, 0.85F, 0.85F);
			var tip = SparklerModel.render(stack, player.level().getGameTime(), poses, buffers, light);
			if (SparklerItem.isLit(stack) || IncenseItem.isLit(stack)) {
				emit(player, arm, tip, sparkler ? Effect.FIREWORK_SPARKLER : Effect.INCENSE);
			}
			return true;
		}
		if (!stack.has(YearEchoDataComponents.FUSE.get())) {
			return false;
		}
		Vector3f tip;
		if (stack.is(YearEchoItems.FIRECRACKER_LARGE.get())) {
			tip = new Vector3f(0, 0.25F + 0.375F * 7 / 16, 0);
		} else {
			if (stack.getItem() instanceof FirecrackerItem) {
				tip = new Vector3f(0.55F * 4.5F / 16, (3 + 0.55F * 6.5F) / 16, 1.0F / 16);
			} else {
				return false;
			}
		}
		poses.last().pose().transformPosition(tip);
		emit(player, arm, tip, Effect.CRACKER);
		return false;
	}

	static Vec3 worldPoint(Vector3f tip) {
		var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
		// 保留手部投影，世界坐标只对视图空间的偏移做相机正旋转。
		Vector3f offset = camera.rotation().transform(RenderSystem.getModelViewMatrix().transformPosition(tip));
		return camera.getPosition().add(offset.x, offset.y, offset.z);
	}

	public static void launchTube(HeldTubeLaunchPayload payload) {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null || !(client.level.getEntity(payload.playerId()) instanceof Player player)) {
			return;
		}
		TubeMouth[] mouths = TUBE_MOUTHS.get(player);
		if (mouths == null) {
			return;
		}
		HumanoidArm arm = payload.offhand() ? player.getMainArm().getOpposite() : player.getMainArm();
		TubeMouth mouth = mouths[arm.ordinal()];
		if (mouth == null || client.level.getGameTime() - mouth.tick() > 2
				|| !matchesView(client, player, mouth.firstPerson())) {
			return;
		}
		if (mouth.firstPerson() && player instanceof LocalPlayer local) {
			LAST_RECOIL.computeIfAbsent(player, ignored -> new long[]{-10, -10})[arm.ordinal()] = player.tickCount;
			FirstPersonParticleManager.stopEffect(arm, ModParticleEffects.FIREWORK_LAUNCH_SPARK);
			FirstPersonParticleManager.syncEmitter(local, arm, ModParticleEffects.FIREWORK_LAUNCH_SPARK,
					mouth.position(), 0.35F, null, false);
			return;
		}
		FirecrackerEffects.burst(client.level, mouth.position(), Style.TUBE_LAUNCH);
	}

	static float recoil(Player player, HumanoidArm arm, float partialTick) {
		long[] last = LAST_RECOIL.get(player);
		if (last == null) {
			return 0;
		}
		float t = player.tickCount - last[arm.ordinal()] + partialTick;
		return PyroVisuals.handRecoil(t);
	}

	static void tubeMouth(Player player, HumanoidArm arm, PoseStack poses, boolean firstPerson) {
		Vector3f tip = SparklerModel.tubeMouth(poses);
		if (!firstPerson) {
			emit(player, arm, tip, Effect.TUBE);
			return;
		}
		Vec3 worldTip = worldPoint(tip);
		var mouths = TUBE_MOUTHS.computeIfAbsent(player, ignored -> new TubeMouth[2]);
		mouths[arm.ordinal()] = new TubeMouth(worldTip, player.level().getGameTime(), true);
		var stack = arm == player.getMainArm() ? player.getMainHandItem() : player.getOffhandItem();
		if (stack.has(YearEchoDataComponents.FUSE) && player instanceof LocalPlayer local) {
			FirstPersonParticleManager.syncEmitter(local, arm, ModParticleEffects.FIREWORK_LAUNCH_SPARK,
					worldTip, 0.35F, poses, false);
		}
	}

	private static void emit(Player player, HumanoidArm arm, Vector3f tip, Effect effect) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.isPaused() || minecraft.level != player.level() || !matchesView(minecraft, player, false)) {
			return;
		}
		if (player == minecraft.player && minecraft.screen != null) {
			return;
		}
		var camera = minecraft.gameRenderer.getMainCamera();
		Vec3 position = camera.getPosition().add(tip.x, tip.y, tip.z);
		if (player.distanceToSqr(position) > 16) {
			return;
		}
		long now = player.level().getGameTime();
		// 末发会消耗手中的物品栈，因此要保留上一帧渲染时的炮口位置。
		if (effect == Effect.TUBE) {
			TubeMouth[] mouths = TUBE_MOUTHS.computeIfAbsent(player, ignored -> new TubeMouth[2]);
			mouths[arm.ordinal()] = new TubeMouth(position, now, false);
			return;
		}
		long[] last = LAST_EMISSION.computeIfAbsent(player, ignored -> new long[]{-1, -1});
		if (last[arm.ordinal()] == now) {
			return;
		}
		last[arm.ordinal()] = now;
		if (effect == Effect.INCENSE) {
			var flame = minecraft.particleEngine.createParticle(ParticleTypes.FLAME, position.x, position.y, position.z, 0, 0, 0);
			if (flame != null) {
				flame.scale(0.75F);
			}
			if (now % 4 == 0) {
				var smoke = minecraft.particleEngine.createParticle(ParticleTypes.SMOKE, position.x, position.y, position.z, 0, 0.01, 0);
				if (smoke != null) {
					smoke.scale(0.5F);
				}
			}
		} else {
			if (now % 2 == 0) {
				if (effect == Effect.FIREWORK_SPARKLER) {
					IgnitionSparks.emitSparkler(player.level(), position);
				} else {
					IgnitionSparks.emit(player.level(), position);
				}
			}
		}
	}

	static void clear() {
		TUBE_MOUTHS.clear();
		LAST_RECOIL.clear();
		LAST_EMISSION.clear();
	}

	private enum Effect {INCENSE, FIREWORK_SPARKLER, CRACKER, TUBE}

	private record TubeMouth(Vec3 position, long tick, boolean firstPerson) {
	}
}
