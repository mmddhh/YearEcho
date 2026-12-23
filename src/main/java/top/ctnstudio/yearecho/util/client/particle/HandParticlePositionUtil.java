package top.ctnstudio.yearecho.util.client.particle;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public class HandParticlePositionUtil {
	public static Vec3 position(
			Player player,
			InteractionHand hand,
			double forwardOffset, double verticalOffset, double sideOffset) {
		Vec3 forward = player.getViewVector(1.0F);
		Vec3 right = horizontalRight(forward);
		Vec3 center = player.getEyePosition().add(forward.scale(forwardOffset)).add(0, verticalOffset, 0);
		double mainSide = player.getMainArm() == HumanoidArm.RIGHT ? sideOffset : -sideOffset;
		double side = hand == InteractionHand.MAIN_HAND ? mainSide : -mainSide;
		return center.add(right.scale(side));
	}

	private static Vec3 horizontalRight(Vec3 forward) {
		Vec3 cross = forward.cross(new Vec3(0, 1, 0));
		return cross.lengthSqr() > 1.0E-6 ? cross.normalize() : new Vec3(1, 0, 0);
	}
}
