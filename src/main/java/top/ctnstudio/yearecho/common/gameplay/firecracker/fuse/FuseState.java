package top.ctnstudio.yearecho.common.gameplay.firecracker.fuse;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.util.TimeUnits;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public class FuseState {
	public static final double STANDARD_DURATION_SECONDS = FuseTiming.STANDARD_SECONDS;
	public static final double MATCH_CRACKER_DURATION_SECONDS = FuseTiming.MATCH_SECONDS;
	public static final double DEFAULT_BLAST_DURATION_SECONDS = FuseTiming.BLAST_SECONDS;
	public static final int STANDARD_DURATION = TimeUnits.secondsToTicks(STANDARD_DURATION_SECONDS);
	public static final int MATCH_CRACKER_DURATION = TimeUnits.secondsToTicks(MATCH_CRACKER_DURATION_SECONDS);
	public static final int DEFAULT_BLAST_DURATION = FuseTiming.BLAST_TICKS;
	public static final Codec<FuseState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			UUIDUtil.CODEC.fieldOf("id").forGetter(FuseState::id),
			Codec.intRange(1, Integer.MAX_VALUE).fieldOf("duration").forGetter(FuseState::duration),
			Codec.LONG.fieldOf("deadline").forGetter(FuseState::deadline),
			UUIDUtil.CODEC.optionalFieldOf("owner").forGetter(state -> Optional.ofNullable(state.owner())),
			Codec.BOOL.optionalFieldOf("environment_exposed", false).forGetter(FuseState::wasEnvironmentExposed),
			Codec.BOOL.optionalFieldOf("blast_ignited", false).forGetter(FuseState::isBlastIgnited)
	).apply(instance, (id, duration, deadline, owner, exposed, blast) -> new FuseState(id, duration, deadline, owner.orElse(null), exposed, blast)));
	// 爆响效果只由服务端决定，客户端引信数据无需携带该字段。
	public static final StreamCodec<ByteBuf, FuseState> STREAM_CODEC = StreamCodec.composite(
			UUIDUtil.STREAM_CODEC, FuseState::id,
			ByteBufCodecs.VAR_INT, FuseState::duration,
			ByteBufCodecs.VAR_LONG, FuseState::deadline,
			ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC), state -> Optional.ofNullable(state.owner()),
			ByteBufCodecs.BOOL, FuseState::wasEnvironmentExposed,
			(id, duration, deadline, owner, exposed) -> new FuseState(id, duration, deadline, owner.orElse(null), exposed, false));

	private final UUID id;
	private final int duration;
	private final long deadline;
	@Nullable
	private final UUID owner;
	private final boolean environmentExposed;
	private final boolean blastIgnited;

	public FuseState(UUID id, int duration, long deadline, @Nullable UUID owner) {
		this(id, duration, deadline, owner, false, false);
	}

	private FuseState(UUID id, int duration, long deadline, @Nullable UUID owner, boolean environmentExposed, boolean blastIgnited) {
		this.id = id;
		this.duration = duration;
		this.deadline = deadline;
		this.owner = owner;
		this.environmentExposed = environmentExposed;
		this.blastIgnited = blastIgnited;
	}

	public static long now(ServerLevel level) {
		return level.getServer().overworld().getGameTime();
	}

	public static FuseState ignite(ServerLevel level, @Nullable UUID owner) {
		return ignite(level, owner, STANDARD_DURATION);
	}

	public static FuseState ignite(ServerLevel level, @Nullable UUID owner, int duration) {
		return igniteAt(now(level), owner, duration);
	}

	public static FuseState igniteAt(long gameTime, @Nullable UUID owner, int duration) {
		return new FuseState(UUID.randomUUID(), duration, gameTime + duration, owner);
	}

	public static FuseState igniteFromBlast(long now, @Nullable UUID owner, int duration) {
		return new FuseState(UUID.randomUUID(), duration, now + DEFAULT_BLAST_DURATION, owner, true, true);
	}

	public boolean isBlastIgnited() {
		return blastIgnited;
	}

	public FuseState withNewId() {
		return new FuseState(UUID.randomUUID(), duration, deadline, owner, environmentExposed, blastIgnited);
	}

	public UUID id() {
		return id;
	}

	public int duration() {
		return duration;
	}

	public long deadline() {
		return deadline;
	}

	@Nullable
	public UUID owner() {
		return owner;
	}

	public boolean isDue(long now) {
		return now >= deadline;
	}

	public int remaining(long now) {
		return FuseTiming.remaining(deadline, now, duration);
	}

	public FuseState withRemaining(long now, int remaining) {
		return new FuseState(id, duration, FuseTiming.deadline(now, duration, remaining), owner, environmentExposed, blastIgnited);
	}

	public boolean wasEnvironmentExposed() {
		return environmentExposed;
	}

	public FuseState withEnvironmentExposed(boolean exposed) {
		return new FuseState(id, duration, deadline, owner, exposed, blastIgnited);
	}

	@Override
	public boolean equals(Object other) {
		if (this == other) {
			return true;
		}
		if (!(other instanceof FuseState that)) {
			return false;
		}
		return duration == that.duration
				&& deadline == that.deadline
				&& environmentExposed == that.environmentExposed
				&& blastIgnited == that.blastIgnited
				&& Objects.equals(id, that.id)
				&& Objects.equals(owner, that.owner);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, duration, deadline, owner, environmentExposed, blastIgnited);
	}

	@Override
	public String toString() {
		return "FuseState[id=%s, duration=%d, deadline=%d, owner=%s]".formatted(id, duration, deadline, owner);
	}
}
