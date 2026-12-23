package top.ctnstudio.yearecho.api.physics;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;

public interface IPhysicsBody {
	static Quaternionf interpolateRotation(@Nullable Quaternionf previous, @Nullable Quaternionf current, float partialTick) {
		if (previous == null || current == null) {
			return new Quaternionf();
		}
		return previous.slerp(current, partialTick, new Quaternionf());
	}

	float getBbHeight();

	Quaternionf getPhysicsRotation(float partialTick);

	void setAngularVelocity(float pitch, float yaw, float roll);

	void setDeltaMovement(Vec3 velocity);

	void setAirborne(boolean airborne);

	Level level();

	boolean applyBlastImpulse(BlastField field, float upwardScale, float spinScale);

	default boolean applyBlastImpulse(Vec3 blastPos, float power, float upwardScale, float spinScale) {
		return applyBlastImpulse(new BlastField(level(), blastPos, power, 1.0F), upwardScale, spinScale);
	}

	default void launchWithSpin(Vec3 velocity, RandomSource random, float spread) {
		setDeltaMovement(velocity);
		setAirborne(true);
		setAngularVelocity((random.nextFloat() - 0.5F) * spread,
				(random.nextFloat() - 0.5F) * 24.0F, (random.nextFloat() - 0.5F) * spread);
	}
}
