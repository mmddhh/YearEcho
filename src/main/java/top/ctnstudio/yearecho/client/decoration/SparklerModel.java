package top.ctnstudio.yearecho.client.decoration;

import top.ctnstudio.yearecho.registry.YearEchoDataComponents;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.world.item.decoration.IncenseItem;
import top.ctnstudio.yearecho.world.entity.firework.FirecrackerChainEntity;
import top.ctnstudio.yearecho.world.item.firecracker.SparklerItem;
import top.ctnstudio.yearecho.common.resource.ModGeoResources;

public class SparklerModel {
	static HeldChainModel chain;
	static FixtureMesh shoulderTube;
	private static Vector3f tubeMouth;
	private static SparklerModel incense;
	private static SparklerModel litIncense;
	private static SparklerModel unlit;
	private static SparklerModel burning;

	private final FixtureMesh grip;
	private final FixtureMesh coating;
	private final FixtureMesh ember;
	private final Vector3f pivot;
	private final Vector3f spark;

	SparklerModel(JsonObject geometry, String name) {
		boolean stick = name.equals("sanzhuxiang") || name.equals("sanzhuxiang_lit");
		var texture = YearEcho.id("textures/" + (stick ? "block/" : "item/") + ModGeoResources.path(name) + ".png");
		grip = new FixtureMesh(texture);
		grip.bake(geometry, stick ? "stick" : "grip", 0);
		coating = stick ? null : new FixtureMesh(texture);
		if (coating != null) {
			coating.bake(geometry, "coating", 0);
		}
		ember = name.equals("firework_sparkler_lit") ? new FixtureMesh(texture) : null;
		if (ember != null) {
			ember.bake(geometry, "ember", 0);
		}
		String group = stick ? "stick" : "coating";
		pivot = FixtureMesh.pivot(geometry, group);
		spark = FixtureMesh.locator(geometry, group, "spark");
	}

	public static void reload(ResourceManager resources) {
		chain = new HeldChainModel(FixtureMesh.geometry(resources, ModGeoResources.model("firecracker_chain")));
		shoulderTube = new FixtureMesh(ModGeoResources.texture("firework_tube_long"));
		var tube = FixtureMesh.geometry(resources, ModGeoResources.model("firework_tube_long"));
		shoulderTube.bake(tube, "body", 0);
		tubeMouth = FixtureMesh.locator(tube, "launch_points", "launch_01");
		var rod = FixtureMesh.geometry(resources, "held_sparkler");
		unlit = new SparklerModel(rod, "firework_sparkler");
		burning = new SparklerModel(rod, "firework_sparkler_lit");
		var stick = FixtureMesh.geometry(resources, "held_incense");
		incense = new SparklerModel(stick, "sanzhuxiang");
		litIncense = new SparklerModel(stick, "sanzhuxiang_lit");
	}

	public static void renderChain(FirecrackerChainEntity entity, float partialTick, PoseStack poses, MultiBufferSource buffers, int light) {
		var vertices = buffers.getBuffer(RenderType.entityCutoutNoCull(ModGeoResources.texture("firecracker_chain")));
		var frame = PyroVisuals.evaluate("firecracker_chain", entity.remainingPopTicks(partialTick), entity.tickCount + partialTick);
		chain.drawWorld(poses, vertices, light, entity.chainBody(), entity.getPosition(partialTick), partialTick,
				entity.getPoppedCount(), frame, buffers);
	}

	static void drawTube(ItemStack stack, long now, float partial, PoseStack poses, MultiBufferSource buffers, int light) {
		var fuse = stack.get(YearEchoDataComponents.FUSE);
		var frame = PyroVisuals.evaluate("firework_tube_long", fuse == null ? 0 : fuse.deadline() - now - partial, now + (double) partial);
		frame.apply(poses);
		shoulderTube.draw(poses, buffers, light);
		if (frame != PyroVisuals.OFF) {
			shoulderTube.glow(poses.last(), buffers, frame);
		}
	}

	static Vector3f tubeMouth(PoseStack poses) {
		return poses.last().pose().transformPosition(new Vector3f(tubeMouth));
	}

	static Vector3f render(ItemStack stack, long now, PoseStack poses, MultiBufferSource buffers, int light) {
		if (stack.getItem() instanceof IncenseItem) {
			var held = IncenseItem.isLit(stack) ? litIncense : incense;
			held.grip.draw(poses, buffers, light);
			return held.locate(poses);
		}
		var model = SparklerItem.isLit(stack) ? burning : unlit;
		int remaining = SparklerItem.remaining(stack, now);
		model.grip.draw(poses, buffers, light);
		poses.pushPose();
		model.shorten(poses, remaining);
		if (remaining > 0) {
			model.coating.draw(poses, buffers, light);
		}
		Vector3f tip = model.locate(poses);
		poses.popPose();
		if (model.ember != null) {
			poses.pushPose();
			poses.last().pose().setTranslation(tip);
			poses.translate(-model.spark.x, -model.spark.y, -model.spark.z);
			model.ember.draw(poses, buffers, 0xF000F0);
			poses.popPose();
		}
		return tip;
	}

	void shorten(PoseStack poses, int remaining) {
		poses.translate(pivot.x, pivot.y, pivot.z);
		poses.scale(1, (float) remaining / SparklerItem.BURN_DURATION, 1);
		poses.translate(-pivot.x, -pivot.y, -pivot.z);
	}

	Vector3f locate(PoseStack poses) {
		return poses.last().pose().transformPosition(new Vector3f(spark));
	}
}
