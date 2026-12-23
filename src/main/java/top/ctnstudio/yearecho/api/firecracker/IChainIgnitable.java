package top.ctnstudio.yearecho.api.firecracker;

import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.common.gameplay.firecracker.fuse.FuseState;

import java.util.UUID;

public interface IChainIgnitable {
	void armChainFuse(ServerLevel server, @Nullable UUID owner, long deadline);

	default void igniteForChainDetonation(ServerLevel server, @Nullable UUID owner) {
		armChainFuse(server, owner, FuseState.now(server) + FuseState.DEFAULT_BLAST_DURATION);
	}
}
