package top.ctnstudio.yearecho.client.render.entity;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.client.render.geo.SimpleGeoModel;
import top.ctnstudio.yearecho.common.entity.festival.NianBeast;
import top.ctnstudio.yearecho.common.resource.ModGeoResources;

public final class NianBeastRenderer extends GeoEntityRenderer<NianBeast> {
	public NianBeastRenderer(EntityRendererProvider.Context context) {
		super(context, new SimpleGeoModel<>(ModGeoResources.model("nian_beast"), ModGeoResources.texture("nian_beast"),
				YearEcho.id("animations/entity/mob/nian_beast.animation.json")));
	}
}
