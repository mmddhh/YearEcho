package top.ctnstudio.yearecho.network.clientbound;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadHandler;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.util.ModStreamCodecs;

public record RocketChairBloomPayload(Vec3 position, boolean large, ItemStack star) implements CustomPacketPayload {
	private static final Type<RocketChairBloomPayload> TYPE = new Type<>(YearEcho.id("rocket_chair_bloom"));
	private static final StreamCodec<RegistryFriendlyByteBuf, RocketChairBloomPayload> CODEC = StreamCodec.composite(
			ModStreamCodecs.VEC3_STREAM_CODEC, RocketChairBloomPayload::position, ByteBufCodecs.BOOL, RocketChairBloomPayload::large,
			ItemStack.OPTIONAL_STREAM_CODEC, RocketChairBloomPayload::star, RocketChairBloomPayload::new);

	public static void register(RegisterPayloadHandlersEvent event, IPayloadHandler<RocketChairBloomPayload> handler) {
		event.registrar("1").playToClient(TYPE, CODEC, handler);
	}

	@Override
	public Type<RocketChairBloomPayload> type() {
		return TYPE;
	}
}
