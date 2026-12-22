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
		Vec3 last = red.point(0, partial);
		for (int i = 0; i < red.size(); i++) {
			Vec3 point = red.point(i, partial);
			int light = LevelRenderer.getLightColor(red.level(), BlockPos.containing(point));
			if (i > 0) {
				poses.pushPose();
				Vec3 middle = last.lerp(point, 0.5).subtract(origin);
				Vec3 delta = point.subtract(last);
				poses.translate(middle.x, middle.y, middle.z);
				align(poses, delta);
				poses.scale(1, 1, (float) (delta.length() / BigRedFirecracker.SECTION_STEP));
				model.cord.draw(poses.last(), vertices, light, -1);
				poses.popPose();
			}
			model.draw(red, i, partial, poses, vertices, light, false, origin);
			last = point;
		}
		if (!red.isBurning()) return;
		var glow = buffers.getBuffer(RenderType.entityTranslucentEmissive(model.body.texture));
		for (int i = 0; i < red.size(); i++) {
			if (red.section(i).burning()) model.draw(red, i, partial, poses, glow, LightTexture.FULL_BRIGHT, true, origin);
		}
	}

	private void draw(BigRedFirecracker red, int i, float partial, PoseStack poses, VertexConsumer vertices,
	                  int light, boolean glow, Vec3 origin) {
		poses.pushPose();
		var node = red.section(i);
		Vec3 offset = red.point(i, partial).subtract(origin);
		poses.translate(offset.x, offset.y, offset.z);
		var frame = frame(red, i, partial);
		orient(poses, red.tangent(i, partial), frame);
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

	private static void align(PoseStack poses, Vec3 tangent) {
		poses.mulPose(Axis.YP.rotation((float) Math.atan2(tangent.x, tangent.z)));
		poses.mulPose(Axis.XP.rotation((float) -Math.atan2(tangent.y, tangent.horizontalDistance())));
	}

	void orient(PoseStack poses, Vec3 tangent, PyroVisuals.Frame frame) {
		align(poses, tangent);
		if (frame != PyroVisuals.OFF) frame.apply(poses);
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
		model.orient(poses, red.tangent(index, 0), frame(red, index, 0));
		model.shorten(poses, red.section(index).fuseRatio(red.level().getGameTime(), 0));
		var tip = poses.last().pose().transformPosition(new Vector3f(model.tip));
		return red.point(index, 0).add(tip.x, tip.y, tip.z);
	}
}
