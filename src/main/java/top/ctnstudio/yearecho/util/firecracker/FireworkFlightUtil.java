package top.ctnstudio.yearecho.util.firecracker;

import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;

public class FireworkFlightUtil {
	public static Quaternionf aim(Vec3 direction) {
		Vec3 unit = direction.normalize();
		return new Quaternionf().rotationTo(0.0F, 1.0F, 0.0F, (float) unit.x, (float) unit.y, (float) unit.z);
	}

	public static Vec3 direction(Quaternionfc rotation) {
		Vector3f forward = rotation.transform(new Vector3f(0.0F, 1.0F, 0.0F));
		return new Vec3(forward.x, forward.y, forward.z).normalize();
	}

	public static Vec3 accelerate(Vec3 direction, Vec3 velocity, double acceleration, double maxSpeed) {
		double axialSpeed = velocity.dot(direction);
		return velocity.add(direction.scale(Math.min(axialSpeed + acceleration, maxSpeed) - axialSpeed));
	}

	public static Vec3 exhaust(Vec3 direction, double speed) {
		return direction.scale(-speed);
	}
}
