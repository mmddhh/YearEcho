package top.ctnstudio.yearecho.events;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import top.ctnstudio.yearecho.world.block.decoration.ClusterLantern;
import top.ctnstudio.yearecho.world.block.decoration.FestivalFixture;
import top.ctnstudio.yearecho.common.gameplay.festival.FestivalProgress;

public class LanternViewingEvents {
	public static void watchLantern(PlayerTickEvent.Post event) {
		if (!(event.getEntity() instanceof ServerPlayer player) || player.isSpectator()
				|| !player.isAlive() || player.tickCount % 10 != 0) {
			return;
		}
		if (!(player.pick(8, 1, false) instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
			return;
		}
		BlockState state = player.level().getBlockState(hit.getBlockPos());
		if ((state.getBlock() instanceof FestivalFixture.Lantern || state.getBlock() instanceof ClusterLantern)
				&& state.getValue(FestivalFixture.LIT)) {
			FestivalProgress.trigger(player, "watch_lantern");
		}
	}
}
