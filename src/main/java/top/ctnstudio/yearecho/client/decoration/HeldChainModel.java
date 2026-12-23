package top.ctnstudio.yearecho.client.decoration;

import top.ctnstudio.yearecho.registry.YearEchoDataComponents;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import top.ctnstudio.yearecho.api.client.HeldItemRenderApi;
import top.ctnstudio.yearecho.common.entity.firework.ChainBodyPhysics;
import top.ctnstudio.yearecho.common.entity.firework.ChainSwing;
import top.ctnstudio.yearecho.common.entity.firework.FirecrackerChainEntity;
import top.ctnstudio.yearecho.common.resource.FireworkLocators;
import top.ctnstudio.yearecho.common.resource.ModGeoResources;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

class HeldChainModel {
	private final Map<Player, ChainSwing[]> swings = new WeakHashMap<>();
	private final List<FixtureMesh> layers = new ArrayList<>();
	private final float length;
	private final FixtureMesh[] crackers = new FixtureMesh[FireworkLocators.BURSTS.size()];
	private final int perSection = crackers.length / FirecrackerChainEntity.SECTIONS;
	private Vector3f spark;

	HeldChainModel(JsonObject geometry) {
		// 层号从引线向握把递增，模型文件中的排列顺序不固定。
		var bones = new HashMap<String, JsonObject>();
		for (var entry : geometry.getAsJsonArray("bones")) {
			var bone = entry.getAsJsonObject();
			bones.put(bone.get("name").getAsString(), bone);
		}
		var root = bones.get("root");
		var base = bonePose(new Matrix4f().scaling(-1, 1, 1), root);
		for (int section = FirecrackerChainEntity.SECTIONS; section >= 1; section--) {
			var mesh = new FixtureMesh(ModGeoResources.texture("firecracker_chain"));
			bakeBranch(geometry, bones.get("layer_0" + section), base, mesh);
			layers.add(mesh);
		}
		if (spark == null) {
			throw new IllegalArgumentException("Missing chain spark");
		}
		length = 1.0F / layers.size();
		// 把根节点上一格长的绳子分段，让每段随所在层弯曲。
		for (int i = 0; i < layers.size(); i++) {
			var cord = new Matrix4f(base).translate(0, 1 - (i + 1) * length, 0).scale(1, length, 1);
			layers.get(i).bakeBone(geometry, root, cord);
		}
	}

	private static Matrix4f bonePose(Matrix4f parent, JsonObject bone) {
		var pivot = FixtureMesh.vector(bone, "pivot").div(16);
		var angles = FixtureMesh.vector(bone, "rotation").mul((float) Math.PI / 180);
		// 与 GeckoLib 的 X 轴镜像及烟花挂点的共用变换保持一致。
		return new Matrix4f(parent).translate(pivot).rotateZYX(-angles.z, angles.y, -angles.x)
				.translate(-pivot.x, -pivot.y, -pivot.z);
	}

	private void bakeBranch(JsonObject geometry, JsonObject bone, Matrix4f parent, FixtureMesh mesh) {
		var pose = bonePose(parent, bone);
		String name = bone.get("name").getAsString();
		if (name.startsWith("cracker_")) {
			mesh = new FixtureMesh(ModGeoResources.texture("firecracker_chain"));
			crackers[Integer.parseInt(name.substring(8)) - 1] = mesh;
		}
		if (bone.has("cubes")) {
			mesh.bakeBone(geometry, bone, pose);
		}
		var locators = bone.getAsJsonObject("locators");
		if (locators != null && locators.has("spark")) {
			spark = pose.transformPosition(FixtureMesh.vector(locators, "spark").div(16));
		}
		for (var entry : geometry.getAsJsonArray("bones")) {
			var child = entry.getAsJsonObject();
			if (bone.get("name").equals(child.get("parent"))) {
				bakeBranch(geometry, child, pose, mesh);
			}
		}
	}

	Vector3f render(Player player, HumanoidArm arm, boolean firstPerson, PoseStack poses, MultiBufferSource buffers, int light) {
		var client = Minecraft.getInstance();
		var offset = poses.last().pose().getTranslation(new Vector3f());
		Vec3 grip = client.gameRenderer.getMainCamera().getPosition().add(offset.x, offset.y, offset.z);
		ChainSwing swing = null;
		if (HeldItemRenderApi.matchesView(client, player, firstPerson) && player.distanceToSqr(grip) <= 16
				&& (firstPerson || player != client.player || client.screen == null)) {
			var hands = swings.computeIfAbsent(player, ignored -> new ChainSwing[4]);
			int slot = arm.ordinal() + (firstPerson ? 2 : 0);
			if (hands[slot] == null) {
				hands[slot] = new ChainSwing(layers.size());
			}
			swing = hands[slot];
			double time = player.tickCount + (double) client.getTimer().getGameTimeDeltaPartialTick(true);
			swing.follow(grip, time);
		}
		var vertices = buffers.getBuffer(RenderType.entityCutoutNoCull(layers.getFirst().texture));
		var stack = arm == player.getMainArm() ? player.getMainHandItem() : player.getOffhandItem();
		int popped = FirecrackerChainEntity.popped(stack);
		var fuse = stack.get(YearEchoDataComponents.FUSE);
		float partial = client.getTimer().getGameTimeDeltaPartialTick(true);
		float remaining = fuse == null ? 0 : fuse.deadline() - player.level().getGameTime() - partial;
		if (FirecrackerChainEntity.isPopping(stack)) {
			remaining -= (crackers.length - popped - 1) * FirecrackerChainEntity.STRING_POP_INTERVAL_TICKS;
		}
		var frame = PyroVisuals.evaluate("firecracker_chain", remaining, player.tickCount + partial);
		return draw(poses, vertices, light, swing, popped, frame, buffers);
	}

	Vector3f draw(PoseStack poses, VertexConsumer vertices, int light, @Nullable ChainSwing swing, int popped,
	              PyroVisuals.Frame frame, MultiBufferSource buffers) {
		PoseStack.Pose glow = null;
		var orientation = poses.last().pose().getUnnormalizedRotation(new Quaternionf());
		var link = new Vector3f(0, -length, 0);
		var rotation = new Quaternionf();
		if (popped >= crackers.length) {
			return new Vector3f();
		}
		var tip = popped == 0 ? new Vector3f(spark) : FireworkLocators.BURSTS.get(popped).toVector3f();
		poses.pushPose();
		for (int i = 0; i < layers.size(); i++) {
			if (swing != null) {
				orientation.transformInverse(swing.link(i, link));
			}
			poses.pushPose();
			poses.mulPose(rotation.rotationTo(0, -1, 0, link.x, link.y, link.z));
			var active = drawSection(poses, vertices, light, i, popped, frame);
			if (active != null) {
				glow = active;
			}
			if (i == layers.size() - 1 - popped / perSection) {
				poses.last().pose().transformPosition(tip);
			}
			poses.popPose();
			poses.translate(link.x, link.y, link.z);
		}
		poses.popPose();
		if (glow != null) {
			crackers[popped].glow(glow, buffers, frame);
		}
		return tip;
	}

	void drawWorld(PoseStack poses, VertexConsumer vertices, int light, ChainBodyPhysics body, Vec3 origin,
	               float partialTick, int popped, PyroVisuals.Frame frame, MultiBufferSource buffers) {
		PoseStack.Pose glow = null;
		for (int i = 0; i < layers.size(); i++) {
			Vec3 offset = body.node(i, partialTick).subtract(origin);
			poses.pushPose();
			poses.translate(offset.x, offset.y, offset.z);
			var link = body.link(i, partialTick);
			poses.mulPose(body.rotation(link));
			poses.scale(1, (float) (link.length() / ChainBodyPhysics.LINK_LENGTH), 1);
			var active = drawSection(poses, vertices, light, i, popped, frame);
			if (active != null) { glow = active; }
			poses.popPose();
		}
		if (glow != null) { crackers[popped].glow(glow, buffers, frame); }
	}

	private PoseStack.@Nullable Pose drawSection(PoseStack poses, VertexConsumer vertices, int light, int section,
	                                           int popped, PyroVisuals.Frame frame) {
		poses.translate(0, section * length - 1, 0);
		layers.get(section).draw(poses.last(), vertices, light, -1);
		int first = (layers.size() - 1 - section) * perSection;
		for (int index = Math.max(first, popped + 1); index < first + perSection; index++) {
			crackers[index].draw(poses.last(), vertices, light, -1);
		}
		if (popped < first || popped >= first + perSection) return null;
		if (frame != PyroVisuals.OFF) {
			var cap = FireworkLocators.BURSTS.get(popped);
			poses.translate(cap.x, cap.y, cap.z);
			frame.apply(poses);
			poses.translate(-cap.x, -cap.y, -cap.z);
		}
		crackers[popped].draw(poses.last(), vertices, light, -1);
		return frame == PyroVisuals.OFF ? null : poses.last().copy();
	}
}
