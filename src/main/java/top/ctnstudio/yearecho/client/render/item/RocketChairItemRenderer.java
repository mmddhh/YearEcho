package top.ctnstudio.yearecho.client.render.item;

import com.mojang.blaze3d.platform.Lighting;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import top.ctnstudio.yearecho.client.render.entity.RocketChairRenderer;
import top.ctnstudio.yearecho.client.render.geo.SimpleGeoModel;
import top.ctnstudio.yearecho.world.item.firework.RocketChairItem;
import top.ctnstudio.yearecho.common.resource.ModGeoResources;

public class RocketChairItemRenderer implements IClientItemExtensions {
	private final boolean bamboo;
	private GeoItemRenderer<RocketChairItem> renderer;

	public RocketChairItemRenderer(boolean bamboo) {
		this.bamboo = bamboo;
	}

	@Override
	public GeoItemRenderer<RocketChairItem> getCustomRenderer() {
		if (renderer == null) {
			var model = new SimpleGeoModel<RocketChairItem>(ModGeoResources.model("rocket_chair"),
					RocketChairRenderer.texture(bamboo), SimpleGeoModel.EMPTY_ANIMATION);
			renderer = new GeoItemRenderer<>(model) {
				@Override
				public void setupLightingForGuiRender() {
					Lighting.setupFor3DItems();
				}
			};
		}
		return renderer;
	}
}
