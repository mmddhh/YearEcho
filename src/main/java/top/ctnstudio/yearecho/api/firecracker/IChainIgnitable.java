package top.ctnstudio.yearecho.api.firecracker;

import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.common.gameplay.firecracker.fuse.FuseState;

import java.util.UUID;

/** 由服务端为可参与连锁爆炸的实体安排引信。 */
public interface IChainIgnitable {
	/** 按世界绝对游戏刻设置截止时间。无法追溯点火者时 owner 为空。 */
	void armChainFuse(ServerLevel server, @Nullable UUID owner, long deadline);

	/** 从当前游戏刻起按默认连锁延时点燃。 */
	default void igniteForChainDetonation(ServerLevel server, @Nullable UUID owner) {
		armChainFuse(server, owner, FuseState.now(server) + FuseState.DEFAULT_BLAST_DURATION);
	}
}
