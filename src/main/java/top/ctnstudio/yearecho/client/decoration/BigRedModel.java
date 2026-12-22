package top.ctnstudio.yearecho.client.decoration;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.joml.Vector3f;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.entity.firecracker.BigRedFirecracker;
import top.ctnstudio.yearecho.common.resource.ModGeoResources;

public final class BigRedModel {
	private static BigRedModel model;
	private final FixtureMesh body = new FixtureMesh(ModGeoResources.texture("firecracker_normal"));
	private final FixtureMesh fuse = new FixtureMesh(body.texture);
	private final FixtureMesh cord = new FixtureMesh(body.texture);
	private final Vector3f center, root, tip;
	private final float angle;

	private final Vector3d[] points = new Vector3d[BigRedFirecracker.CAPACITY];
	private final PyroVisuals.Frame[] frames = new PyroVisuals.Frame[BigRedFirecracker.CAPACITY];
	private final BlockPos.MutableBlockPos cell = new BlockPos.MutableBlockPos();

	BigRedModel(JsonObject geometry) {
		body.bake(geometry, "body", 0);
		fuse.bake(geometry, "fuse", 0);
		cord.bake(geometry, "cord", 0);
		center = FixtureMesh.pivot(geometry, "root");
		root = FixtureMesh.pivot(geometry, "fuse");
		tip = FixtureMesh.locator(geometry, "fuse", "spark");
		var base = geometry.getAsJsonArray("bones").asList().stream().map(entry -> entry.getAsJsonObject())
				.filter(bone -> bone.get("name").getAsString().equals("root")).findFirst().orElseThrow();
		angle = FixtureMesh.vector(base, "rotation").z;
	}

	public static void reload(ResourceManager resources) {
		model = new BigRedModel(FixtureMesh.geometry(resources, YearEcho.id("geo/entity/firecracker/big_red_section.geo.json")));
	}

	public static void render(BigRedFirecracker red, float partial, PoseStack poses, MultiBufferSource buffers) {
		Vec3 origin = red.getPosition(partial);
		var vertices = buffers.getBuffer(RenderType.entityCutoutNoCull(model.body.texture));
		boolean burning = red.isBurning();
		float fraction = red.interpolation(partial);
		var points = model.points;
		for (int i = 0; i < red.size(); i++) {
			if (points[i] == null) {
				points[i] = new Vector3d();
			}
			red.section(i).interpolate(points[i], fraction);
		}
		long previous = 0;
		int light = 0;
		for (int i = 0; i < red.size(); i++) {
			var p = points[i];
			model.cell.set(p.x, p.y, p.z);
			long key = model.cell.asLong();
			if (i == 0 || key != previous) {
				light = LevelRenderer.getLightColor(red.level(), model.cell);
				previous = key;
			}
			if (i > 0) {
				var last = points[i - 1];
				poses.pushPose();
				poses.translate((p.x + last.x) * 0.5 - origin.x, (p.y + last.y) * 0.5 - origin.y,
						(p.z + last.z) * 0.5 - origin.z);
				align(poses, p.x - last.x, p.y - last.y, p.z - last.z);
				poses.scale(1, 1, (float) (p.distance(last) / BigRedFirecracker.SECTION_STEP));
				model.cord.draw(poses.last(), vertices, light, -1);
				poses.popPose();
			}
			model.frames[i] = burning && red.section(i).burning() ? frame(red, i, partial) : PyroVisuals.OFF;
			model.draw(red, i, partial, poses, vertices, light, false, origin);
		}
		if (!burning) {
			return;
		}
		var glow = buffers.getBuffer(RenderType.entityTranslucentEmissive(model.body.texture));
		for (int i = 0; i < red.size(); i++) {
			if (red.section(i).burning()) {
				model.draw(red, i, partial, poses, glow, LightTexture.FULL_BRIGHT, true, origin);
			}
		}
	}

	private void draw(BigRedFirecracker red, int i, float partial, PoseStack poses, VertexConsumer vertices,
					  int light, boolean glow, Vec3 origin) {
		poses.pushPose();
		var node = red.section(i);
		var p = points[i];
		poses.translate(p.x - origin.x, p.y - origin.y, p.z - origin.z);
		var frame = frames[i];
		var a = points[Math.max(0, i - 1)];
		var b = points[Math.min(red.size() - 1, i + 1)];
		orient(poses, b.x - a.x, b.y - a.y, b.z - a.z, frame);
		int color = glow ? frame.color() : -1;
		body.draw(poses.last(), vertices, light, color);
		float ratio = node.fuseRatio(red.level().getGameTime(), partial);
		if (ratio > 0) {
			shorten(poses, ratio);
			fuse.draw(poses.last(), vertices, light, color);
		}
		poses.popPose();
	}

	private static PyroVisuals.Frame frame(BigRedFirecracker red, int i, float partial) {
		return PyroVisuals.evaluate("big_red_firecracker", red.section(i).remaining(red.level().getGameTime(), partial),
				red.tickCount + partial);
	}

	private static void align(PoseStack poses, double x, double y, double z) {
		poses.mulPose(Axis.YP.rotation((float) Math.atan2(x, z)));
		poses.mulPose(Axis.XP.rotation((float) -Math.atan2(y, Math.sqrt(x * x + z * z))));
	}

	void orient(PoseStack poses, double x, double y, double z, PyroVisuals.Frame frame) {
		align(poses, x, y, z);
		if (frame != PyroVisuals.OFF) {
			frame.apply(poses);
		}
		poses.mulPose(Axis.ZP.rotationDegrees(angle));
		poses.scale(0.8F, 0.8F, 0.8F);
		poses.translate(-center.x, -center.y, -center.z);
	}

	private void shorten(PoseStack poses, float ratio) {
		poses.translate(0, root.y, 0);
		poses.scale(1, ratio, 1);
		poses.translate(0, -root.y, 0);
	}

	public static Vec3 spark(BigRedFirecracker red, int index) {
		var poses = new PoseStack();
		Vec3 tangent = red.tangent(index, 0);
		model.orient(poses, tangent.x, tangent.y, tangent.z, frame(red, index, 0));
		model.shorten(poses, red.section(index).fuseRatio(red.level().getGameTime(), 0));
		var tip = poses.last().pose().transformPosition(new Vector3f(model.tip));
		return red.point(index, 0).add(tip.x, tip.y, tip.z);
	}
}
