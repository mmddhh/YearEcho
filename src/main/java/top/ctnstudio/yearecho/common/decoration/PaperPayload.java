package top.ctnstudio.yearecho.common.decoration;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import top.ctnstudio.yearecho.YearEcho;

public record PaperPayload(BlockPos pos, int revision, String data) implements CustomPacketPayload {
	private static final Type<PaperPayload> TYPE = new Type<>(YearEcho.id("paper_ink"));
	private static final StreamCodec<ByteBuf, PaperPayload> CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC, PaperPayload::pos, ByteBufCodecs.INT, PaperPayload::revision,
			ByteBufCodecs.stringUtf8(Ink.MAX_DATA), PaperPayload::data, PaperPayload::new);

	public static void register(RegisterPayloadHandlersEvent event) {
		event.registrar("1").playToServer(TYPE, CODEC, (packet, context) ->
				PaperRun.save(context.player(), packet.pos(), packet.revision(), packet.data()));
	}

	@Override
	public Type<PaperPayload> type() {
		return TYPE;
	}
}
