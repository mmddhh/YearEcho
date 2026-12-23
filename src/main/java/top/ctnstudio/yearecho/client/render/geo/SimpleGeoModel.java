package top.ctnstudio.yearecho.client.render.geo;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import software.bernie.geckolib.constant.dataticket.DataTicket;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.loading.math.MathParser;
import top.ctnstudio.yearecho.client.decoration.PyroVisuals;
import top.ctnstudio.yearecho.common.entity.firework.IPyroAnimatable;

import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.model.GeoModel;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.resource.ModGeoResources;

public class SimpleGeoModel<T extends GeoAnimatable> extends GeoModel<T> {
	public static final ResourceLocation EMPTY_ANIMATION = YearEcho.id("animations/common/empty.animation.json");

	private static final ResourceLocation COMMON = YearEcho.id("animations/firework/common_pyro.animation.json");
	private static final DataTicket<Integer> PYRO_GENERATION = new DataTicket<>("yearecho_pyro_generation", Integer.class);
	private final ResourceLocation modelLocation;
	private final ResourceLocation textureLocation;
	private final ResourceLocation animationLocation;

	public SimpleGeoModel(String modelName) {
		this(
				ModGeoResources.model(modelName),
				ModGeoResources.texture(modelName),
				EMPTY_ANIMATION
		);
	}

	public SimpleGeoModel(ResourceLocation modelLocation, ResourceLocation textureLocation,
	                      ResourceLocation animationLocation) {
		this.modelLocation = modelLocation;
		this.textureLocation = textureLocation;
		this.animationLocation = animationLocation;
	}

	@Override
	public ResourceLocation getModelResource(T animatable) {
		return modelLocation;
	}

	@Override
	public ResourceLocation getTextureResource(T animatable) {
		return textureLocation;
	}

	@Override
	public ResourceLocation getAnimationResource(T animatable) {
		if (!(animatable instanceof IPyroAnimatable pyro)) return animationLocation;
		var dedicated = YearEcho.id("animations/entity/" + ModGeoResources.path(pyro.pyroVisualKey()) + ".animation.json");
		return Minecraft.getInstance().getResourceManager().getResource(dedicated).isPresent() ? dedicated : COMMON;
	}

	@Override
	public ResourceLocation[] getAnimationResourceFallbacks(T animatable) {
		return animatable instanceof IPyroAnimatable ? new ResourceLocation[]{COMMON} : super.getAnimationResourceFallbacks(animatable);
	}

	@Override
	public void applyMolangQueries(AnimationState<T> state, double time) {
		super.applyMolangQueries(state, time);
		if (!(state.getAnimatable() instanceof IPyroAnimatable pyro)) return;
		Entity entity = (Entity) pyro;
		var manager = pyro.getAnimatableInstanceCache().getManagerForId(entity.getId());
		Integer generation = manager.getData(PYRO_GENERATION);
		if (generation == null || generation != PyroVisuals.generation()) {
			getAnimationProcessor().reloadAnimations = generation != null;
			manager.setData(PYRO_GENERATION, PyroVisuals.generation());
		}
		float partial = state.getPartialTick();
		String key = pyro.pyroVisualKey();
		float progress = pyro.fuseProgress(partial);
		float remaining = pyro.remainingFuseTicks(partial);
		long shot = pyro.lastShotTime();
		float recoil = shot == Long.MIN_VALUE ? 0 : PyroVisuals.recoil(key,
				entity.level().getGameTime() - shot + partial);
		boolean active = pyro.isPyroActive();
		MathParser.setVariable("query.yearecho_ignited", () -> active ? 1 : 0);
		MathParser.setVariable("query.yearecho_fuse_progress", () -> progress);
		MathParser.setVariable("query.yearecho_urgency", () -> PyroVisuals.urgency(key, remaining));
		MathParser.setVariable("query.yearecho_recoil", () -> recoil);
	}
}
