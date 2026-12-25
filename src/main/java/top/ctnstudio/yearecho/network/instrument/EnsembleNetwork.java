package top.ctnstudio.yearecho.network.instrument;

import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import top.ctnstudio.yearecho.client.instrument.EnsembleScreen;
import top.ctnstudio.yearecho.client.instrument.EnsemblePlayback;
import top.ctnstudio.yearecho.common.item.instrument.EnsembleScoreItem;
import top.ctnstudio.yearecho.common.music.EnsembleScore;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class EnsembleNetwork {
	public static void register(PayloadRegistrar registrar) {
		registrar.playToServer(Action.TYPE, Action.CODEC, (message, context) -> {
			ServerPlayer player = (ServerPlayer) context.player();
			if (message.action().equals("save") || message.action().equals("host")) {
				var hand = message.argument() == 0 ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
				var stack = player.getItemInHand(hand);
				if (!(stack.getItem() instanceof EnsembleScoreItem)) return;
				if (message.action().equals("save")) {
					var score = EnsembleScore.read(message.data().getCompound("score"));
					if (score != null && (hand == InteractionHand.OFF_HAND
							|| message.data().getInt("slot") == player.getInventory().selected)) {
						stack.set(YearEchoDataComponents.ENSEMBLE_DATA.get(), score.write());
						player.getInventory().setChanged();
					}
				} else {
					EnsembleSession.host(player, EnsembleScoreItem.read(stack));
				}
				return;
			}
			if (message.action().equals("quick_start")) {
				var pos = message.data().contains("stand", net.minecraft.nbt.Tag.TAG_LONG)
						? net.minecraft.core.BlockPos.of(message.data().getLong("stand")) : null;
				EnsembleSession.quickStart(player, pos);
			} else {
				EnsembleSession.action(player, message.action(), message.argument());
			}
		});
		registrar.playToClient(Playback.TYPE, Playback.CODEC, (message, context) -> EnsemblePlayback.receive(message.data()));
		registrar.playToClient(Status.TYPE, Status.CODEC, (message, context) -> EnsembleScreen.receive(message.data()));
	}

	public record Action(String action, int argument, CompoundTag data) implements CustomPacketPayload {
		public static final Type<Action> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(YearEcho.MOD_ID, "ensemble_action"));
		public static final StreamCodec<io.netty.buffer.ByteBuf, Action> CODEC = StreamCodec.composite(
				ByteBufCodecs.stringUtf8(16), Action::action, ByteBufCodecs.VAR_INT, Action::argument,
				ByteBufCodecs.COMPOUND_TAG, Action::data, Action::new);
		@Override public Type<Action> type() { return TYPE; }
	}

	public record Playback(CompoundTag data) implements CustomPacketPayload {
		public static final Type<Playback> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(YearEcho.MOD_ID, "ensemble_playback"));
		public static final StreamCodec<io.netty.buffer.ByteBuf, Playback> CODEC =
				ByteBufCodecs.COMPOUND_TAG.map(Playback::new, Playback::data);
		@Override public Type<Playback> type() { return TYPE; }
	}

	public record Status(CompoundTag data) implements CustomPacketPayload {
		public static final Type<Status> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(YearEcho.MOD_ID, "ensemble_status"));
		public static final StreamCodec<io.netty.buffer.ByteBuf, Status> CODEC =
				ByteBufCodecs.COMPOUND_TAG.map(Status::new, Status::data);
		@Override public Type<Status> type() { return TYPE; }
	}
}
