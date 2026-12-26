package top.ctnstudio.yearecho.common.gameplay.granular;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Quaternionf;
import top.ctnstudio.yearecho.registry.YearEchoItems;

import java.util.List;

/**
 * 扫动轨迹、随动刷毛和簸箕共用同一块世界坐标范围。
 */
public record SweepPath(Vec3 center, Vec3 forward, double radius, boolean gather, boolean reversed) {
	// 尺寸以模型单位表示，取各轴长度的一半。簸箕前方（-Z）敞开。
	public static final List<Wall> PAN_WALLS = List.of(new Wall(0, -1.8, 0, 7, .3, 6), new Wall(0, .2, 5.5, 6, 1.8, .5),
			new Wall(-6.5, 0, 0, .5, 1.5, 6), new Wall(6.5, 0, 0, .5, 1.5, 6));

	public static Vec3 target(Player player, Vec3 aim, float partial) {
		if (!player.isShiftKeyDown() || !player.getOffhandItem().is(YearEchoItems.DUSTPAN.get())) {
			return aim;
		}
		Vec3 feet = player.getPosition(partial);
		Vec3 offset = aim.subtract(feet).multiply(1, 0, 1);
		if (offset.lengthSqr() <= 1.44 && Math.abs(aim.y - feet.y) <= .56) {
			return aim;
		}
		Vec3 near = feet.add(offset.normalize().scale(Math.min(1.2, offset.length())));
		Vec3 support = floor(player.level(), near);
		return support == null ? near : support;
	}

	public static Vec3 floor(Level level, Vec3 point) {
		var hit = level.clip(new ClipContext(point.add(0, .56, 0), point.add(0, -.57, 0), ClipContext.Block.COLLIDER,
				ClipContext.Fluid.NONE, CollisionContext.empty()));
		return hit.getType() == HitResult.Type.MISS ? null : hit.getLocation();
	}

	public boolean valid(Player player, float partial) {
		boolean paired = gather && player.getOffhandItem().is(YearEchoItems.DUSTPAN.get());
		double reach = paired ? 1.65 : player.blockInteractionRange() + .25;
		return player.isShiftKeyDown() == gather && player.getPosition(partial).distanceToSqr(center) <= reach * reach
				&& (player.getMainHandItem().is(YearEchoItems.BROOM.get()) || player.getOffhandItem().is(YearEchoItems.BROOM.get()));
	}

	public double brushReach() {
		return Math.clamp(radius * .4, .22, .72);
	}

	public Quaternionf brushRotation(double t) {
		Vec3 tangent = tangent(t);
		return new Quaternionf().rotationTo(0, 0, -1, (float) tangent.x, 0, (float) tangent.z);
	}

	public void brush(Level level, double t, Quaternionf rotation, BrushContact contact) {
		Vec3 point = point(t);
		Vec3 tangent = tangent(t);
		double reach = brushReach();
		var area = new SweepArea(level, center, radius, 0, gather);
		Vec3 side = new Vec3(-tangent.z, 0, tangent.x);
		int sections = (int) Math.ceil(reach / .12);
		double half = reach / sections;
		for (int i = 0; i < sections; i++) {
			Vec3 at = point.add(side.scale((2 * i + 1) * half - reach));
			Vec3 support = SweepPath.floor(level, at);
			if (support == null || area.strength(support) == 0) {
				continue;
			}
			Vec3 force = tangent.scale(.075 + radius * .018);
			if (gather) {
				Vec3 toPan = pan().subtract(at).multiply(1, 0, 1);
				force = toPan.normalize().scale(Math.min(.12, toPan.length() * .32));
			}
			contact.accept(support.add(0, .135, 0), new Vec3(half, .16, Math.max(.115, radius * .11)),
					rotation, force.add(0, gather ? .044 : .012, 0));
		}
	}

	public Vec3 side() {
		return new Vec3(-forward.z, 0, forward.x).scale(reversed ? -1 : 1);
	}

	public Vec3 point(double t) {
		double along = gather ? .89 * (1 - t) : .9 * (1 - 2 * t);
		double bow = Math.sin(Math.PI * t) * .28 - (gather ? 0 : .12);
		return center.add(side().scale(radius * along - (gather ? .09 * t : 0))).add(forward.scale(bow * radius));
	}

	public Vec3 tangent(double t) {
		return point(t + .001).subtract(point(t - .001)).normalize();
	}

	public Vec3 pan() {
		return center.subtract(side().scale(.36));
	}

	@FunctionalInterface
	public interface BrushContact {
		void accept(Vec3 center, Vec3 half, Quaternionf rotation, Vec3 force);
	}

	public record Wall(double x, double y, double z, double width, double height, double depth) {
	}
}
