package top.ctnstudio.yearecho.client.render.entity;

import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animation.AnimationState;
import top.ctnstudio.yearecho.client.render.geo.SimpleGeoModel;
import top.ctnstudio.yearecho.common.entity.firework.FireworkCarrierEntity;

final class FuseGeoModel<T extends FireworkCarrierEntity & GeoEntity> extends SimpleGeoModel<T> {
	FuseGeoModel(String name) {
		super(name);
	}

	@Override
	public void setCustomAnimations(T entity, long instanceId, AnimationState<T> state) {
		var fuse = getBone("fuse").orElseThrow();
		fuse.setHidden(entity.shouldHideFuse());
		fuse.setScaleX(entity.fuseRemainingRatio(state.getPartialTick()));
	}
}
