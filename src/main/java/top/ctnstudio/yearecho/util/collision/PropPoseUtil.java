package top.ctnstudio.yearecho.util.collision;

import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;

public class PropPoseUtil {
	private static final float ALIGNED = 1.0F - 1.0E-6F;

	public static Quaternionf fromDegrees(float pitch, float yaw, float roll) {
		return new Quaternionf().rotationYXZ((float) Math.toRadians(yaw), (float) Math.toRadians(pitch),
				(float) Math.toRadians(roll));
	}

	public static Quaternionf nearestStableRotation(Quaternionfc rotation) {
		Vector3f vertical = rotation.transformInverse(new Vector3f(0.0F, 1.0F, 0.0F));
		Vector3f face = new Vector3f();
		if (Math.abs(vertical.y) >= Math.max(Math.abs(vertical.x), Math.abs(vertical.z))) {
			face.y = Math.copySign(1.0F, vertical.y);
		} else {
			if (Math.abs(vertical.x) >= Math.abs(vertical.z)) {
				face.x = Math.copySign(1.0F, vertical.x);
			} else {
				face.z = Math.copySign(1.0F, vertical.z);
			}
		}
		rotation.transform(face);
		if (face.y >= ALIGNED) {
			return new Quaternionf(rotation);
		}
		Quaternionf correction = new Quaternionf().rotationTo(face.x, face.y, face.z, 0.0F, 1.0F, 0.0F);
		return correction.mul(rotation).normalize();
	}
}
