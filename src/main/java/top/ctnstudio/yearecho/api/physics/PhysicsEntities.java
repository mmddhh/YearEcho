package top.ctnstudio.yearecho.api.physics;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.HitResult;

public class PhysicsEntities {
	public static boolean added(Entity entity) {
		return entity.isAddedToLevel();
	}

	public static boolean collidable(Entity entity, Entity mover) {
		return entity.canBeCollidedWith();
	}

	public static HitResult pick(Player player) {
		return player.pick(player.blockInteractionRange(), 1, false);
	}
}
