package top.ctnstudio.yearecho.common.firework;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import top.ctnstudio.yearecho.YearEcho;

public record ShowPayload(BlockPos pos, int revision, String data) implements CustomPacketPayload {
	private static final Type<ShowPayload> TYPE = new Type<>(YearEcho.id("firework_program"));
	private static final StreamCodec<ByteBuf, ShowPayload> CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC, ShowPayload::pos, ByteBufCodecs.INT, ShowPayload::revision,
			ByteBufCodecs.stringUtf8(2048), ShowPayload::data, ShowPayload::new);

	public static void register(RegisterPayloadHandlersEvent event) {
		event.registrar("1").playToServer(TYPE, CODEC, (packet, context) ->
				ShowEditing.save(context.player(), packet.pos(), packet.revision(), packet.data()));
	}

	@Override
	public Type<ShowPayload> type() {
		return TYPE;
	}
}
