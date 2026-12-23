package top.ctnstudio.yearecho.common.firework;

import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.api.firework.FireworkProgram;
import top.ctnstudio.yearecho.api.firework.FireworkProgram.Shot;
import top.ctnstudio.yearecho.world.entity.firework.FireworkCarrierEntity;
import top.ctnstudio.yearecho.network.clientbound.FirecrackerBurstPayload;
import top.ctnstudio.yearecho.network.clientbound.HeldTubeLaunchPayload;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import top.ctnstudio.yearecho.registry.YearEchoItems;
import top.ctnstudio.yearecho.server.firecracker.PyroProgress;

import java.util.ArrayList;
import java.util.List;

public class ShowItems {
	public static int count(ItemStack stack) {
		if (stack.is(Items.FIREWORK_ROCKET)) {
			return 1;
		}
		if (stack.is(YearEchoItems.FIREWORK_TUBE_NORMAL.get())) {
			return 4;
		}
		if (stack.is(YearEchoItems.FIREWORK_TUBE_LARGE.get())) {
			return 8;
		}
		return stack.is(YearEchoItems.FIREWORK_TUBE_LONG.get()) ? 6 : 0;
	}

	public static String data(ItemStack stack) {
		return stack.getOrDefault(YearEchoDataComponents.FIREWORK_SHOW.get(), "");
	}

	public static Fireworks inherited(ItemStack stack) {
		return stack.get(DataComponents.FIREWORKS);
	}

	public static int progress(ItemStack stack) {
		int fired = stack.getOrDefault(YearEchoDataComponents.FIREWORK_SALVO_INDEX.get(), 0);
		if (fired <= 0) {
			return 0;
		}
		int capacity = count(stack);
		return capacity > 1 ? Math.min(capacity, fired) : 0;
	}

	public static boolean isSpentTube(ItemStack stack) {
		int fired = progress(stack);
		return fired > 0 && fired == count(stack);
	}

	public static void progress(ItemStack stack, int index) {
		if (index == 0) {
			stack.remove(YearEchoDataComponents.FIREWORK_SALVO_INDEX.get());
		} else {
			stack.set(YearEchoDataComponents.FIREWORK_SALVO_INDEX.get(), index);
		}
	}

	public static void write(ItemStack stack, String data) {
		if (data == null || data.isEmpty()) {
			stack.remove(YearEchoDataComponents.FIREWORK_SHOW.get());
		} else {
			stack.set(YearEchoDataComponents.FIREWORK_SHOW.get(), data);
		}
	}

	public static Fireworks effects(Shot shot) {
		int index = shot.shape().ordinal();
		var shape = FireworkExplosion.Shape.values()[index < 5 ? index : 0];
		var colors = IntList.of(shot.primary(), shot.secondary());
		var fade = shot.fade() == -1 ? IntList.of() : IntList.of(shot.fade());
		return new Fireworks(shot.flight(), List.of(new FireworkExplosion(shape, colors, fade, shot.trail(), shot.flicker())));
	}

	public static void apply(ItemStack stack, FireworkProgram program) {
		apply(stack, program, inherited(stack));
	}

	private static void apply(ItemStack stack, FireworkProgram program, Fireworks original) {
		Fireworks effects = effects(program.shot(0));
		if (original != null && original.explosions().size() > 1) {
			var stars = new ArrayList<>(original.explosions());
			stars.set(0, effects.explosions().get(0));
			effects = new Fireworks(effects.flightDuration(), stars);
		}
		write(stack, program.encode());
		stack.set(DataComponents.FIREWORKS, effects);
	}

	public static Shot initial(ItemStack stack) {
		var fireworks = inherited(stack);
		if (fireworks == null) {
			return Shot.festival();
		}
		if (fireworks.explosions().isEmpty()) {
			Shot fallback = Shot.festival();
			return new Shot(fallback.shape(), fallback.primary(), fallback.secondary(), fallback.fade(), fallback.trail(),
					fallback.flicker(), Math.min(3, Math.max(1, fireworks.flightDuration())), fallback.speed(), fallback.size(),
					fallback.density(), fallback.duration(), fallback.trigger(), fallback.action(), fallback.pattern());
		}
		var first = fireworks.explosions().get(0);
		int index = first.shape().ordinal();
		int[] colors = first.colors().toIntArray();
		int[] fade = first.fadeColors().toIntArray();
		int primary = colors.length > 0 ? colors[0] & 0xffffff : FireworkProgram.RED;
		return new Shot(FireworkProgram.Shape.values()[index < 5 ? index : 0], primary,
				colors.length > 1 ? colors[1] & 0xffffff : primary, fade.length > 0 ? fade[0] & 0xffffff : -1,
				first.hasTrail(), first.hasTwinkle(), Math.min(3, Math.max(1, fireworks.flightDuration())), 10, 10, 96, 40,
				FireworkProgram.Trigger.TIMER, FireworkProgram.Action.BLOOM, Shot.festival().pattern());
	}

	public static boolean launch(ServerLevel level, Entity owner, Vec3 origin, Vec3 axis, Fireworks inherited,
	                             FireworkProgram program, int index) {
		return launch(level, owner, origin, axis, inherited, program, index, null);
	}

	public static boolean launch(ServerLevel level, Entity owner, Vec3 origin, Vec3 axis, Fireworks inherited,
	                             FireworkProgram program, int index, @Nullable InteractionHand heldHand) {
		return launch(level, owner, origin, axis, inherited, program, index, heldHand, null, false);
	}

	public static boolean launch(ServerLevel level, Entity owner, Vec3 origin, Vec3 axis, Fireworks inherited,
	                             FireworkProgram program, int index, @Nullable InteractionHand heldHand,
	                             @Nullable FireworkCarrierEntity tube, boolean last) {
		var rocket = spawnRocket(level, owner, origin, axis, inherited, program, index);
		if (rocket == null) {
			return false;
		}
		if (tube != null) {
			PyroProgress.launched(level, rocket, tube, last);
		}
		if (heldHand != null && owner != null) {
			PyroProgress.heldShot(level, rocket, owner);
			PacketDistributor.sendToPlayersTrackingEntityAndSelf(owner,
					new HeldTubeLaunchPayload(owner.getId(), heldHand == InteractionHand.OFF_HAND));
		} else {
			PacketDistributor.sendToPlayersTrackingChunk(level, new ChunkPos(BlockPos.containing(origin)),
					new FirecrackerBurstPayload(origin, FirecrackerBurstPayload.Style.TUBE_LAUNCH));
		}
		return true;
	}

	public static @Nullable FireworkRocketEntity spawnRocket(ServerLevel level, @Nullable Entity owner, Vec3 origin,
	                                                  Vec3 axis, @Nullable Fireworks inherited,
	                                                  @Nullable FireworkProgram program, int index) {
		var payload = new ItemStack(Items.FIREWORK_ROCKET);
		if (program != null) {
			apply(payload, new FireworkProgram(1, program.interval(), List.of(program.shot(index))), inherited);
		} else {
			payload.set(DataComponents.FIREWORKS, inherited == null ? effects(Shot.festival()) : inherited);
		}
		payload.set(YearEchoDataComponents.FIREWORK_TUBE_LAUNCH.get(), true);
		var rocket = new FireworkRocketEntity(level, payload, origin.x, origin.y, origin.z, true);
		if (owner != null) {
			rocket.setOwner(owner);
		}
		rocket.setDeltaMovement(axis.normalize().scale(program == null ? 1.0 : program.shot(index).speed() / 10.0));
		return level.addFreshEntity(rocket) && !rocket.isRemoved() ? rocket : null;
	}
}
