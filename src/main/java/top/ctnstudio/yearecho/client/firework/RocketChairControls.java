package top.ctnstudio.yearecho.client.firework;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.joml.Quaternionf;
import top.ctnstudio.yearecho.world.entity.firework.RocketChairEntity;
import top.ctnstudio.yearecho.network.serverbound.RocketChairInputPayload;

import java.util.function.Consumer;

class RocketChairControls {
	// 单独累计座舱俯仰，原版玩家的旋转数据仍遵守上下 90 度限制。
	private static float viewPitch;
	private static RocketChairEntity mounted;
	private static float fov, oldFov;

	static void tick(Consumer<RocketChairInputPayload> send) {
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
		if (mc.isPaused()) {
			return;
		}

		viewPitch = pitch(chair, player.getXRot());
		mounted = chair;
		var keys = mc.options;
		boolean exit = keys.keyShift.isDown();
		var input = new RocketChairInputPayload(player.getYRot(), viewPitch, keys.keyJump.isDown(), exit);
		if (!exit) {
			chair.control(input);
		}
		send.accept(input);
		oldFov = fov;
		fov = Mth.lerp(0.22F, fov, Math.min(14, chair.boost() * 9 + Math.max(0, chair.heat() - 50) * 0.07F));
	}

	static void turn(Player player, RocketChairEntity chair, float delta) {
		viewPitch = Mth.wrapDegrees(pitch(chair, player.getXRot()) + delta);
		mounted = chair;
	}

	static float pitch(RocketChairEntity chair, float fallback) {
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

	static Quaternionf cockpitRotation(Player player, RocketChairEntity chair, float partial) {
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

	static boolean riding() {
		return mounted != null;
	}

	static float fov(float partial) {
		return Mth.lerp(partial, oldFov, fov);
	}
}
