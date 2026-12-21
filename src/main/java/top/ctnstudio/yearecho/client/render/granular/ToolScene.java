package top.ctnstudio.yearecho.client.render.granular;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import top.ctnstudio.yearecho.client.decoration.BasinHeadwear;
import top.ctnstudio.yearecho.common.entity.firecracker.FlyingBasinEntity;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainBlock;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainCell;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainMessage;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainSnapshot;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainSync;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainTool;
import top.ctnstudio.yearecho.common.gameplay.granular.SweepPath;
import top.ctnstudio.yearecho.registry.YearEchoItems;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static top.ctnstudio.yearecho.client.render.granular.GrainEnvironment.BRUSH;
import static top.ctnstudio.yearecho.client.render.granular.GrainEnvironment.Box;
import static top.ctnstudio.yearecho.client.render.granular.GrainEnvironment.VESSEL;

/**
 * 工具外观、容器壁和换手时使用的开口位置取自同一姿态。
 */
final class ToolScene {
	static final int STORE = 1, RESTORE = 2, EMPTY = 3, PROTECT = 4;
	final List<Box> boxes = new ArrayList<>();
	final List<Change> changes = new ArrayList<>();
	final Map<Integer, Vessel> vessels = new HashMap<>();
	private final Map<Integer, Vec3[]> grips = new HashMap<>();
	private final Map<Integer, Vessel> previous = new HashMap<>();
	private final Map<Integer, Float> tilt = new HashMap<>();
	private final Map<Integer, Stroke> strokes = new HashMap<>();
	private final List<Box> blasts = new ArrayList<>();
	private final Set<Integer> empty = new HashSet<>();
	private final Map<Integer, Blade> blades = new HashMap<>();
	private double lastTime;

	static Vec3 heldCenter(Vec3 grip, Quaternionf rotation, boolean pan) {
		// 渲染与碰撞共用同一原点，簸箕取柄端，铁盆取靠近玩家的盆沿。
		Vec3 local = pan ? new Vec3(0, 3 - 2.1, 19 - 7) : new Vec3(0, 5.4 - 3, 6.5);
		return grip.subtract(new Vec3(rotation.transform(local.scale(1. / 16).toVector3f())));
	}

	private static boolean transition(Vessel a, Vessel b, float elapsed) {
		if (a.kind != b.kind || a.target != b.target) {
			return true;
		}
		if (b.held.isEmpty()) {
			return a.center.distanceToSqr(b.center) > .36;
		}
		// 姿态大幅跳变时，盆沿可能在一帧内跨过颗粒，因此只移动原本就在盆内的颗粒。
		double limit = Math.clamp(.28 * elapsed, .055, .18);
		return a.center.distanceToSqr(b.center) > limit * limit || Math.abs(a.rotation.dot(b.rotation)) < .975f;
	}

	private static Quaternionf facing(float yaw) {
		return new Quaternionf().rotateY((float) Math.toRadians(180 - yaw));
	}

	Stroke stroke(int actor) {
		return strokes.get(actor);
	}

	void action(GrainMessage.Action action, double now) {
		if (action.kind() == GrainMessage.SWEEP) {
			var path = new SweepPath(action.position(), action.direction(), .5 + action.value() * .25,
					(action.extra() & 1) != 0, (action.extra() & 2) != 0);
			strokes.put(action.actor(), new Stroke(path, now));
		} else if (action.kind() == GrainMessage.EMPTY) {
			empty.add(action.value());
		}
	}

	void grip(int player, HumanoidArm arm, Vec3 position) {
		grips.computeIfAbsent(player, ignored -> new Vec3[2])[arm.ordinal()] = position;
	}

	void blast(Box impulse) {
		if (blasts.size() < 64) {
			blasts.add(impulse);
		}
	}

	boolean hasBlasts() {
		return !blasts.isEmpty();
	}

	void consumeBlasts() {
		blasts.clear();
	}

	boolean contains(Vec3 at) {
		for (var vessel : vessels.values()) {
			if (vessel.center.distanceToSqr(at) < 1 && vessel.contains(at)) {
				return true;
			}
		}
		return false;
	}

	boolean sweeping(int id) {
		return strokes.containsKey(id);
	}

	void update(ClientLevel level, float partial, Vec3 eye, PoseStack poses, MultiBufferSource.BufferSource buffers) {
		double now = level.getGameTime() + partial;
		float elapsed = (float) Math.clamp(now - lastTime, 0., 3.);
		lastTime = now;
		boxes.clear();
		// 各分区开头的记录是一次性冲量，保留到模拟步长大于零时再消耗。
		boxes.addAll(blasts);
		changes.clear();
		vessels.clear();
		blades.clear();
		strokes.values().removeIf(stroke -> now - stroke.time >= GrainTool.STROKE_TICKS);
		for (var player : level.players()) {
			if (player.isSpectator() || player.distanceToSqr(eye) > 128 * 128) {
				continue;
			}
			Stroke stroke = strokes.get(player.getId());
			if (stroke != null) {
				if (!stroke.path().valid(player, partial)) {
					strokes.remove(player.getId());
					stroke = null;
				}
			}
			for (var hand : InteractionHand.values()) {
				ItemStack stack = player.getItemInHand(hand);
				if (GrainTool.vessel(stack)) {
					held(player, hand, stack, partial, elapsed);
				}
			}
			if (player.isUsingItem() && player.getUseItem().is(YearEchoItems.GRAIN_SHOVEL.get())) {
				shovel(player, partial, poses, buffers, eye);
			}
			if (stroke != null) {
				brush(stroke, now, player, poses, buffers, eye);
			}
		}
		grips.clear();
		for (var pos : GrainCell.pans(level)) {
			if (pos.distToCenterSqr(eye) > 128 * 128 || !level.hasChunkAt(pos)
					|| !(level.getBlockEntity(pos) instanceof GrainCell cell)) {
				continue;
			}
			var facing = cell.getBlockState().getValue(GrainBlock.FACING);
			Quaternionf rotation = facing(facing.toYRot());
			Vec3 center = pos.getBottomCenter().add(new Vec3(rotation.transform(0, 2.1f / 16, -1f / 16, new Vector3f())));
			vessels.put(cell.key(), new Vessel(cell.key(), center, rotation, true, ItemStack.EMPTY, GrainSync.PAN, pos.asLong(), cell.cargo()));
		}
		for (var entity : level.entitiesForRendering()) {
			if (!(entity instanceof FlyingBasinEntity basin) || !basin.isAlive() || basin.distanceToSqr(eye) > 128 * 128) {
				continue;
			}
			if (basin.isBucket()) {
				for (var part : EntityContactBoxes.at(basin, partial).parts()) {
					boxes.add(new Box(part.center(), part.halfExtents(),
							EntityContactBoxes.rotation(basin, partial), basin.velocityAt(part.center()), 0));
				}
				continue;
			}
			int id = basin.vesselId() == 0 ? -basin.getId() : basin.vesselId();
			Vec3 center = EntityContactBoxes.localToWorldPosition(basin, EntityContactBoxes.localBodyCenter(basin), partial);
			vessels.put(id, new Vessel(id, center, EntityContactBoxes.rotation(basin, partial), false, ItemStack.EMPTY,
					GrainSync.BASIN, basin.getId(), basin.cargo()));
		}
		for (var old : previous.values()) {
			var next = vessels.get(old.id);
			if (next == null || transition(old, next, elapsed)) {
				changes.add(new Change(old, STORE));
			}
		}
		for (var v : vessels.values()) {
			var old = previous.get(v.id);
			if (old == null || transition(old, v, elapsed)) {
				changes.add(new Change(v, RESTORE));
				old = null;
			}
			if (empty.contains(v.id)) {
				changes.add(new Change(v, EMPTY));
			}
			walls(v, old, elapsed);
			if (!v.held.isEmpty()) {
				render(v, level, poses, buffers, eye);
			}
		}
		empty.clear();
		tilt.keySet().retainAll(vessels.keySet());
		previous.clear();
		previous.putAll(vessels);
	}

	private void held(Player player, InteractionHand hand, ItemStack stack, float partial, float elapsed) {
		int id = GrainTool.vesselId(stack);
		if (id == 0) {
			id = -(player.getId() * 2 + hand.ordinal() + 1);
		}
		boolean pan = stack.is(YearEchoItems.DUSTPAN.get());
		boolean grounded = pan && hand == InteractionHand.OFF_HAND && player.isShiftKeyDown()
				&& player.getMainHandItem().is(YearEchoItems.BROOM.get());
		boolean pouring = !grounded && player.isUsingItem() && player.getUsedItemHand() == hand;
		float angle = tilt.getOrDefault(id, 0f);
		angle = Math.clamp(angle + elapsed * (pouring ? .14f : -.19f), 0f, 2.42f);
		tilt.put(id, angle);
		float yaw = player.getViewYRot(partial);
		Vec3 forward = Vec3.directionFromRotation(0, yaw);
		Vec3 side = new Vec3(-forward.z, 0, forward.x);
		boolean right = (player.getMainArm() == HumanoidArm.RIGHT) == (hand == InteractionHand.MAIN_HAND);
		Vec3 velocity = player.position().subtract(player.xo, player.yo, player.zo);
		if (velocity.lengthSqr() > 1) {
			velocity = Vec3.ZERO;
		}
		boolean loaded = GrainSnapshot.hasLoad(stack);
		boolean both = !pan && (loaded || pouring) && player.getItemInHand(hand == InteractionHand.MAIN_HAND
				? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND).isEmpty();
		Vec3 center = player.getEyePosition(partial).add(forward.scale(loaded ? .88 : .67))
				.add(side.scale(both ? 0 : right ? .32 : -.32)).add(0, loaded || pouring ? -.52 : -.69, 0);
		float sway = (float) Math.clamp(velocity.y * .23 + Math.sin(player.walkAnimation.position(partial)) * velocity.horizontalDistance() * .35, -.16, .16);
		Quaternionf rotation = facing(yaw).rotateX(-angle + sway - (float) Math.clamp(velocity.dot(forward) * .34, -.14, .14))
				.rotateZ((float) Math.clamp(velocity.dot(side) * .4, -.15, .15));
		if (grounded) {
			Stroke stroke = strokes.get(player.getId());
			var hit = player.pick(player.blockInteractionRange(), partial, false);
			if (stroke != null || hit instanceof BlockHitResult && hit.getType() == HitResult.Type.BLOCK) {
				var path = stroke != null ? stroke.path : new SweepPath(SweepPath.target(player, hit.getLocation(), partial), forward,
						GrainTool.radius(player.getMainHandItem()), true, player.getMainArm() == HumanoidArm.LEFT);
				var at = SweepPath.floor(player.level(), path.pan());
				center = (at == null ? path.center() : at).add(0, 2.1 / 16, 0);
				Vec3 mouth = path.side();
				rotation = new Quaternionf().rotationTo(0, 0, -1, (float) mouth.x, 0, (float) mouth.z);
			}
		}
		Vec3[] hands = grips.get(player.getId());
		HumanoidArm arm = right ? HumanoidArm.RIGHT : HumanoidArm.LEFT;
		Vec3 handPoint = hands == null ? null : hands[arm.ordinal()];
		if (!grounded && handPoint != null) {
			if (both) {
				var other = hands[arm.getOpposite().ordinal()];
				Vec3 midpoint = other == null ? handPoint.add(side.scale(right ? -.39 : .39)) : handPoint.lerp(other, .5);
				center = midpoint.subtract(new Vec3(rotation.transform(new Vec3(0, 2.4 / 16, 0).toVector3f())));
			} else {
				center = heldCenter(handPoint, rotation, pan);
			}
		}
		var cargo = GrainSnapshot.read(stack);
		vessels.put(id, new Vessel(id, center, rotation, pan, stack, GrainSync.HAND, player.getId(), cargo));
	}

	private void walls(Vessel v, Vessel old, float elapsed) {
		if (v.pan) {
			for (var part : SweepPath.PAN_WALLS) {
				wall(v, old, elapsed, part.x(), part.y(), part.z(), part.width(), part.height(), part.depth());
			}
		} else {
			wall(v, old, elapsed, 0, -2.5, 0, 6, .5, 6);
			for (int side : new int[]{-1, 1}) {
				wall(v, old, elapsed, 5.5 * side, .5, 0, .5, 2.5, 5);
				wall(v, old, elapsed, 0, .5, 5.5 * side, 6, 2.5, .5);
				wall(v, old, elapsed, 6.5 * side, 2.4, 0, .5, .5, 6);
				wall(v, old, elapsed, 0, 2.4, 6.5 * side, 7, .5, .5);
			}
		}
	}

	private void wall(Vessel v, Vessel old, float elapsed, double x, double y, double z, double w, double h, double d) {
		Vec3 local = new Vec3(x, y, z).scale(1. / 16);
		Vec3 at = v.world(local);
		Vec3 velocity = old == null || elapsed <= .001 ? Vec3.ZERO : at.subtract(old.world(local)).scale(1. / elapsed);
		double limit = v.held.isEmpty() ? 1 : .24;
		if (velocity.lengthSqr() > limit * limit) {
			velocity = velocity.normalize().scale(limit);
		}
		Vec3 angular = Vec3.ZERO;
		if (old != null && elapsed > .001) {
			var turn = v.rotation.mul(old.rotation.conjugate(new Quaternionf()), new Quaternionf());
			angular = new Vec3(turn.x, turn.y, turn.z).scale(Math.copySign(2. / elapsed, turn.w));
		}
		boxes.add(new Box(at, new Vec3(w, h, d).scale(1. / 16), v.rotation, velocity, VESSEL, angular));
	}

	private void shovel(Player player, float partial, PoseStack poses, MultiBufferSource buffers, Vec3 eye) {
		Vec3 forward = Vec3.directionFromRotation(0, player.getViewYRot(partial));
		Vec3 side = new Vec3(-forward.z, 0, forward.x);
		boolean right = player.getMainArm() == HumanoidArm.RIGHT;
		Vec3[] hands = grips.get(player.getId());
		Vec3 point = hands == null ? null : hands[player.getMainArm().ordinal()];
		if (point == null) {
			point = player.getEyePosition(partial).add(forward.scale(.36)).add(side.scale(right ? .32 : -.32)).add(0, -.39, 0);
		}
		float pitch = (float) Math.toRadians(Math.clamp(player.getViewXRot(partial) + 24, 12f, 83f));
		var rotation = facing(player.getViewYRot(partial)).rotateX((float) Math.PI * .5f - pitch);
		var blade = new Blade(point, rotation);
		blades.put(player.getId(), blade);
		Vec3 motion = player.position().subtract(player.xo, player.yo, player.zo);
		if (motion.lengthSqr() > .0625) {
			motion = motion.normalize().scale(.25);
		}
		for (int i = -1; i <= 1; i++) {
			var center = blade.world(8 + i * 4.5, 0, i == 0 ? 7.5 : 6.5);
			var half = new Vec3(i == 0 ? 5 : .5, 4, .5).scale(Blade.SCALE / 16);
			boxes.add(new Box(center, half, rotation, motion, 11));
		}
		var relative = point.subtract(eye);
		poses.pushPose();
		poses.translate(relative.x, relative.y, relative.z);
		poses.mulPose(rotation);
		poses.scale(Blade.SCALE, Blade.SCALE, Blade.SCALE);
		poses.translate(0, -7. / 16, 0);
		int light = LevelRenderer.getLightColor(player.level(), BlockPos.containing(blade.top()));
		Minecraft.getInstance().getItemRenderer().renderStatic(player.getMainHandItem(), ItemDisplayContext.NONE,
				light, OverlayTexture.NO_OVERLAY, poses, buffers, player.level(), player.getId());
		poses.popPose();
	}

	Vec3 outlet(GrainMessage.Action action, ClientLevel level) {
		var blade = blades.get(action.actor());
		if (blade == null || !(level.getEntity(action.actor()) instanceof Player player)) {
			return action.position();
		}
		var eye = player.getEyePosition();
		var hit = level.clip(new ClipContext(eye, blade.top(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
		return hit.getType() == HitResult.Type.MISS ? blade.top() : hit.getLocation().lerp(eye, .2);
	}

	private void brush(Stroke stroke, double now, Player player, PoseStack poses, MultiBufferSource buffers, Vec3 eye) {
		var path = stroke.path;
		double phase = stroke.phase(now);
		double t = phase <= 1 ? phase : Math.max(0, 1 - (phase - 1) * 4);
		Vec3 point = path.point(t);
		Vec3 floor = SweepPath.floor(player.level(), point);
		Vec3 head = floor == null ? point : floor;
		if (phase > 1) {
			head = head.add(0, .32 * Math.sin(Math.PI * t), 0);
		}
		var rotation = path.brushRotation(t);
		double reach = path.brushReach();
		if (phase <= 1) {
			path.brush(player.level(), t, rotation, (center, half, basis, force) ->
					boxes.add(new Box(center, half, basis, force, BRUSH)));
		}
		ItemStack broom = player.getMainHandItem().is(YearEchoItems.BROOM.get()) ? player.getMainHandItem() : player.getOffhandItem();
		if (!broom.is(YearEchoItems.BROOM.get())) {
			return;
		}
		var arm = broom == player.getMainHandItem() ? player.getMainArm() : player.getMainArm().getOpposite();
		var hands = grips.get(player.getId());
		Vec3 grip = hands == null ? null : hands[arm.ordinal()];
		if (grip == null) {
			grip = player.getEyePosition().add(path.forward().scale(.36)).add(0, -.45, 0);
		}
		Vec3 shaft = grip.subtract(head);
		Vec3 relative = head.subtract(eye);
		poses.pushPose();
		poses.translate(relative.x, relative.y, relative.z);
		poses.mulPose(rotation);
		Vec3 local = new Vec3(rotation.transformInverse(shaft.normalize().toVector3f()));
		poses.mulPose(new Quaternionf().rotationTo(0, 1, 0, (float) local.x, (float) local.y, (float) local.z));
		poses.scale((float) (reach * 3.5), (float) Math.clamp(shaft.length() / 1.42, .68, 2.8), 1);
		poses.translate(0, 17. / 16, 0);
		int light = LevelRenderer.getLightColor(player.level(), BlockPos.containing(head.add(0, .15, 0)));
		Minecraft.getInstance().getItemRenderer().renderStatic(broom, ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY,
				poses, buffers, player.level(), player.getId());
		poses.popPose();
	}

	private void render(Vessel v, ClientLevel level, PoseStack poses, MultiBufferSource buffers, Vec3 eye) {
		Vec3 relative = v.center.subtract(eye);
		int light = LevelRenderer.getLightColor(level, BlockPos.containing(v.center));
		poses.pushPose();
		poses.translate(relative.x, relative.y, relative.z);
		poses.mulPose(v.rotation);
		if (v.pan) {
			poses.translate(0, .5 - 2.1 / 16, 1. / 16);
			Minecraft.getInstance().getItemRenderer().renderStatic(v.held, ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY,
					poses, buffers, level, v.id);
		} else {
			poses.translate(0, -3. / 16, 0);
			BasinHeadwear.BASIN.renderBody(poses, buffers, light);
		}
		poses.popPose();
	}

	record Change(Vessel vessel, int kind) {
	}

	record Vessel(int id, Vec3 center, Quaternionf rotation, boolean pan, ItemStack held,
	              int kind, long target, GrainSnapshot cargo) {
		Vec3 inside() {
			return pan ? new Vec3(.39, .135, .33) : new Vec3(.33, .185, .33);
		}

		Vec3 world(Vec3 point) {
			return center.add(new Vec3(rotation.transform(point.toVector3f())));
		}

		Vec3 local(Vec3 point) {
			return new Vec3(rotation.transformInverse(point.subtract(center).toVector3f()));
		}

		boolean contains(Vec3 point) {
			Vec3 p = local(point), h = inside();
			return Math.abs(p.x) <= h.x && Math.abs(p.y) <= h.y && Math.abs(p.z) <= h.z;
		}
	}

	record Stroke(SweepPath path, double time) {
		double phase(double now) {
			return Math.clamp((now - time) / (GrainTool.STROKE_TICKS * .8), 0., 1.25);
		}
	}

	private record Blade(Vec3 grip, Quaternionf rotation) {
		static final float SCALE = .72f;

		Vec3 world(double x, double y, double z) {
			var local = new Vec3(x - 8, y - 15, z - 8).scale(SCALE / 16);
			return grip.add(new Vec3(rotation.transform(local.toVector3f())));
		}

		Vec3 top() {
			return world(8, 1, 5.6);
		}
	}
}
