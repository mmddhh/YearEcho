package top.ctnstudio.yearecho.api.physics;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;

/** 实体向碰撞和爆炸结算提供的运动接口，位置和长度以格为单位。 */
public interface IPhysicsBody {
	/** 在前后两帧之间做球面插值，任一旋转缺失时返回单位四元数。 */
	static Quaternionf interpolateRotation(@Nullable Quaternionf previous, @Nullable Quaternionf current, float partialTick) {
		if (previous == null || current == null) {
			return new Quaternionf();
		}
		return previous.slerp(current, partialTick, new Quaternionf());
	}

	/** 返回实体碰撞箱高度。 */
	float getBbHeight();

	/** 按刻内进度读取刚体姿态。 */
	Quaternionf getPhysicsRotation(float partialTick);

	/** 设置绕三个轴的角速度，单位为度每游戏刻。 */
	void setAngularVelocity(float pitch, float yaw, float roll);

	/** 以格每游戏刻设置线速度。 */
	void setDeltaMovement(Vec3 velocity);

	/** 标记物体是否处于腾空状态。 */
	void setAirborne(boolean airborne);

	/** 返回用于碰撞查询和爆炸结算的所属世界。 */
	Level level();

	/** 应用共享爆炸场，分别缩放向上冲量和自旋，返回是否受力。 */
	boolean applyBlastImpulse(BlastField field, float upwardScale, float spinScale);

	/** 按世界坐标和爆炸强度构造局部爆炸场并施力。 */
	default boolean applyBlastImpulse(Vec3 blastPos, float power, float upwardScale, float spinScale) {
		return applyBlastImpulse(new BlastField(level(), blastPos, power, 1.0F), upwardScale, spinScale);
	}

	/** 按指定速度抛出刚体，并用给定随机源产生自旋。 */
	default void launchWithSpin(Vec3 velocity, RandomSource random, float spread) {
		setDeltaMovement(velocity);
		setAirborne(true);
		setAngularVelocity((random.nextFloat() - 0.5F) * spread,
				(random.nextFloat() - 0.5F) * 24.0F, (random.nextFloat() - 0.5F) * spread);
	}
}
