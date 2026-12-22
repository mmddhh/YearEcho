package top.ctnstudio.yearecho.client.render.entity;

import top.ctnstudio.yearecho.client.render.geo.SimpleGeoModel;
import software.bernie.geckolib.animation.AnimationState;
import top.ctnstudio.yearecho.common.entity.firework.TwoStageFirecrackerEntity;

public final class TwoStageFirecrackerModel extends SimpleGeoModel<TwoStageFirecrackerEntity> {
	public TwoStageFirecrackerModel() {
		super("firecracker_two_stage");
	}

	@Override
	public void setCustomAnimations(TwoStageFirecrackerEntity entity, long instanceId, AnimationState<TwoStageFirecrackerEntity> state) {
		getBone("fuse").orElseThrow().setHidden(entity.shouldHideFuse());
	}
}
