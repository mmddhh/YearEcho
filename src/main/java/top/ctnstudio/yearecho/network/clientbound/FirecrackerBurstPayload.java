package top.ctnstudio.yearecho.network.clientbound;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadHandler;
import org.jetbrains.annotations.NotNull;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.util.ModStreamCodecs;

import java.util.Objects;

public record FirecrackerBurstPayload(Vec3 position, Style style) implements CustomPacketPayload {
	public static final StreamCodec<ByteBuf, FirecrackerBurstPayload> STREAM_CODEC = StreamCodec.composite(
			ModStreamCodecs.VEC3_STREAM_CODEC, FirecrackerBurstPayload::position,
			ByteBufCodecs.VAR_INT.map(Style::fromId, Style::ordinal), FirecrackerBurstPayload::style,
			FirecrackerBurstPayload::new);
	private static final Type<FirecrackerBurstPayload> TYPE = new Type<>(YearEcho.id("firecracker_burst"));
	private static final Type<FirecrackerBurstPayload> PRIME_TYPE = new Type<>(YearEcho.id("firecracker_prime"));

	public FirecrackerBurstPayload(Vec3 position) {
		this(position, Style.STANDARD);
	}

	public FirecrackerBurstPayload(Vec3 position, Style style) {
		this.position = position;
		this.style = style == null ? Style.STANDARD : style;
	}

	public FirecrackerBurstPayload(double x, double y, double z) {
		this(new Vec3(x, y, z), Style.STANDARD);
	}

	public static void register(RegisterPayloadHandlersEvent event, IPayloadHandler<FirecrackerBurstPayload> handler) {
		event.registrar("1").playToClient(TYPE, STREAM_CODEC, handler);
		event.registrar("1").optional().playToClient(PRIME_TYPE, STREAM_CODEC, handler);
	}

	@Override
	public @NotNull Type<FirecrackerBurstPayload> type() {
		return style.isPriming() ? PRIME_TYPE : TYPE;
	}

	@Override
	public boolean equals(Object other) {
		if (this == other) {
			return true;
		}
		if (!(other instanceof FirecrackerBurstPayload(Vec3 position1, Style style1))) {
			return false;
		}
		return Objects.equals(position, position1) && style == style1;
	}

	@Override
	public @NotNull String toString() {
		return "FirecrackerBurstPayload[position=" + position + ", style=" + style + "]";
	}

	// 客户端纸屑的扩散半径以格计，速度以格每刻计。
	public enum Style {
		STANDARD,
		WATER,
		MATCH,
		SNAP,
		STRING_POP,
		STRING_FINALE,
		TUBE_LAUNCH,
		LAUNCH,
		PRIME,
		TWO_STAGE_PRIME,
		INSTANT,
		LARGE,
		FIREWORK;

		public static Style fromId(int id) {
			Style[] values = values();
			return id >= 0 && id < values.length ? values[id] : STANDARD;
		}

		public BlastProfile blast() {
			return BlastProfile.forStyle(this);
		}

		public boolean isPriming() {
			return this == PRIME || this == TWO_STAGE_PRIME;
		}
	}
}
