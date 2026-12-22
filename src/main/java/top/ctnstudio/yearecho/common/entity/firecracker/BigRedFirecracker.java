package top.ctnstudio.yearecho.common.entity.firecracker;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import top.ctnstudio.yearecho.common.decoration.IncenseItem;
import top.ctnstudio.yearecho.common.entity.firecracker.BigRedPhysics.Section;
import top.ctnstudio.yearecho.common.gameplay.firecracker.fuse.FuseState;
import top.ctnstudio.yearecho.common.item.firecracker.BigRedFirecrackerItem;
import top.ctnstudio.yearecho.network.clientbound.FirecrackerBurstPayload.Style;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;
import top.ctnstudio.yearecho.registry.YearEchoItems;
import top.ctnstudio.yearecho.registry.YearEchoSounds;
import top.ctnstudio.yearecho.server.firecracker.FirecrackerExplosion;
import top.ctnstudio.yearecho.server.firecracker.FuseExposure;
import top.ctnstudio.yearecho.server.firecracker.PyroProgress;
import top.ctnstudio.yearecho.util.entity.PropInteractionUtil;
import top.ctnstudio.yearecho.util.firecracker.FirecrackerWaterproof;
import top.ctnstudio.yearecho.util.firecracker.FuseIgnitionUtil;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class BigRedFirecracker extends Entity {
	public static final float HEIGHT = 0.1875F;
	public static final int CAPACITY = 200;
	public static final int INITIAL_DELAY = 20;
	public static final int POP_INTERVAL = 2;
	public static final double SECTION_STEP = 0.25;
	private static final double MARGIN = 0.18;
	private static final EntityDataAccessor<Optional<UUID>> HOLDER = SynchedEntityData.defineId(
			BigRedFirecracker.class, EntityDataSerializers.OPTIONAL_UUID);
	private static final EntityDataAccessor<Boolean> OFF_HAND = SynchedEntityData.defineId(
			BigRedFirecracker.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<CompoundTag> STATE = SynchedEntityData.defineId(
			BigRedFirecracker.class, EntityDataSerializers.COMPOUND_TAG);
	private static final EntityDataAccessor<CompoundTag> POSITIONS = SynchedEntityData.defineId(
			BigRedFirecracker.class, EntityDataSerializers.COMPOUND_TAG);

	private final List<Section> sections = new ArrayList<>(List.of(new Section(Vec3.ZERO)));
	private int selectedSlot;
	private int firstIndex;
	private boolean sleeping;
	private boolean dirty = true;
	private boolean receivedPositions;
	private long lastUpdate;
	private int lerpTicks = 1;

	public BigRedFirecracker(EntityType<? extends BigRedFirecracker> type, Level level) {
		super(type, level);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(HOLDER, Optional.empty());
		builder.define(OFF_HAND, false);
		builder.define(STATE, new CompoundTag());
		builder.define(POSITIONS, new CompoundTag());
	}

	public static @Nullable BigRedFirecracker from(@Nullable Entity entity) {
		return entity instanceof BigRedFirecracker red && red.isAlive() ? red : null;
	}

	public static @Nullable BigRedFirecracker pulledBy(Player player) {
		for (var red : near(player.level(), player.getBoundingBox().inflate(6))) {
			if (red.holder() == player) return red;
		}
		return null;
	}

	public @Nullable Player holder() {
		return entityData.get(HOLDER).map(level()::getPlayerByUUID).orElse(null);
	}

	public InteractionHand hand() {
		return entityData.get(OFF_HAND) ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
	}

	public int size() {
		return sections.size();
	}

	public Section section(int index) {
		return sections.get(index);
	}

	public boolean isBurning() {
		return sections.stream().anyMatch(Section::burning);
	}

	public static boolean place(ServerLevel server, Player player, InteractionHand hand, Vec3 origin) {
		return place(server, player, hand, origin, null);
	}

	public static boolean place(ServerLevel server, Player player, InteractionHand hand, Vec3 origin, @Nullable BlockPos pin) {
		ItemStack stack = player.getItemInHand(hand);
		if (!stack.is(YearEchoItems.BIG_RED_FIRECRACKER.get()) || pulledBy(player) != null) return false;
		var red = new BigRedFirecracker(YearEchoEntityTypes.BIG_RED_FIRECRACKER.get(), server);
		red.setPos(origin);
		Section start = red.section(0);
		start.waxed = FirecrackerWaterproof.hasCoating(stack);
		start.pinBlock = pin;
		var fuse = stack.get(YearEchoDataComponents.FUSE);
		if (fuse != null) {
			Vec3 direction = player.getLookAngle().multiply(1, 0, 1).normalize();
			for (int i = 1; i < BigRedFirecrackerItem.remaining(stack); i++) {
				Vec3 last = red.sections.getLast().pos;
				Vec3 next = BigRedPhysics.feedPoint(server, last, last.add(direction));
				if (next.distanceToSqr(last) < 0.01) direction = direction.yRot((float) Math.PI / 2);
				red.append(next);
			}
		}
		red.refreshBounds();
		if (!server.addFreshEntity(red) || red.isRemoved()) return false;
		if (pin != null) player.getOffhandItem().consume(1, player);
		if (fuse != null) {
			red.light(server, start, fuse.owner(), Math.min(INITIAL_DELAY, fuse.remaining(FuseState.now(server))));
			PyroProgress.transferred(server, red, fuse);
			stack.shrink(1);
		} else {
			red.selectedSlot = player.getInventory().selected;
			red.entityData.set(HOLDER, Optional.of(player.getUUID()));
			red.entityData.set(OFF_HAND, hand == InteractionHand.OFF_HAND);
			red.consume(player, stack, 1);
		}
		red.sync();
		server.playSound(null, BlockPos.containing(origin), SoundEvents.WOOL_PLACE, SoundSource.BLOCKS, .85F, 1);
		return true;
	}

	private void append(Vec3 point) {
		Section next = new Section(point);
		next.waxed = sections.getLast().waxed;
		sections.add(next);
		dirty = true;
	}

	private void consume(Player player, ItemStack stack, int count) {
		int left = player.getAbilities().instabuild ? CAPACITY - size() : BigRedFirecrackerItem.remaining(stack) - count;
		player.displayClientMessage(Component.translatable("message.yearecho.big_red_firecracker_length",
				stack.getHoverName(), left, CAPACITY), true);
		if (!player.getAbilities().instabuild) {
			if (left == 0) stack.shrink(1);
			else BigRedFirecrackerItem.setRemaining(stack, left);
		}
		if (left == 0 || size() == CAPACITY) finishPull();
	}

	private @Nullable Vec3 pull() {
		Player player = holder();
		if (player == null || !player.isAlive() || player.isSpectator() || player.getInventory().selected != selectedSlot
				|| !player.getItemInHand(hand()).is(YearEchoItems.BIG_RED_FIRECRACKER.get())) {
			finishPull();
			return null;
		}
		Vec3 target = FuseExposure.handPoint(player, hand());
		if (target.distanceToSqr(sections.getLast().pos) > 64) {
			finishPull();
			return null;
		}
		var stack = player.getItemInHand(hand());
		int limit = Math.min(CAPACITY - size(), BigRedFirecrackerItem.remaining(stack));
		int count = 0;
		while (count < limit) {
			Vec3 last = sections.getLast().pos;
			if (last.distanceToSqr(target) <= SECTION_STEP * SECTION_STEP + 1E-8) break;
			Vec3 next = BigRedPhysics.feedPoint(level(), last, target);
			if (next.distanceToSqr(last) < SECTION_STEP * SECTION_STEP * 0.9) break;
			append(next);
			count++;
		}
		if (count > 0 || tickCount % 20 == 0) consume(player, stack, count);
		return entityData.get(HOLDER).isPresent() ? target : null;
	}

	private void finishPull() {
		Player player = holder();
		if (player != null) {
			player.displayClientMessage(Component.literal("✔ ").append(YearEchoItems.BIG_RED_FIRECRACKER.get().getDescription())
					.append("  ").append(Component.translatable("tooltip.yearecho.big_red", size(), CAPACITY)), true);
		}
		entityData.set(HOLDER, Optional.empty());
		entityData.set(OFF_HAND, false);
		sleeping = false;
	}

	@Override
	public void setPos(double x, double y, double z) {
		super.setPos(x, y, z);
		if (sections != null && size() == 1 && !receivedPositions) {
			if (!section(0).pos.equals(position())) section(0).pos = section(0).prevPos = position();
			setBoundingBox(new AABB(position(), position()).inflate(MARGIN));
		}
	}

	private void refreshBounds() {
		Vec3 first = section(0).pos;
		double minX = first.x, minY = first.y, minZ = first.z, maxX = first.x, maxY = first.y, maxZ = first.z;
		double x = 0, y = 0, z = 0;
		for (var node : sections) {
			Vec3 p = node.pos;
			minX = Math.min(minX, p.x);
			minY = Math.min(minY, p.y);
			minZ = Math.min(minZ, p.z);
			maxX = Math.max(maxX, p.x);
			maxY = Math.max(maxY, p.y);
			maxZ = Math.max(maxZ, p.z);
			x += p.x;
			y += p.y;
			z += p.z;
		}
		setPosRaw(x / size(), y / size(), z / size());
		setBoundingBox(new AABB(minX, minY, minZ, maxX, maxY, maxZ).inflate(MARGIN));
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		double range = 64 + size() * SECTION_STEP;
		return distance < range * range;
	}

	@Override
	public boolean isPickable() {
		return isAlive();
	}

	@Override
	public boolean canUsePortal(boolean allowPassengers) {
		return false;
	}

	@Override
	protected boolean updateInWaterStateAndDoFluidPushing() {
		// 整串包围盒包含大片空地。水和熔岩仅在各节接触处判定。
		return false;
	}

	@Override
	public void tick() {
		super.tick();
		if (!(level() instanceof ServerLevel server) || isRemoved()) return;
		Vec3 hand = entityData.get(HOLDER).isPresent() ? pull() : null;
		kick(server);
		if (sleeping && (tickCount + getId()) % 10 != 0) return;
		for (var node : sections) {
			if (node.pinned() && server.hasChunkAt(node.pinBlock) && server.getBlockState(node.pinBlock).isAir()) {
				node.pinBlock = null;
				dirty = true;
			}
		}
		double motion = BigRedPhysics.advance(sections, area -> server.getBlockCollisions(null, area), hand);
		refreshBounds();
		burn(server);
		if (isRemoved()) return;
		boolean rest = hand == null && !isBurning() && motion < 1E-6;
		if (dirty || rest != sleeping || !rest && tickCount % 2 == 0) sync();
		sleeping = rest;
	}

	private void kick(ServerLevel server) {
		for (var living : server.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(0.3),
				body -> body.isAlive() && !body.isSpectator() && body != holder())) {
			Vec3 movement = living.position().subtract(living.xOld, living.yOld, living.zOld).multiply(1, 0, 1);
			if (movement.horizontalDistanceSqr() < 1E-5) movement = living.getDeltaMovement().multiply(1, 0, 1);
			double speed = Math.min(0.4, movement.length());
			if (speed < 0.015) continue;
			Vec3 kick = movement.normalize().scale(speed * 0.65).add(0, speed * 0.2, 0);
			for (var node : sections) {
				double gap = Math.sqrt(living.getBoundingBox().distanceToSqr(node.pos));
				if (gap >= 0.3) continue;
				node.impulse(kick.scale(1 - gap / 0.3));
				sleeping = false;
			}
		}
	}

	public void recoil(Vec3 center, double radius) {
		for (var node : sections) {
			Vec3 delta = node.pos.subtract(center);
			if (delta.lengthSqr() >= radius * radius) continue;
			node.impulse(delta.normalize().scale(0.18).add(0, 0.09, 0).scale(1 - delta.length() / radius));
			sleeping = false;
		}
	}

	public boolean ignite(ServerLevel server, @Nullable UUID owner) {
		return light(server, section(0), owner, INITIAL_DELAY);
	}

	public void igniteNear(ServerLevel server, @Nullable UUID owner, Vec3 center, int delay) {
		light(server, closest(center), owner, delay);
	}

	private Section closest(Vec3 point) {
		Section nearest = section(0);
		for (var node : sections) {
			if (node.pos.distanceToSqr(point) < nearest.pos.distanceToSqr(point)) nearest = node;
		}
		return nearest;
	}

	public boolean touches(AABB area) {
		return sections.stream().anyMatch(node -> node.bounds().intersects(area));
	}

	public boolean within(Vec3 point, double squaredRadius) {
		return closest(point).pos.distanceToSqr(point) <= squaredRadius;
	}

	private boolean light(ServerLevel server, Section node, @Nullable UUID owner, int ticks) {
		if (isRemoved() || node.burning()) return false;
		node.fuseTotalTicks = Math.max(1, ticks);
		node.fuseDeadline = server.getGameTime() + node.fuseTotalTicks;
		node.burnOwner = owner;
		node.environmentExposed = false;
		dirty = true;
		sleeping = false;
		PyroProgress.entityLit(this, owner);
		YearEchoSounds.ignite(server, node.pos);
		return true;
	}

	private void extinguish(Section node) {
		node.fuseTotalTicks = 0;
		node.fuseDeadline = 0;
		node.burnOwner = null;
		dirty = true;
	}

	public boolean splash(ServerLevel server, AABB area, Vec3 center, float chance) {
		boolean out = false;
		for (var node : sections) {
			if (node.burning() && !node.waxed && area.contains(node.pos) && node.pos.distanceToSqr(center) < 16
					&& FuseExposure.roll(server, chance, node.pos)) {
				extinguish(node);
				out = true;
			}
		}
		return out;
	}

	private void burn(ServerLevel server) {
		long now = server.getGameTime();
		BitSet popped = new BitSet();
		for (int i = 0; i < size(); i++) {
			Section node = section(i);
			if (!node.burning() && FuseIgnitionUtil.sectionHazard(server, node.bounds())) {
				light(server, node, null, INITIAL_DELAY);
			}
			if (!node.burning()) continue;
			if (!node.waxed) {
				float chance = FuseExposure.exposure(server, node.pos, node.bounds());
				boolean entered = !node.environmentExposed && chance > 0;
				node.environmentExposed = chance > 0;
				if (entered && FuseExposure.roll(server, chance, node.pos)) {
					extinguish(node);
					continue;
				}
			}
			if (now >= node.fuseDeadline) popped.set(i);
		}
		if (popped.isEmpty()) return;
		int remaining = size();
		for (int i = popped.nextSetBit(0); i >= 0; i = popped.nextSetBit(i + 1)) {
			Section node = section(i);
			PyroProgress.stringPop(server, this, node.burnOwner);
			for (int j = i - 1; j <= i + 1; j += 2) {
				if (j < 0 || j >= size() || popped.get(j)) continue;
				Section neighbor = section(j);
				light(server, neighbor, node.burnOwner, POP_INTERVAL);
				neighbor.impulse(new Vec3(random.triangle(0, 0.13), 0.09, random.triangle(0, 0.13)));
			}
			FirecrackerExplosion.burstLight(server, node.pos, this, node.burnOwner,
					--remaining == 0 ? Style.STRING_FINALE : Style.STRING_POP);
		}
		splitIntoRuns(server, popped, -1);
	}

	private void splitIntoRuns(ServerLevel server, BitSet removed, int cut) {
		List<Section> original = new ArrayList<>(sections);
		int offset = firstIndex;
		int start = 0;
		boolean first = true;
		for (int i = 0; i <= original.size(); i++) {
			if (i != cut && i < original.size() && !removed.get(i)) continue;
			if (i > start) {
				var run = first ? this : new BigRedFirecracker(YearEchoEntityTypes.BIG_RED_FIRECRACKER.get(), server);
				run.sections.clear();
				run.sections.addAll(original.subList(start, i));
				run.firstIndex = offset + start;
				run.sleeping = false;
				run.dirty = true;
				run.refreshBounds();
				if (!first && i == original.size() && entityData.get(HOLDER).isPresent()) {
					run.entityData.set(HOLDER, entityData.get(HOLDER));
					run.entityData.set(OFF_HAND, entityData.get(OFF_HAND));
					run.selectedSlot = selectedSlot;
					entityData.set(HOLDER, Optional.empty());
				}
				run.sync();
				if (!first) server.addFreshEntity(run);
				first = false;
			}
			start = removed.get(i) ? i + 1 : i;
		}
		if (removed.get(original.size() - 1) && entityData.get(HOLDER).isPresent()) finishPull();
		if (first) discard();
	}

	public Vec3 point(int index, float partial) {
		if (!level().isClientSide) return section(index).pos;
		float fraction = Math.min(1, (level().getGameTime() - lastUpdate + partial) / lerpTicks);
		return section(index).position(fraction);
	}

	public Vec3 tangent(int index, float partial) {
		Vec3 span = point(Math.min(index + 1, size() - 1), partial).subtract(point(Math.max(0, index - 1), partial));
		return span.lengthSqr() < 1E-8 ? new Vec3(0, 0, 1) : span.normalize();
	}

	public record Hit(int index, Vec3 point) {}

	public @Nullable Hit hitSectionIndex(Vec3 start, Vec3 end) {
		Hit hit = null;
		double best = Double.POSITIVE_INFINITY;
		for (int i = 0; i < size(); i++) {
			Vec3 center = point(i, 1);
			Vec3 axis = tangent(i, 1);
			Vec3 across = new Vec3(axis.z, 0, -axis.x).normalize();
			if (across == Vec3.ZERO) across = new Vec3(1, 0, 0);
			Vec3 up = axis.cross(across);
			Vec3 a = start.subtract(center), b = end.subtract(center);
			AABB box = new AABB(-0.18, -0.1, -0.115, 0.18, 0.1, 0.115);
			Vec3 localStart = new Vec3(a.dot(across), a.dot(up), a.dot(axis));
			Vec3 localEnd = new Vec3(b.dot(across), b.dot(up), b.dot(axis));
			var local = box.contains(localStart) ? localStart : box.clip(localStart, localEnd).orElse(null);
			if (local == null || local.distanceToSqr(localStart) >= best) continue;
			best = local.distanceToSqr(localStart);
			hit = new Hit(i, center.add(across.scale(local.x)).add(up.scale(local.y)).add(axis.scale(local.z)));
		}
		return hit;
	}

	private @Nullable Hit aim(Player player) {
		Vec3 start = player.getEyePosition();
		return hitSectionIndex(start, player.pick(player.entityInteractionRange(), 1, false).getLocation());
	}

	private ItemStack recoveryStack() {
		ItemStack item = new ItemStack(YearEchoItems.BIG_RED_FIRECRACKER.get());
		BigRedFirecrackerItem.setRemaining(item, size());
		return section(0).waxed ? FirecrackerWaterproof.applyCoating(item) : item;
	}

	@Override
	public ItemStack getPickedResult(HitResult target) {
		return recoveryStack();
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand) {
		if (isRemoved() || player.isSpectator()) return InteractionResult.PASS;
		if (player == holder()) {
			if (!level().isClientSide) finishPull();
			return InteractionResult.sidedSuccess(level().isClientSide);
		}
		Hit hit = aim(player);
		if (hit == null) return InteractionResult.PASS;
		ItemStack held = player.getItemInHand(hand);
		if (FuseIgnitionUtil.isIgniter(held)) {
			if (section(hit.index).burning()) return InteractionResult.PASS;
			if (level() instanceof ServerLevel server && light(server, section(hit.index), player.getUUID(), INITIAL_DELAY)) {
				if (IncenseItem.isLit(held)) IncenseItem.litCracker(player);
				FuseIgnitionUtil.consumeIgniter(player, hand, held);
			}
			return InteractionResult.sidedSuccess(level().isClientSide);
		}
		InteractionResult wax = PropInteractionUtil.tryWaxOrUnwax(this, player, hand, section(0).waxed, coated -> {
			for (var node : sections) {
				node.waxed = coated;
				node.environmentExposed = false;
			}
			dirty = true;
			sleeping = false;
		});
		if (wax.consumesAction()) return wax;
		if (isBurning() || entityData.get(HOLDER).isPresent() || !PropInteractionUtil.hasEmptyInteractionHand(player, hand)
				|| PropInteractionUtil.hasPendingOffhandIgnition(player, hand)) return InteractionResult.PASS;
		if (level() instanceof ServerLevel server) {
			if (!player.getAbilities().instabuild) player.setItemInHand(hand, recoveryStack());
			server.playSound(null, BlockPos.containing(hit.point), SoundEvents.WOOL_BREAK, SoundSource.BLOCKS, .7F, 1);
			discard();
		}
		return InteractionResult.sidedSuccess(level().isClientSide);
	}

	@Override
	public boolean skipAttackInteraction(Entity attacker) {
		if (!(level() instanceof ServerLevel server) || !(attacker instanceof Player player)
				|| isRemoved() || !player.mayBuild() || player.isSpectator()) return true;
		Hit hit = aim(player);
		if (hit == null) return true;
		if (size() == 1) {
			if (!isBurning()) PropInteractionUtil.breakByPlayer(this, player, recoveryStack(), SoundEvents.WOOL_BREAK, .7F, 1);
			return true;
		}
		splitIntoRuns(server, new BitSet(), Math.clamp(hit.index, 1, size() - 1));
		server.playSound(null, BlockPos.containing(hit.point), SoundEvents.SHEEP_SHEAR, SoundSource.BLOCKS, 1, 1);
		return true;
	}

	// 原版按实体中心所在区段索引，查询范围须覆盖长串伸到相邻区块的两端。
	public static List<BigRedFirecracker> near(Level level, AABB area) {
		return level.getEntitiesOfClass(BigRedFirecracker.class, area.inflate(CAPACITY * SECTION_STEP / 2 + 1),
				red -> red.isAlive() && red.getBoundingBox().intersects(area));
	}

	private void sync() {
		if (dirty) {
			var state = new CompoundTag();
			state.putInt("First", firstIndex);
			state.putLong("Time", level().getGameTime());
			var flags = ByteBuffer.allocate(size() * 3);
			for (var node : sections) {
				flags.put((byte) ((node.waxed ? 1 : 0) | (node.pinned() ? 2 : 0) | (node.burning() ? 4 : 0)));
				if (node.burning()) flags.put((byte) node.fuseTotalTicks).put((byte) node.remaining(level().getGameTime(), 0));
			}
			state.putByteArray("Flags", Arrays.copyOf(flags.array(), flags.position()));
			entityData.set(STATE, state);
			dirty = false;
		}
		entityData.set(POSITIONS, BigRedPhysics.encode(sections));
	}

	@Override
	public void onSyncedDataUpdated(List<SynchedEntityData.DataValue<?>> values) {
		super.onSyncedDataUpdated(values);
		if (values.stream().noneMatch(value -> value.id() == STATE.id() || value.id() == POSITIONS.id())) return;
		CompoundTag state = entityData.get(STATE);
		int first = state.getInt("First");
		Vec3[] points = BigRedPhysics.decode(entityData.get(POSITIONS));
		ByteBuffer flags = ByteBuffer.wrap(state.getByteArray("Flags"));
		var next = new ArrayList<Section>(points.length);
		for (int i = 0; i < points.length; i++) {
			Section node = new Section(points[i]);
			int old = first + i - firstIndex;
			if (receivedPositions && old >= 0 && old < size()) node.prevPos = point(old, 0);
			int bits = flags.get();
			node.waxed = (bits & 1) != 0;
			if ((bits & 2) != 0) node.pinBlock = BlockPos.containing(node.pos);
			if ((bits & 4) != 0) {
				node.fuseTotalTicks = Byte.toUnsignedInt(flags.get());
				node.fuseDeadline = state.getLong("Time") + Byte.toUnsignedInt(flags.get());
			}
			next.add(node);
		}
		firstIndex = first;
		sections.clear();
		sections.addAll(next);
		lerpTicks = Math.clamp(level().getGameTime() - lastUpdate, 1, 2);
		lastUpdate = level().getGameTime();
		receivedPositions = true;
		refreshBounds();
	}

	@Override
	public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
		// 使用同步节坐标的中心，避免原版移动包将包围盒重置为单节大小。
		if (!receivedPositions) super.lerpTo(x, y, z, yaw, pitch, steps);
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		ListTag list = new ListTag();
		for (var node : sections) {
			CompoundTag data = new CompoundTag();
			data.put("Pos", newDoubleList(node.pos.x, node.pos.y, node.pos.z));
			data.put("Prev", newDoubleList(node.prevPos.x, node.prevPos.y, node.prevPos.z));
			data.putBoolean("Waxed", node.waxed);
			if (node.pinned()) data.putLong("Pin", node.pinBlock.asLong());
			if (node.burning()) {
				data.putInt("Total", node.fuseTotalTicks);
				data.putInt("Left", (int) node.remaining(level().getGameTime(), 0));
				data.putBoolean("Exposed", node.environmentExposed);
				if (node.burnOwner != null) data.putUUID("Owner", node.burnOwner);
			}
			list.add(data);
		}
		tag.put("Sections", list);
		entityData.get(HOLDER).ifPresent(id -> {
			tag.putUUID("Holder", id);
			tag.putBoolean("OffHand", entityData.get(OFF_HAND));
			tag.putInt("Slot", selectedSlot);
		});
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		ListTag list = tag.getList("Sections", Tag.TAG_COMPOUND);
		if (list.isEmpty()) return;
		sections.clear();
		for (int i = 0; i < Math.min(CAPACITY, list.size()); i++) {
			CompoundTag data = list.getCompound(i);
			var node = new Section(readPoint(data.getList("Pos", Tag.TAG_DOUBLE)));
			node.prevPos = readPoint(data.getList("Prev", Tag.TAG_DOUBLE));
			node.waxed = data.getBoolean("Waxed");
			if (data.contains("Pin")) node.pinBlock = BlockPos.of(data.getLong("Pin"));
			node.fuseTotalTicks = Math.clamp(data.getInt("Total"), 0, 255);
			node.fuseDeadline = level().getGameTime() + Math.clamp(data.getInt("Left"), 0, node.fuseTotalTicks);
			node.environmentExposed = data.getBoolean("Exposed");
			if (data.hasUUID("Owner")) node.burnOwner = data.getUUID("Owner");
			sections.add(node);
		}
		if (tag.hasUUID("Holder")) {
			entityData.set(HOLDER, Optional.of(tag.getUUID("Holder")));
			entityData.set(OFF_HAND, tag.getBoolean("OffHand"));
			selectedSlot = tag.getInt("Slot");
		}
		refreshBounds();
		dirty = true;
		sync();
	}

	private static Vec3 readPoint(ListTag list) {
		return new Vec3(list.getDouble(0), list.getDouble(1), list.getDouble(2));
	}
}
