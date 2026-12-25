package top.ctnstudio.yearecho.world.entity.firecracker;

import net.minecraft.util.RandomSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import top.ctnstudio.yearecho.world.entity.firecracker.BigRedPhysics.Section;
import top.ctnstudio.yearecho.network.clientbound.FirecrackerBurstPayload.Style;
import top.ctnstudio.yearecho.server.firecracker.FirecrackerExplosion;
import top.ctnstudio.yearecho.server.firecracker.FuseExposure;
import top.ctnstudio.yearecho.server.firecracker.PyroProgress;
import top.ctnstudio.yearecho.util.firecracker.FuseIgnitionUtil;
import java.util.BitSet;

class BigRedBurn {
	static void tick(BigRedFirecracker red, ServerLevel server, RandomSource random) {
		BitSet popped = collectDue(red, server);
		if (popped.isEmpty()) {
			return;
		}

		pop(red, server, random, popped);
		red.splitIntoRuns(server, popped, -1);
	}

	private static BitSet collectDue(BigRedFirecracker red, ServerLevel server) {
		long now = server.getGameTime();
		boolean scan = (red.tickCount + red.getId()) % 4 == 0;
		BitSet popped = new BitSet();
		for (int i = 0; i < red.size(); i++) {
			Section node = red.section(i);
			if (scan && !node.burning() && FuseIgnitionUtil.sectionHazard(server, node.bounds())) {
				red.light(server, node, null, BigRedFirecracker.INITIAL_DELAY);
			}
			if (!node.burning()) {
				continue;
			}
			if (!node.waxed) {
				float chance = FuseExposure.exposure(server, node.pos, node.bounds());
				boolean entered = !node.environmentExposed && chance > 0;
				node.environmentExposed = chance > 0;
				if (entered && FuseExposure.roll(server, chance, node.pos)) {
					red.extinguish(node);
					continue;
				}
			}
			if (now >= node.fuseDeadline) {
				popped.set(i);
			}
		}
		return popped;
	}

	private static void pop(BigRedFirecracker red, ServerLevel server, RandomSource random, BitSet popped) {
		int remaining = red.size();
		for (int i = popped.nextSetBit(0); i >= 0; i = popped.nextSetBit(i + 1)) {
			Section node = red.section(i);
			PyroProgress.stringPop(server, red, node.burnOwner);
			for (int j = i - 1; j <= i + 1; j += 2) {
				if (j < 0 || j >= red.size() || popped.get(j)) {
					continue;
				}
				Section neighbor = red.section(j);
				red.light(server, neighbor, node.burnOwner, BigRedFirecracker.POP_INTERVAL);
				neighbor.impulse(new Vec3(random.triangle(0, 0.13), 0.09, random.triangle(0, 0.13)));
			}
			FirecrackerExplosion.burstLight(server, node.pos, red, node.burnOwner,
					--remaining == 0 ? Style.STRING_FINALE : Style.STRING_POP);
		}
	}
}
