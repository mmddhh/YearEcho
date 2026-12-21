package top.ctnstudio.yearecho.common.gameplay.granular;

import io.netty.handler.codec.DecoderException;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadHandler;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.entity.firecracker.FlyingBasinEntity;

import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * 实时运动由 GrainMessage 同步。这里的限量更新用于交接记录和同步给新进入视野的玩家。
 */
public record GrainSync(int kind, ResourceLocation dimension, UUID namespace, long key, long version,
                        long tick, GrainSnapshot snapshot) implements CustomPacketPayload {
	public static final int REQUEST = 0, UPDATE = 1, DATA = 2, ACK = 3, HAND = 4, PAN = 5, BASIN = 6, CLEAR = 7;
	public static final UUID UNASSIGNED = new UUID(0, 0);
	private static final Type<GrainSync> TYPE = new Type<>(YearEcho.id("grain_snapshot"));
	private static final Map<ServerPlayer, Allowance> ALLOWANCES = new WeakHashMap<>();
	private static final StreamCodec<FriendlyByteBuf, GrainSync> CODEC = StreamCodec.of((buffer, packet) -> {
		buffer.writeByte(packet.kind);
		buffer.writeResourceLocation(packet.dimension);
		buffer.writeUUID(packet.namespace);
		buffer.writeLong(packet.key);
		buffer.writeVarLong(packet.version);
		buffer.writeVarLong(packet.tick);
		buffer.writeVarInt(packet.snapshot.bins().size());
		for (var bin : packet.snapshot.bins()) {
			buffer.writeInt(bin.cell());
			buffer.writeVarInt(Block.getId(bin.state()));
			buffer.writeVarInt(bin.packedAmount());
		}
	}, buffer -> {
		int kind = buffer.readUnsignedByte();
		var dimension = buffer.readResourceLocation();
		var namespace = buffer.readUUID();
		long key = buffer.readLong(), version = buffer.readVarLong(), tick = buffer.readVarLong();
		int size = buffer.readVarInt();
		if (size < 0 || size > GrainSnapshot.MAX_BINS) {
			throw new DecoderException("Invalid grain histogram size");
		}
		var bins = new ArrayList<GrainSnapshot.Bin>(size);
		for (int i = 0; i < size; i++) {
			int cell = buffer.readInt(), id = buffer.readVarInt();
			var state = Block.stateById(id);
			if (Block.getId(state) != id) {
				throw new DecoderException("Invalid grain state");
			}
			bins.add(GrainSnapshot.Bin.unpack(cell, state, buffer.readVarInt()));
		}
		return new GrainSync(kind, dimension, namespace, key, version, tick, new GrainSnapshot(bins));
	});

	public static void register(RegisterPayloadHandlersEvent event, IPayloadHandler<GrainSync> client) {
		event.registrar("1").playBidirectional(TYPE, CODEC, (packet, context) -> {
			if (context.player() instanceof ServerPlayer player) {
				GrainSync reply = packet.apply(player);
				if (reply != null) {
					context.reply(reply);
				}
			} else if (packet.kind == DATA || packet.kind == ACK || packet.kind == CLEAR) {
				client.handle(packet, context);
			}
		});
	}

	// 由离区块中心最近的观察者上传。距离相同时，两端都按 UUID 决定顺序。
	public static boolean writer(Player player, ChunkPos chunk) {
		double x = chunk.getMiddleBlockX(), z = chunk.getMiddleBlockZ();
		double distance = player.distanceToSqr(x, player.getY(), z);
		for (Player other : player.level().players()) {
			if (other == player || other.isSpectator()) {
				continue;
			}
			double candidate = other.distanceToSqr(x, other.getY(), z);
			if (candidate < distance || candidate == distance && other.getUUID().compareTo(player.getUUID()) < 0) {
				return false;
			}
		}
		return true;
	}

	public static boolean owns(Player player, Vec3 center) {
		Level level = player.level();
		return level.getNearestPlayer(center.x, center.y, center.z, 12, false) == player;
	}

	@Override
	public Type<GrainSync> type() {
		return TYPE;
	}

	private GrainSync apply(ServerPlayer player) {
		var level = player.serverLevel();
		long now = level.getGameTime();
		if (!dimension.equals(level.dimension().location()) || !ALLOWANCES.computeIfAbsent(player, p -> new Allowance()).accept(now)) {
			return null;
		}
		if (kind >= HAND && kind <= BASIN) {
			if (!player.isSpectator() && snapshot.valid(true)) {
				storeVessel(player);
			}
			return null;
		}
		if (kind != REQUEST && kind != UPDATE) {
			return null;
		}
		ChunkPos chunk = new ChunkPos(key);
		if (Math.abs((long) chunk.x - player.chunkPosition().x) > 4 || Math.abs((long) chunk.z - player.chunkPosition().z) > 4
				|| !level.hasChunk(chunk.x, chunk.z)) {
			return null;
		}
		var ledger = RegionLedger.get(level);
		var entry = ledger.find(key, now);
		boolean accepted = false;
		if (kind == UPDATE) {
			if (player.isSpectator() || !namespace.equals(ledger.namespace()) || !snapshot.valid(false)) {
				return null;
			}
			if (!writer(player, chunk)) {
				return null;
			}
			for (var bin : snapshot.bins()) {
				int y = ((bin.cell() >>> 12) & 16383) / 4 - 2048;
				if (level.isOutsideBuildHeight(y)) {
					return null;
				}
			}
			accepted = version == (entry == null ? 0 : entry.version());
			if (accepted) {
				entry = ledger.update(key, now, version, snapshot);
			}
		}
		return new GrainSync(accepted ? ACK : DATA, dimension, ledger.namespace(), key, entry == null ? 0 : entry.version(),
				entry == null ? now : entry.tick(), accepted || entry == null ? GrainSnapshot.EMPTY : entry.snapshot());
	}

	private void storeVessel(ServerPlayer player) {
		var level = player.serverLevel();
		if (version <= 0 || version > 0x800000) {
			return;
		}
		if (kind == HAND) {
			if (key != player.getId()) {
				return;
			}
			for (var stack : player.getHandSlots()) {
				if (GrainTool.vessel(stack) && GrainTool.vesselId(stack) == version && GrainSnapshot.read(stack).fingerprint() == tick) {
					snapshot.write(stack);
					return;
				}
			}
		} else if (kind == PAN) {
			BlockPos pos = BlockPos.of(key);
			if (level.hasChunkAt(pos) && owns(player, pos.getCenter()) && level.getBlockEntity(pos) instanceof GrainCell cell
					&& cell.key() == version && cell.cargo().fingerprint() == tick) {
				cell.cargo(snapshot);
			}
		} else if (level.getEntity((int) key) instanceof FlyingBasinEntity basin && !basin.isBucket() && basin.isAlive()
				&& basin.vesselId() == version && owns(player, basin.position()) && basin.cargo().fingerprint() == tick) {
			basin.cargo(snapshot);
		}
	}

	private static final class Allowance {
		private long window;
		private int count;

		boolean accept(long now) {
			if (now < window || now - window >= 20) {
				window = now;
				count = 0;
			}
			return ++count <= 48;
		}
	}
}
