package top.ctnstudio.yearecho.common.gameplay.festival;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.Vec3;
import top.ctnstudio.yearecho.common.entity.festival.NianBeast;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

public final class NianEncounter {
	private static final int WINDOW = 40;
	private static final int RANGE = 16;
	private static final Map<ServerLevel, List<Signal>> SIGNALS = new WeakHashMap<>();

	private NianEncounter() {
	}

	public static void ignite(ServerPlayer player) {
		signal(player, false);
	}

	public static void ateDumpling(ServerPlayer player) {
		signal(player, true);
	}

	private static void signal(ServerPlayer player, boolean meal) {
		if (player.isSpectator() || !player.isAlive()) {
			return;
		}
		ServerLevel level = player.serverLevel();
		long now = level.getGameTime();
		List<Signal> signals = SIGNALS.computeIfAbsent(level, ignored -> new ArrayList<>());
		signals.removeIf(signal -> now - signal.time > WINDOW);
		for (int i = 0; i < signals.size(); i++) {
			Signal other = signals.get(i);
			if (meal == other.meal || player.distanceToSqr(other.position) > RANGE * RANGE) {
				continue;
			}
			signals.remove(i);
			if (level.getRandom().nextInt(10) == 0 && gathering(level, player)) {
				summon(level, player);
			}
			return;
		}
		signals.add(new Signal(player.position(), now, meal));
	}

	private static boolean gathering(ServerLevel level, ServerPlayer player) {
		BlockPos center = player.blockPosition();
		if (!level.getEntitiesOfClass(NianBeast.class, player.getBoundingBox().inflate(64), NianBeast::wild).isEmpty()) {
			return false;
		}
		if (!level.isVillage(center) && level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(RANGE),
				living -> living.isAlive() && !living.isSpectator() && (living instanceof Player || living instanceof Villager)).size() < 4) {
			return false;
		}
		int beds = 0;
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-RANGE, -6, -RANGE), center.offset(RANGE, 6, RANGE))) {
			if (!level.hasChunkAt(pos)) {
				continue;
			}
			var state = level.getBlockState(pos);
			if (state.is(BlockTags.CAMPFIRES) || state.getBlock() instanceof CampfireBlock) {
				return true;
			}
			if (state.getBlock() instanceof BedBlock && state.getValue(BedBlock.PART) == BedPart.HEAD && ++beds == 4) {
				return true;
			}
		}
		return false;
	}

	private static void summon(ServerLevel level, ServerPlayer player) {
		NianBeast beast = new NianBeast(YearEchoEntityTypes.NIAN_BEAST.get(), level);
		for (int i = 0; i < 24; i++) {
			double angle = level.getRandom().nextDouble() * Math.PI * 2;
			BlockPos start = player.blockPosition().offset((int) (8 * Math.sin(angle)), 4, (int) (8 * Math.cos(angle)));
			if (!level.hasChunkAt(start)) {
				continue;
			}
			for (int down = 0; down <= 8; down++) {
				BlockPos pos = start.below(down);
				if (!level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) {
					continue;
				}
				beast.setPos(Vec3.atBottomCenterOf(pos));
				if (level.getWorldBorder().isWithinBounds(pos) && level.noCollision(beast) && !level.containsAnyLiquid(beast.getBoundingBox())) {
					level.addFreshEntity(beast);
					return;
				}
			}
		}
	}

	private record Signal(Vec3 position, long time, boolean meal) {
	}
}
