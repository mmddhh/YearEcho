package top.ctnstudio.yearecho.client.render.geo;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.entity.festival.Caishen;
import top.ctnstudio.yearecho.common.resource.ModGeoResources;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;

public final class CaishenRenderer extends GeoEntityRenderer<Caishen> {
	public CaishenRenderer(EntityRendererProvider.Context context) {
		super(context, new SimpleGeoModel<>(ModGeoResources.model("caishen"), ModGeoResources.texture("caishen"),
				YearEcho.id("animations/entity/mob/caishen.animation.json")));
	}

	public static void register(EntityRenderersEvent.RegisterRenderers event) {
		event.registerEntityRenderer(YearEchoEntityTypes.CAISHEN.get(), CaishenRenderer::new);
		event.registerEntityRenderer(YearEchoEntityTypes.CAISHEN_PROJECTILE.get(), context -> new ThrownItemRenderer<>(context, 1.5F, true));
	}
}
