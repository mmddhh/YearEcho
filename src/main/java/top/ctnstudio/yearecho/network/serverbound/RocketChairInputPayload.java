package top.ctnstudio.yearecho.network.serverbound;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.entity.firework.RocketChairEntity;

@EventBusSubscriber(modid = YearEcho.MOD_ID)
public record RocketChairInputPayload(boolean thrust, boolean brake, int steer, float lookYaw, float lookPitch,
                                      boolean dismountPressed) implements CustomPacketPayload {
	private static final Type<RocketChairInputPayload> TYPE = new Type<>(YearEcho.id("rocket_chair_input"));
	private static final StreamCodec<ByteBuf, RocketChairInputPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.BOOL, RocketChairInputPayload::thrust, ByteBufCodecs.BOOL, RocketChairInputPayload::brake,
			ByteBufCodecs.VAR_INT, RocketChairInputPayload::steer, ByteBufCodecs.FLOAT, RocketChairInputPayload::lookYaw,
			ByteBufCodecs.FLOAT, RocketChairInputPayload::lookPitch, ByteBufCodecs.BOOL, RocketChairInputPayload::dismountPressed,
			RocketChairInputPayload::new);

	@SubscribeEvent
	public static void register(RegisterPayloadHandlersEvent event) {
		event.registrar("1").playToServer(TYPE, CODEC, (packet, context) -> {
			var player = context.player();
			if (!(player.getVehicle() instanceof RocketChairEntity chair)) return;
			if (packet.dismountPressed) {
				player.stopRiding();
			} else if (Float.isFinite(packet.lookYaw) && Float.isFinite(packet.lookPitch)) {
				chair.control(packet);
			}
		});
	}

	@Override
	public Type<RocketChairInputPayload> type() {
		return TYPE;
	}
}
