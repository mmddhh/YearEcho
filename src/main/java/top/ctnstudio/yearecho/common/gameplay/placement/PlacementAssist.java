package top.ctnstudio.yearecho.common.gameplay.placement;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import top.ctnstudio.yearecho.world.entity.firecracker.FlyingBasinEntity;
import top.ctnstudio.yearecho.world.entity.firework.FirecrackerChainEntity;
import top.ctnstudio.yearecho.world.entity.firework.FireworkCarrierEntity;
import top.ctnstudio.yearecho.world.entity.physics.PhysicsPropEntity;
import top.ctnstudio.yearecho.world.entity.projectile.firecracker.ThrownFirecracker;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;
import top.ctnstudio.yearecho.registry.YearEchoItems;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;
import top.ctnstudio.yearecho.common.collision.OrientedBox;
import top.ctnstudio.yearecho.util.firecracker.FuseIgnitionUtil;
import top.ctnstudio.yearecho.common.gameplay.placement.PropPlacement.Contact;

class PlacementAssist {
	static InteractionResult tryStandUpright(PhysicsPropEntity prop, Player player, InteractionHand hand) {
		if (hand != InteractionHand.MAIN_HAND || !player.getMainHandItem().isEmpty() || player.isShiftKeyDown()) {
			return InteractionResult.PASS;
		}
		if (!player.mayBuild() || player.isSpectator() || FuseIgnitionUtil.isIgniter(player.getOffhandItem())) {
			return InteractionResult.PASS;
		}
		if (!prop.isAlive() || prop.isAirborne() || !canReorient(prop)) {
			return InteractionResult.PASS;
		}

		if (prop.level() instanceof ServerLevel server && server.mayInteract(player, prop.blockPosition())) {
			standUpright(server, prop);
		}
		return InteractionResult.SUCCESS;
	}

	private static boolean canReorient(PhysicsPropEntity prop) {
		if (prop.isGlued() || prop.isPassenger() || prop.isVehicle()) {
			return false;
		}

		if (prop instanceof FireworkCarrierEntity carrier) {
			return !carrier.mounted() && !carrier.isIgnited();
		}
		if (prop instanceof ThrownFirecracker cracker) {
			return !cracker.isLit();
		}
		return !(prop instanceof FirecrackerChainEntity chain && chain.isBurning());
	}

	private static void standUpright(ServerLevel level, PhysicsPropEntity prop) {
		// 保持接地高度，先检查回正后的空间，避免长筒穿入天花板。
		OrientedBox current = EntityContactBoxes.at(prop);
		Vec3 half = current.halfExtents();
		Vec3 center = new Vec3(current.center().x, current.bounds().minY + half.y, current.center().z);
		AABB bounds = new AABB(center.subtract(half), center.add(half));
		if (!PropPlacement.fitsAt(level, prop, OrientedBox.fromAabb(bounds), 1)) {
			return;
		}

		double offset = prop instanceof FlyingBasinEntity basin ? EntityContactBoxes.basinOffsetZ(basin) : 0;
		prop.setDeltaMovement(Vec3.ZERO);
		prop.setAngularVelocity(0, 0, 0);
		prop.setPos(center.x, bounds.minY, center.z - offset);
		prop.setPhysicsRotation(new Quaternionf());
		if (prop instanceof FirecrackerChainEntity chain) {
			chain.resetChainBody();
		}
	}

	static @Nullable Contact tryCover(Player player, ItemStack stack, PhysicsPropEntity prop,
	                                           Contact contact, float partialTick) {
		if (!player.isShiftKeyDown() || !stack.is(YearEchoItems.IRON_BASIN.get())) {
			return null;
		}

		Contact target = basinTarget(player, contact, partialTick);
		if (target == null) {
			return null;
		}

		Level level = player.level();
		Vec3 eye = player.getEyePosition(partialTick);
		OrientedBox cover = PropPlacement.positionProp(prop, target, player, stack, eye);
		if (PropPlacement.fitsAt(level, prop, cover, partialTick)) {
			return target;
		}

		// 预览实体会复用，吸附受阻时恢复原始落点再走常规放置。
		PropPlacement.positionProp(prop, contact, player, stack, eye);
		return null;
	}

	private static @Nullable Contact basinTarget(Player player, Contact hit, float partialTick) {
		if (hit.support() instanceof ThrownFirecracker cracker) {
			return coverPoint(player, cracker, partialTick);
		}
		if (hit.support() != null || hit.normal().y < 0.99) {
			return null;
		}

		// 只吸附到盆口范围内、与准星落在同一地面上的鞭炮。
		double radius = YearEchoEntityTypes.BASIN_WIDTH / 32.0;
		double nearest = radius * radius;
		Contact selected = null;
		AABB area = new AABB(hit.point(), hit.point()).inflate(radius, 0.125, radius);
		for (var cracker : player.level().getEntitiesOfClass(ThrownFirecracker.class, area)) {
			OrientedBox body = EntityContactBoxes.at(cracker, partialTick);
			double distance = body.center().subtract(hit.point()).horizontalDistanceSqr();
			if (distance > nearest || Math.abs(body.bounds().minY - hit.point().y) > 0.125) {
				continue;
			}
			Contact candidate = coverPoint(player, cracker, partialTick);
			if (candidate != null) {
				selected = candidate;
				nearest = distance;
			}
		}
		return selected;
	}

	private static @Nullable Contact coverPoint(Player player, ThrownFirecracker cracker, float partialTick) {
		if (!PropPlacement.isSupportEntity(cracker) || cracker.isAirborne()) {
			return null;
		}

		OrientedBox body = EntityContactBoxes.at(cracker, partialTick);
		Vec3 top = new Vec3(body.center().x, body.bounds().maxY, body.center().z);
		Vec3 eye = player.getEyePosition(partialTick);
		double reach = PropPlacement.entityReach(player);
		BlockPos pos = BlockPos.containing(top);
		Level level = player.level();
		if (eye.distanceToSqr(top) > reach * reach || !level.hasChunkAt(pos) || !level.mayInteract(player, pos)) {
			return null;
		}

		BlockHitResult obstacle = level.clip(new ClipContext(eye, body.center(), ClipContext.Block.COLLIDER,
				ClipContext.Fluid.NONE, player));
		return obstacle.getType() == HitResult.Type.MISS ? new Contact(pos, top, PropPlacement.WORLD_UP, cracker) : null;
	}
}
