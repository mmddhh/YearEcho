package top.ctnstudio.yearecho.world.entity.physics;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import top.ctnstudio.yearecho.api.physics.IPhysicsBody;
import top.ctnstudio.yearecho.common.collision.OrientedBox;

/** 分节体只以一个实体参与调度，接触点和冲量归属命中的节。 */
public interface ISegmentedBody extends IPhysicsBody {
	int size();

	OrientedBox sectionBox(int index, float partial);

	boolean sectionMayIntersect(int index, AABB swept);

	Vec3 sectionTravel(int index);

	Vec3 sectionVelocity(int index);

	double inverseMass(int index);

	void applyContact(int index, Vec3 correction, Vec3 impulse);

	void finishContacts();

	boolean isPhysicsSleeping();

	void wakePhysics();
}
