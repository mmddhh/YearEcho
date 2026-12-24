package top.ctnstudio.yearecho.network.serverbound;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.world.entity.firework.RocketChairEntity;

public record RocketChairInputPayload(float lookYaw, float lookPitch, boolean ignite, boolean dismountPressed) implements CustomPacketPayload {
	private static final Type<RocketChairInputPayload> TYPE = new Type<>(YearEcho.id("rocket_chair_input"));
	private static final StreamCodec<ByteBuf, RocketChairInputPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.FLOAT, RocketChairInputPayload::lookYaw, ByteBufCodecs.FLOAT, RocketChairInputPayload::lookPitch,
			ByteBufCodecs.BOOL, RocketChairInputPayload::ignite, ByteBufCodecs.BOOL, RocketChairInputPayload::dismountPressed,
			RocketChairInputPayload::new);

	public static void register(RegisterPayloadHandlersEvent event) {
		event.registrar("2").playToServer(TYPE, CODEC, (packet, context) -> {
			var player = context.player();
			if (!(player.getVehicle() instanceof RocketChairEntity chair)) { return; }
			if (packet.dismountPressed) {
				player.stopRiding();
				return;
			}
			if (Float.isFinite(packet.lookYaw) && Float.isFinite(packet.lookPitch)) {
				chair.control(packet);
			}
		});
	}

	@Override
	public Type<RocketChairInputPayload> type() {
		return TYPE;
	}
}
