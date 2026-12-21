package top.ctnstudio.yearecho.network.clientbound;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadHandler;
import org.jetbrains.annotations.NotNull;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.util.ModStreamCodecs;

import java.util.List;

public record FireworkBurstPayload(
		Vec3 position,
		boolean large,
		List<FireworkExplosion> explosions) implements CustomPacketPayload {
	private static final Type<FireworkBurstPayload> TYPE = new Type<>(YearEcho.id("firework_visual_burst"));
	private static final StreamCodec<ByteBuf, FireworkBurstPayload> STREAM_CODEC = StreamCodec.composite(
			ModStreamCodecs.VEC3_STREAM_CODEC, FireworkBurstPayload::position,
			ByteBufCodecs.BOOL, FireworkBurstPayload::large,
			FireworkExplosion.STREAM_CODEC.apply(ByteBufCodecs.list()), FireworkBurstPayload::explosions,
			FireworkBurstPayload::new);

	public FireworkBurstPayload(Vec3 position, boolean large) {
		this(position, large, List.of());
	}

	public FireworkBurstPayload(Vec3 position, boolean large, List<FireworkExplosion> explosions) {
		this.position = position;
		this.large = large;
		this.explosions = explosions == null ? List.of() : List.copyOf(explosions);
	}

	public static void register(RegisterPayloadHandlersEvent event, IPayloadHandler<FireworkBurstPayload> handler) {
		event.registrar("1").playToClient(TYPE, STREAM_CODEC, handler);
	}

	@Override
	public @NotNull Type<FireworkBurstPayload> type() {
		return TYPE;
	}
}
