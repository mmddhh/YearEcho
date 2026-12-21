package top.ctnstudio.yearecho.client.decoration;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.common.resource.ModGeoResources;
import top.ctnstudio.yearecho.registry.YearEchoItems;

public enum BasinHeadwear {
	BASIN("iron_basin", 6, 1.0F),
	BUCKET("iron_bucket", 11, 1.18F);

	private final String name;
	private final int height;
	private final float widthScale;
	private FixtureMesh body;
	private FixtureMesh handle;

	BasinHeadwear(String name, int height, float widthScale) {
		this.name = name;
		this.height = height;
		this.widthScale = widthScale;
	}

	public static @Nullable BasinHeadwear of(ItemStack head) {
		if (head.is(YearEchoItems.IRON_BASIN.get())) {
			return BASIN;
		}
		return head.is(Items.BUCKET) ? BUCKET : null;
	}

	public static void reload(ResourceManager resources) {
		for (var headwear : values()) {
			headwear.bake(resources);
		}
	}

	static void foldHandle(PoseStack poses) {
		poses.translate(0, 10.0F / 16, 0);
		poses.mulPose(Axis.XP.rotationDegrees(90));
	}

	private void bake(ResourceManager resources) {
		var geometry = FixtureMesh.geometry(resources, ModGeoResources.model(name));
		var texture = ModGeoResources.texture(name);
		body = new FixtureMesh(texture);
		body.bake(geometry, "root", 0);
		if (this == BUCKET) {
			handle = new FixtureMesh(texture);
			handle.bake(geometry, "handle", -10);
		}
	}

	void alignRim(PoseStack poses) {
		float rim = this == BUCKET ? 3 : 5;
		poses.translate(0, -(rim + height) / 16.0F, 0);
		poses.scale(widthScale, 1, widthScale);
	}

	public void renderBody(PoseStack poses, MultiBufferSource buffers, int light) {
		body.draw(poses, buffers, light);
	}

	public void render(PoseStack poses, MultiBufferSource buffers, int light) {
		alignRim(poses);
		body.draw(poses, buffers, light);
		if (handle != null) {
			foldHandle(poses);
			handle.draw(poses, buffers, light);
		}
	}
}
