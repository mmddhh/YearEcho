package top.ctnstudio.yearecho.util;

import java.util.Optional;
import net.minecraft.core.UUIDUtil;
import top.ctnstudio.yearecho.common.gameplay.firecracker.fuse.FuseState;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.phys.Vec3;

public class ModStreamCodecs {
	// 爆响效果只由服务端决定，客户端引信数据无需携带该字段。
	public static final StreamCodec<ByteBuf, FuseState> FUSE_STREAM_CODEC = StreamCodec.composite(
			UUIDUtil.STREAM_CODEC, FuseState::id,
			ByteBufCodecs.VAR_INT, FuseState::duration,
			ByteBufCodecs.VAR_LONG, FuseState::deadline,
			ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC), state -> Optional.ofNullable(state.owner()),
			ByteBufCodecs.BOOL, FuseState::wasEnvironmentExposed,
			(id, duration, deadline, owner, exposed) -> new FuseState(id, duration, deadline, owner.orElse(null)).withEnvironmentExposed(exposed));

	public static final StreamCodec<ByteBuf, Vec3> VEC3_STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.DOUBLE, Vec3::x,
			ByteBufCodecs.DOUBLE, Vec3::y,
			ByteBufCodecs.DOUBLE, Vec3::z,
			Vec3::new);

}
