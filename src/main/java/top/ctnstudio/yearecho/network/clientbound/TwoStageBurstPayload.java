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

public record TwoStageBurstPayload(
		Vec3 position,
		boolean aerial,
		List<FireworkExplosion> explosions) implements CustomPacketPayload {
	private static final Type<TwoStageBurstPayload> TYPE = new Type<>(YearEcho.id("two_stage_visual_burst"));
	private static final StreamCodec<ByteBuf, TwoStageBurstPayload> STREAM_CODEC = StreamCodec.composite(
			ModStreamCodecs.VEC3_STREAM_CODEC, TwoStageBurstPayload::position,
			ByteBufCodecs.BOOL, TwoStageBurstPayload::aerial,
			FireworkExplosion.STREAM_CODEC.apply(ByteBufCodecs.list()), TwoStageBurstPayload::explosions,
			TwoStageBurstPayload::new);

	public TwoStageBurstPayload(Vec3 position, boolean aerial) {
		this(position, aerial, List.of());
	}

	public TwoStageBurstPayload(Vec3 position, boolean aerial, List<FireworkExplosion> explosions) {
		this.position = position;
		this.aerial = aerial;
		this.explosions = explosions == null ? List.of() : List.copyOf(explosions);
	}

	public static void register(RegisterPayloadHandlersEvent event, IPayloadHandler<TwoStageBurstPayload> handler) {
		event.registrar("1").playToClient(TYPE, STREAM_CODEC, handler);
	}

	@Override
	public @NotNull Type<TwoStageBurstPayload> type() {
		return TYPE;
	}
}
