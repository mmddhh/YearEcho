package top.ctnstudio.yearecho.network.serverbound;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.inventory.RedEnvelopeMenu;

public final class SealEnvelopePayload implements CustomPacketPayload {
	private static final Type<SealEnvelopePayload> TYPE = new Type<>(YearEcho.id("seal_envelope"));
	private static final StreamCodec<ByteBuf, SealEnvelopePayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.INT, packet -> packet.menuId,
			ByteBufCodecs.stringUtf8(RedEnvelopeMenu.MAX_WISH), packet -> packet.wish, SealEnvelopePayload::new);
	private final int menuId;
	private final String wish;

	public SealEnvelopePayload(int menuId, String wish) {
		this.menuId = menuId;
		this.wish = wish;
	}

	public static void register(RegisterPayloadHandlersEvent event) {
		event.registrar("1").playToServer(TYPE, CODEC, (packet, context) -> {
			if (context.player() instanceof ServerPlayer player && player.containerMenu instanceof RedEnvelopeMenu menu
					&& menu.containerId == packet.menuId) {
				menu.seal(player, packet.wish);
			}
		});
	}

	@Override
	public Type<SealEnvelopePayload> type() {
		return TYPE;
	}
}
