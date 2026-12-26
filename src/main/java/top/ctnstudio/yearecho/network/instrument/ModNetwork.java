package top.ctnstudio.yearecho.network.instrument;

import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.client.instrument.PerformanceAudio;
import top.ctnstudio.yearecho.common.music.InstrumentType;
import top.ctnstudio.yearecho.common.item.instrument.InstrumentItem;
import top.ctnstudio.yearecho.common.item.instrument.SheetMusicItem;
import top.ctnstudio.yearecho.common.music.MusicSequence;
import top.ctnstudio.yearecho.common.music.NoteEvent;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.UUID;

public final class ModNetwork {
	public static final int MAX_EVENTS = 2048;

	public static void register(RegisterPayloadHandlersEvent event) {
		var registrar = event.registrar("3");
		EnsembleNetwork.register(registrar);
		registrar.playToServer(StandNote.TYPE, StandNote.CODEC, (message, context) -> {
			ServerPlayer player = (ServerPlayer) context.player();
			Note note = message.note();
			if (note.key() == -1) return;
			if (note.instrument() != InstrumentType.GUZHENG.performanceId()
					|| !InstrumentType.GUZHENG.isKeyValid(note.octave(), note.key())
					|| !top.ctnstudio.yearecho.common.block.festival.GuzhengStandBlock.playable(player.level(), message.pos(), player)) return;
			PacketDistributor.sendToPlayersTrackingEntity(player, new StandSound(player.getUUID(), message));
		});
		registrar.playToClient(StandSound.TYPE, StandSound.CODEC, (message, context) ->
				PerformanceAudio.playAt(message.player(), message.sound().pos().getCenter(), null, message.sound().note()));
		registrar.playToServer(Note.TYPE, Note.CODEC, (message, context) ->
				handleNote((ServerPlayer) context.player(), message));
		registrar.playToClient(HeardNote.TYPE, HeardNote.CODEC, (message, context) ->
				PerformanceAudio.hear(message));
		registrar.playToServer(SaveScore.TYPE, SaveScore.CODEC, (message, context) ->
				saveScore((ServerPlayer) context.player(), message.score(), InteractionHand.OFF_HAND, -1, false));
		registrar.playToServer(EditScore.TYPE, EditScore.CODEC, (message, context) ->
				saveScore((ServerPlayer) context.player(), message.score(), message.hand(), message.slot(), true));
	}

	private static void handleNote(ServerPlayer player, Note note) {
		if (note.key() != -1) {
			if (!(player.getMainHandItem().getItem() instanceof InstrumentItem instrument)
					|| !instrument.canPlayInHand()
					|| instrument.getType().performanceId() != note.instrument()
					|| !instrument.getType().isKeyValid(note.octave(), note.key())) {
				return;
			}
		}
		PacketDistributor.sendToPlayersTrackingEntity(player, new HeardNote(player.getUUID(), note));
	}

	private static void saveScore(ServerPlayer player, CompoundTag tag, InteractionHand hand, int slot, boolean editing) {
		if (hand == InteractionHand.MAIN_HAND && player.getInventory().selected != slot) return;
		ItemStack sheet = player.getItemInHand(hand);
		if (!SheetMusicItem.canRecord(sheet)) return;
		if (!editing && !SheetMusicItem.blank(sheet)) return;
		MusicSequence score = MusicSequence.fromNBT(tag);
		if (score == null || (!editing && (score.getNoteCount() == 0 || score.hasExplicitRests()))) return;
		int id = score.getInstrumentOrdinal();
		InstrumentType type = InstrumentType.byPerformanceId(id);
		if (type == null) return;

		long previous = 0;
		for (NoteEvent event : score.getEvents()) {
			long time = event.getTimestamp();
			boolean rest = editing && score.hasExplicitRests() && event.getKey() == 0
					&& event.getOctave() >= 0 && event.getOctave() < type.getOctaveCount();
			if (time < previous || time > 600_000 || event.getInstrumentOrdinal() != id
					|| (!rest && !type.isKeyValid(event.getOctave(), event.getKey() - 1))) return;
			previous = time;
		}
		if (score.getTotalDurationMillis() != previous) return;
		SheetMusicItem.write(sheet, score);
		player.getInventory().setChanged();
		if (editing) player.displayClientMessage(
				net.minecraft.network.chat.Component.translatable("message.yearecho.saved", score.getNoteCount()), true);
	}

	public record EditScore(InteractionHand hand, int slot, CompoundTag score) implements CustomPacketPayload {
		public static final Type<EditScore> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(YearEcho.MOD_ID, "edit_score"));
		public static final StreamCodec<io.netty.buffer.ByteBuf, EditScore> CODEC = StreamCodec.composite(
				ByteBufCodecs.BOOL.map(main -> main ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND,
						hand -> hand == InteractionHand.MAIN_HAND), EditScore::hand,
				ByteBufCodecs.VAR_INT, EditScore::slot, ByteBufCodecs.COMPOUND_TAG, EditScore::score, EditScore::new);
		@Override public Type<EditScore> type() { return TYPE; }
	}

	public record Note(int instrument, int octave, int key, boolean start, boolean shortBow) implements CustomPacketPayload {
		public Note(int instrument, int octave, int key, boolean start) {
			this(instrument, octave, key, start, false);
		}

		public static final Type<Note> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(YearEcho.MOD_ID, "note"));
		public static final StreamCodec<io.netty.buffer.ByteBuf, Note> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, Note::instrument, ByteBufCodecs.VAR_INT, Note::octave,
				ByteBufCodecs.VAR_INT, Note::key, ByteBufCodecs.BOOL, Note::start, ByteBufCodecs.BOOL, Note::shortBow, Note::new);
		@Override public Type<Note> type() { return TYPE; }
	}

	public record StandNote(net.minecraft.core.BlockPos pos, Note note) implements CustomPacketPayload {
		public static final Type<StandNote> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(YearEcho.MOD_ID, "stand_note"));
		public static final StreamCodec<io.netty.buffer.ByteBuf, StandNote> CODEC = StreamCodec.composite(
				net.minecraft.core.BlockPos.STREAM_CODEC, StandNote::pos, Note.CODEC, StandNote::note, StandNote::new);
		@Override public Type<StandNote> type() { return TYPE; }
	}

	public record StandSound(UUID player, StandNote sound) implements CustomPacketPayload {
		public static final Type<StandSound> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(YearEcho.MOD_ID, "stand_sound"));
		public static final StreamCodec<io.netty.buffer.ByteBuf, StandSound> CODEC = StreamCodec.composite(
				UUIDUtil.STREAM_CODEC, StandSound::player, StandNote.CODEC, StandSound::sound, StandSound::new);
		@Override public Type<StandSound> type() { return TYPE; }
	}

	public record HeardNote(UUID player, Note note) implements CustomPacketPayload {
		public static final Type<HeardNote> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(YearEcho.MOD_ID, "heard_note"));
		public static final StreamCodec<io.netty.buffer.ByteBuf, HeardNote> CODEC = StreamCodec.composite(
				UUIDUtil.STREAM_CODEC, HeardNote::player, Note.CODEC, HeardNote::note, HeardNote::new);
		@Override public Type<HeardNote> type() { return TYPE; }
	}

	public record SaveScore(CompoundTag score) implements CustomPacketPayload {
		public static final Type<SaveScore> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(YearEcho.MOD_ID, "save_score"));
		public static final StreamCodec<io.netty.buffer.ByteBuf, SaveScore> CODEC =
				ByteBufCodecs.COMPOUND_TAG.map(SaveScore::new, SaveScore::score);
		@Override public Type<SaveScore> type() { return TYPE; }
	}
}
