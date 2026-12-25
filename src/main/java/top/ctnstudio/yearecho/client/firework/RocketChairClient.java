package top.ctnstudio.yearecho.client.firework;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Quaternionf;
import top.ctnstudio.yearecho.api.firework.FireworkProgram;
import top.ctnstudio.yearecho.api.firework.FireworkProgram.Shape;
import top.ctnstudio.yearecho.api.firework.FireworkProgram.Shot;
import top.ctnstudio.yearecho.client.effect.firework.FireworkEffects;
import top.ctnstudio.yearecho.world.entity.firework.RocketChairEntity;
import top.ctnstudio.yearecho.common.firework.ShowItems;
import top.ctnstudio.yearecho.network.clientbound.RocketChairBloomPayload;
import top.ctnstudio.yearecho.network.serverbound.RocketChairInputPayload;
import top.ctnstudio.yearecho.registry.YearEchoSounds;

public class RocketChairClient {
	// 单独累计座舱俯仰，原版玩家的旋转数据仍遵守上下 90 度限制。
	private static float viewPitch;

	private static RocketChairEntity mounted;
	private static float fov, oldFov;

	public static void tick(ClientTickEvent.Pre event) {
		var mc = Minecraft.getInstance();
		var player = mc.player;
		if (player == null || !(player.getVehicle() instanceof RocketChairEntity chair)) {
			if (player != null && mounted != null && mounted.level() == player.level()) {
				leaveCockpit(player);
			}
			mounted = null;
			fov = oldFov = 0;
			return;
		}
		if (mc.isPaused()) { return; }

		viewPitch = pitch(chair, player.getXRot());
		mounted = chair;
		var keys = mc.options;
		boolean exit = keys.keyShift.isDown();
		var input = new RocketChairInputPayload(player.getYRot(), viewPitch, keys.keyJump.isDown(), exit);
		if (!exit) {
			chair.control(input);
		}
		PacketDistributor.sendToServer(input);
		oldFov = fov;
		fov = Mth.lerp(0.22F, fov, Math.min(14, chair.boost() * 9 + Math.max(0, chair.heat() - 50) * 0.07F));
	}

	public static void turn(Player player, RocketChairEntity chair, float delta) {
		viewPitch = Mth.wrapDegrees(pitch(chair, player.getXRot()) + delta);
		mounted = chair;
	}

	public static float pitch(RocketChairEntity chair, float fallback) {
		return mounted == chair ? viewPitch : fallback;
	}

	private static void leaveCockpit(Player player) {
		float angle = viewPitch;
		if (Math.abs(angle) > 90) {
			player.setYRot(player.getYRot() + 180);
			player.yRotO = player.getYRot();
			angle = Math.copySign(180 - Math.abs(angle), angle);
		}
		player.setXRot(angle);
		player.xRotO = angle;
	}

	public static Quaternionf cockpitRotation(Player player, RocketChairEntity chair, float partial) {
		float yaw = player.getViewYRot(partial);
		float pitch = pitch(chair, player.getViewXRot(partial));
		float strength = chair.impact() * 2.2F + Math.abs(chair.recoil(partial)) * 0.035F + (chair.heat() >= 80 ? 0.42F : 0);
		pitch += strength * Mth.sin((chair.tickCount + partial) * 2.6F);
		if (chair.mode() >= RocketChairEntity.OVERHEAT_SPIN) {
			float offset = Mth.wrapDegrees(yaw - chair.headingYaw(partial));
			return chair.attitude(partial).rotateY(Mth.PI - offset * Mth.DEG_TO_RAD).rotateX(-pitch * Mth.DEG_TO_RAD);
		}
		return new Quaternionf().rotationYXZ(Mth.PI - yaw * Mth.DEG_TO_RAD, -pitch * Mth.DEG_TO_RAD, 0);
	}

	public static void camera(ViewportEvent.ComputeCameraAngles event) {
		var client = Minecraft.getInstance();
		var player = client.player;
		if (player != null && client.getCameraEntity() == player && player.getVehicle() instanceof RocketChairEntity chair) {
			event.setPitch(pitch(chair, event.getPitch()));
		}
	}

	public static void fov(ViewportEvent.ComputeFov event) {
		if (mounted != null && !event.getCamera().isDetached() && event.usedConfiguredFov()) {
			event.setFOV(event.getFOV() + Mth.lerp((float) event.getPartialTick(), oldFov, fov));
		}
	}

	public static void animate(HumanoidModel<?> model, Player player, RocketChairEntity chair, float time) {
		float partial = time - player.tickCount;
		float lean = Mth.clamp(chair.bank(partial) / 10F, -1, 1);
		float g = Mth.clamp(chair.recoil(partial) / 20 + chair.boost() * 0.14F, 0, 1);
		model.body.xRot = -0.25F * g;
		model.body.zRot = -0.12F * lean;
		float pitch = (player.getViewXRot(partial) - chair.getViewXRot(partial)) * Mth.DEG_TO_RAD;
		float yaw = Mth.wrapDegrees(player.getViewYRot(partial) - chair.headingYaw(partial)) * Mth.DEG_TO_RAD;
		model.head.xRot = Mth.clamp(pitch - g * 0.28F, -0.7F, 0.7F);
		model.head.yRot = Mth.clamp(yaw + lean * 0.24F, -1, 1);
		model.hat.copyFrom(model.head);
		model.leftLeg.xRot = model.rightLeg.xRot = -1.41F - 0.24F * g;
		if (chair.heat() >= 85 || chair.mode() >= RocketChairEntity.OVERHEAT_SPIN) {
			float wave = Mth.sin(time * 1.25F);
			model.leftArm.xRot = -2.8F + wave * 0.55F;
			model.rightArm.xRot = -2.8F - wave * 0.55F;
			model.leftArm.zRot = -0.6F + wave * 0.4F;
			model.rightArm.zRot = 0.6F + wave * 0.4F;
			model.leftLeg.xRot += wave * 0.65F;
			model.rightLeg.xRot -= wave * 0.65F;
			return;
		}
		model.leftArm.xRot = -0.72F;
		model.leftArm.zRot = -0.24F;
		model.rightArm.xRot = -0.5F + 1.6F * g;
		model.rightArm.zRot = 0.15F + g * 0.65F;
	}

	public static void bloom(RocketChairBloomPayload packet) {
		var level = Minecraft.getInstance().level;
		var center = packet.position();
		var program = FireworkProgram.decode(ShowItems.data(packet.star()));
		var shot = program != null ? program.shot(0) : ShowItems.initial(packet.star());
		boolean large = packet.large();
		var shape = packet.star().isEmpty() ? Shape.CHRYSANTHEMUM : shot.shape();
		BloomEffects.start(level, center, new Shot(shape, shot.primary(), shot.secondary(), shot.fade(), shot.trail(), shot.flicker(),
				shot.flight(), shot.speed(), large ? 36 : 4, large ? 240 : 40, large ? 54 : 14, shot.trigger(), shot.action(), shot.pattern()));
		if (packet.star().isEmpty()) {
			BloomEffects.start(level, center, new Shot(Shape.STAR, FireworkProgram.GOLD, FireworkProgram.RED, FireworkProgram.GOLD,
					true, true, 2, 10, 20, 140, 40, shot.trigger(), shot.action(), shot.pattern()));
		} else {
			if (large) {
				FireworkEffects.stars(level, center, Vec3.ZERO, ShowItems.inherited(packet.star()).explosions());
			}
		}
		if (!large) {
			level.playLocalSound(center.x, center.y, center.z, YearEchoSounds.FIREWORK_BURST.get(),
					SoundSource.AMBIENT, 0.7F, 1.3F, true);
		}
	}
}
