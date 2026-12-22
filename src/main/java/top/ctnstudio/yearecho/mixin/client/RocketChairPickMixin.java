package top.ctnstudio.yearecho.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import top.ctnstudio.yearecho.client.firework.RocketChairClient;
import top.ctnstudio.yearecho.common.entity.firework.RocketChairEntity;

@Mixin(GameRenderer.class)
public abstract class RocketChairPickMixin {
	@Unique private static final String YEAR_ECHO_PICK = "pick(Lnet/minecraft/world/entity/Entity;DDF)Lnet/minecraft/world/phys/HitResult;";

	// pick 先于 Camera.setup 执行，不能读取上一帧的相机矩阵。
	@WrapOperation(method = YEAR_ECHO_PICK, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/Entity;getEyePosition(F)Lnet/minecraft/world/phys/Vec3;"))
	private Vec3 yearEcho$eye(Entity entity, float partial, Operation<Vec3> original,
	                          @Share("eye") LocalRef<Vec3> eye, @Share("look") LocalRef<Vec3> look) {
		var mc = Minecraft.getInstance();
		if (entity != mc.player || !mc.options.getCameraType().isFirstPerson()
				|| !(entity.getVehicle() instanceof RocketChairEntity chair)) {
			return original.call(entity, partial);
		}
		if (entity.level().tickRateManager().isEntityFrozen(entity)) {
			partial = 1;
		}
		eye.set(chair.eyeAnchor(partial));
		look.set(new Vec3(RocketChairClient.cockpitRotation(mc.player, chair, partial).transform(new Vector3f(0, 0, -1))));
		return eye.get();
	}

	@WrapOperation(method = YEAR_ECHO_PICK, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/Entity;pick(DFZ)Lnet/minecraft/world/phys/HitResult;"))
	private HitResult yearEcho$block(Entity entity, double range, float partial, boolean fluids, Operation<HitResult> original,
	                                  @Share("eye") LocalRef<Vec3> eye, @Share("look") LocalRef<Vec3> look) {
		if (eye.get() == null) {
			return original.call(entity, range, partial, fluids);
		}
		return entity.level().clip(new ClipContext(eye.get(), eye.get().add(look.get().scale(range)), ClipContext.Block.OUTLINE,
				fluids ? ClipContext.Fluid.ANY : ClipContext.Fluid.NONE, entity));
	}

	@ModifyExpressionValue(method = YEAR_ECHO_PICK, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/Entity;getViewVector(F)Lnet/minecraft/world/phys/Vec3;"))
	private Vec3 yearEcho$look(Vec3 original, @Share("look") LocalRef<Vec3> look) {
		return look.get() == null ? original : look.get();
	}

	@ModifyExpressionValue(method = YEAR_ECHO_PICK, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/Entity;getBoundingBox()Lnet/minecraft/world/phys/AABB;"))
	private AABB yearEcho$pickBounds(AABB original, @Share("eye") LocalRef<Vec3> eye) {
		return eye.get() == null ? original : original.minmax(new AABB(eye.get(), eye.get()));
	}
}
