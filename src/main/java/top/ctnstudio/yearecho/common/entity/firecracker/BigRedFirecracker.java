package top.ctnstudio.yearecho.common.entity.firecracker;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import top.ctnstudio.yearecho.common.decoration.IncenseItem;
import top.ctnstudio.yearecho.common.entity.physics.PhysicsPropEntity;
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
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;
import top.ctnstudio.yearecho.util.entity.PropInteractionUtil;
import top.ctnstudio.yearecho.util.firecracker.FirecrackerWaterproof;
import top.ctnstudio.yearecho.util.firecracker.FuseIgnitionUtil;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * 独立参与物理模拟的一节大地红。
 */
public class BigRedFirecracker extends PhysicsPropEntity {
	public static final float HEIGHT = 0.1875F;
	public static final int CAPACITY = 200;
	public static final int INITIAL_DELAY = 20;
	public static final int POP_INTERVAL = 2;
	private static final double SECTION_STEP = 0.25;
	private static final double SEARCH_RADIUS = CAPACITY * SECTION_STEP + 4.0;

	private static final EntityDataAccessor<Integer> INDEX =
			SynchedEntityData.defineId(BigRedFirecracker.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<ItemStack> ITEM =
			SynchedEntityData.defineId(BigRedFirecracker.class, EntityDataSerializers.ITEM_STACK);
	private static final EntityDataAccessor<Optional<UUID>> HOLDER =
			SynchedEntityData.defineId(BigRedFirecracker.class, EntityDataSerializers.OPTIONAL_UUID);
	private static final EntityDataAccessor<Boolean> OFF_HAND =
			SynchedEntityData.defineId(BigRedFirecracker.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> BURNING =
			SynchedEntityData.defineId(BigRedFirecracker.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> SPENT =
			SynchedEntityData.defineId(BigRedFirecracker.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Long> FUSE_DEADLINE =
			SynchedEntityData.defineId(BigRedFirecracker.class, EntityDataSerializers.LONG);
	private static final EntityDataAccessor<Optional<UUID>> BURN_OWNER =
			SynchedEntityData.defineId(BigRedFirecracker.class, EntityDataSerializers.OPTIONAL_UUID);

	public BigRedFirecracker(EntityType<? extends BigRedFirecracker> type, Level level) {
		super(type, level);
	}

	private BigRedFirecracker(int index, Vec3 start, Vec3 end, ItemStack item, Level level) {
		this(YearEchoEntityTypes.BIG_RED_FIRECRACKER.get(), level);
		entityData.set(INDEX, index);
		setItem(item);
		initialize(start, end);
	}

	public static @Nullable BigRedFirecracker from(@Nullable Entity entity) {
		return entity instanceof BigRedFirecracker part && part.isAlive() ? part.chainRoot() : null;
	}

	public static @Nullable BigRedFirecracker pulledBy(Player player) {
		for (BigRedFirecracker part : player.level().getEntitiesOfClass(BigRedFirecracker.class,
				player.getBoundingBox().inflate(SEARCH_RADIUS), BigRedFirecracker::isAlive)) {
			if (part.entityData.get(HOLDER).map(player.getUUID()::equals).orElse(false)) {
				return part;
			}
		}
		return null;
	}

	public static boolean place(ServerLevel server, Player player, InteractionHand hand, Vec3 origin) {
		ItemStack source = player.getItemInHand(hand);
		if (!source.is(YearEchoItems.BIG_RED_FIRECRACKER.get())) {
			return false;
		}
		ItemStack sectionItem = source.copyWithCount(1);
		sectionItem.remove(YearEchoDataComponents.FUSE.get());
		BigRedFirecrackerItem.clearRemaining(sectionItem);
		FuseState fuse = source.get(YearEchoDataComponents.FUSE.get());
		Vec3 target = FuseExposure.handPoint(player, hand);
		Vec3 delta = target.subtract(origin);
		double distance = delta.length();
		Vec3 direction = distance < 1.0E-8 ? new Vec3(0, 1, 0) : delta.scale(1.0 / distance);
		int count = Math.clamp((int) Math.ceil(Math.max(distance, HEIGHT) / SECTION_STEP), 1, BigRedFirecrackerItem.remaining(source));
		List<BigRedFirecracker> parts = new ArrayList<>(count);
		for (int index = 0; index < count; index++) {
			Vec3 start = index == 0 ? origin : origin.add(direction.scale(SECTION_STEP * index));
			Vec3 end = index == count - 1 ? target : origin.add(direction.scale(SECTION_STEP * (index + 1)));
			BigRedFirecracker part = new BigRedFirecracker(index, start, end, sectionItem, server);
			if (!server.addFreshEntity(part)) {
				for (BigRedFirecracker created : parts) {
					created.discard();
				}
				return false;
			}
			parts.add(part);
		}
		for (int index = 1; index < parts.size(); index++) {
			BigRedFirecracker child = parts.get(index - 1);
			BigRedFirecracker parent = parts.get(index);
			child.attachToEntity(parent, child.endPoint());
		}
		BigRedFirecracker tail = parts.getLast();
		if (fuse == null) {
			if (player.getAbilities().instabuild) {
				tail.entityData.set(HOLDER, Optional.of(player.getUUID()));
				tail.entityData.set(OFF_HAND, hand == InteractionHand.OFF_HAND);
				tail.attachToEntity(player, target);
			} else {
				ItemStack held = source.split(1);
				int left = BigRedFirecrackerItem.remaining(held) - count;
				if (left > 0) {
					BigRedFirecrackerItem.setRemaining(held, left);
					player.setItemInHand(hand, held);
					if (!source.isEmpty()) {
						player.getInventory().placeItemBackInInventory(source);
					}
					tail.entityData.set(HOLDER, Optional.of(player.getUUID()));
					tail.entityData.set(OFF_HAND, hand == InteractionHand.OFF_HAND);
					tail.attachToEntity(player, target);
				} else {
					player.setItemInHand(hand, source);
				}
			}
		} else {
			tail.ignite(server, fuse.owner(), Math.min(INITIAL_DELAY, fuse.remaining(FuseState.now(server))));
			if (!player.getAbilities().instabuild) {
				source.shrink(1);
				player.setItemInHand(hand, source);
			}
		}
		server.playSound(null, BlockPos.containing(origin), SoundEvents.WOOL_PLACE,
				SoundSource.BLOCKS, .85F, 1.0F);
		return true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(INDEX, 0);
		builder.define(ITEM, ItemStack.EMPTY);
		builder.define(HOLDER, Optional.empty());
		builder.define(OFF_HAND, false);
		builder.define(BURNING, false);
		builder.define(SPENT, false);
		builder.define(FUSE_DEADLINE, Long.MIN_VALUE);
		builder.define(BURN_OWNER, Optional.empty());
	}

	private void initialize(Vec3 start, Vec3 end) {
		Vec3 axis = end.subtract(start);
		if (axis.lengthSqr() < 1.0E-10) {
			axis = new Vec3(0.0, 1.0, 0.0);
		}
		axis = axis.normalize();
		setPhysicsRotation(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), axis.toVector3f()));
		Vec3 center = start.add(end).scale(0.5);
		setPos(center.x, center.y - EntityContactBoxes.pivotY(this), center.z);
		refreshContactBoundingBox();
	}

	public int index() {
		return entityData.get(INDEX);
	}

	public ItemStack getItem() {
		ItemStack item = entityData.get(ITEM);
		return item.isEmpty() ? new ItemStack(YearEchoItems.BIG_RED_FIRECRACKER.get()) : item;
	}

	@Override
	public ItemStack getPickedResult(@NotNull HitResult target) {
		return recoveryStack();
	}

	public void setItem(ItemStack item) {
		ItemStack section = item.isEmpty() ? new ItemStack(YearEchoItems.BIG_RED_FIRECRACKER.get()) : item.copyWithCount(1);
		BigRedFirecrackerItem.clearRemaining(section);
		entityData.set(ITEM, section);
	}

	private Vec3 startPoint() {
		return EntityContactBoxes.localToWorldPosition(this, Vec3.ZERO, 1.0F);
	}

	private Vec3 endPoint() {
		return EntityContactBoxes.localToWorldPosition(this, new Vec3(0.0, HEIGHT, 0.0), 1.0F);
	}

	private Vec3 centerPoint(float partialTick) {
		return EntityContactBoxes.at(this, partialTick).center();
	}

	private List<BigRedFirecracker> connectedFirecrackers() {
		AABB search = getBoundingBox().inflate(SEARCH_RADIUS);
		List<BigRedFirecracker> candidates = level().getEntitiesOfClass(BigRedFirecracker.class, search,
				part -> part.isAlive());
		Map<UUID, BigRedFirecracker> byId = new HashMap<>(candidates.size());
		Map<UUID, List<BigRedFirecracker>> children = new HashMap<>();
		for (BigRedFirecracker candidate : candidates) {
			byId.put(candidate.getUUID(), candidate);
			UUID anchor = candidate.ropeAnchorId();
			if (anchor != null) {
				children.computeIfAbsent(anchor, ignored -> new ArrayList<>()).add(candidate);
			}
		}
		List<BigRedFirecracker> connected = new ArrayList<>();
		Set<BigRedFirecracker> visited = new HashSet<>();
		Deque<BigRedFirecracker> pending = new ArrayDeque<>();
		pending.add(this);
		while (!pending.isEmpty()) {
			BigRedFirecracker current = pending.removeFirst();
			if (!visited.add(current)) {
				continue;
			}
			connected.add(current);
			pending.addAll(children.getOrDefault(current.getUUID(), List.of()));
			UUID parent = current.ropeAnchorId();
			if (parent != null) {
				BigRedFirecracker parentPart = byId.get(parent);
				if (parentPart != null) {
					pending.addLast(parentPart);
				}
			}
		}
		connected.sort(Comparator.comparingInt(BigRedFirecracker::index));
		return connected;
	}

	private BigRedFirecracker chainRoot() {
		return connectedFirecrackers().stream().min(Comparator.comparingInt(BigRedFirecracker::index)).orElse(this);
	}

	public @Nullable Player holder() {
		UUID holder = entityData.get(HOLDER).orElse(null);
		if (holder == null) {
			for (BigRedFirecracker part : connectedFirecrackers()) {
				holder = part.entityData.get(HOLDER).orElse(null);
				if (holder != null) {
					break;
				}
			}
		}
		return holder == null ? null : level().getPlayerByUUID(holder);
	}

	public InteractionHand hand() {
		return entityData.get(OFF_HAND) ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
	}

	public boolean isBurning() {
		for (BigRedFirecracker part : connectedFirecrackers()) {
			if (part.entityData.get(BURNING)) {
				return true;
			}
		}
		return false;
	}

	@Override
	protected boolean isRigidRopeConnection() {
		return true;
	}

	@Override
	protected double getRopeConstraintLength() {
		return 0.0;
	}

	@Override
	protected boolean shouldSimulatePhysics() {
		// 手持末节只用于标记手部锚点。将它排除在物理解算组之外，
		// 避免玩家移动时拖动先前放出的所有节段。
		return !entityData.get(SPENT) && entityData.get(HOLDER).isEmpty();
	}

	@Override
	public boolean participatesInObbContact() {
		return isAlive() && !entityData.get(SPENT);
	}

	@Override
	public boolean canBeCollidedWith() {
		return participatesInObbContact();
	}

	@Override
	public boolean isPickable() {
		return canBeCollidedWith();
	}

	@Override
	public boolean canCollideWith(@NotNull Entity other) {
		return other instanceof BigRedFirecracker || super.canCollideWith(other);
	}

	@Override
	public boolean ignoresLaunchContact(Entity other) {
		// 手持鞭串由手部目标点控制。与玩家身体接触时，
		// 应避免鞭串充当移动平台或反过来推动持有者。
		return other instanceof Player || super.ignoresLaunchContact(other);
	}

	private void pull(ServerLevel server) {
		Player player = holder();
		if (player == null || !player.isAlive() || player.isSpectator()
				|| !player.mayBuild() || player.level() != level()) {
			return;
		}
		if (hand() == InteractionHand.MAIN_HAND && player.getInventory().selected < 0) {
			return;
		}
		Vec3 target = FuseExposure.handPoint(player, hand());
		BigRedFirecracker oldTail = this;
		while (oldTail != null && oldTail.startPoint().distanceTo(target) > SECTION_STEP
				&& !oldTail.entityData.get(SPENT)) {
			Vec3 extensionStart = oldTail.startPoint();
			Vec3 next = extensionStart.add(target.subtract(extensionStart).normalize().scale(SECTION_STEP));
			oldTail.detachGlue();
			oldTail.entityData.set(HOLDER, Optional.empty());
			oldTail.entityData.set(OFF_HAND, false);
			oldTail.initialize(extensionStart, next);
			int nextIndex = oldTail.index() + 1;
			ItemStack held = player.getItemInHand(hand());
			if (held.isEmpty() || !held.is(YearEchoItems.BIG_RED_FIRECRACKER.get())) {
				return;
			}
			int left = BigRedFirecrackerItem.remaining(held);
			if (left <= 0) {
				return;
			}
			ItemStack sectionItem = held.copyWithCount(1);
			BigRedFirecrackerItem.clearRemaining(sectionItem);
			BigRedFirecracker newTail = new BigRedFirecracker(nextIndex, next, target, sectionItem, server);
			if (!server.addFreshEntity(newTail)) {
				return;
			}
			oldTail.attachToEntity(newTail, oldTail.endPoint());
			BigRedFirecrackerItem.setRemaining(held, left - 1);
			newTail.entityData.set(HOLDER, Optional.of(player.getUUID()));
			newTail.entityData.set(OFF_HAND, hand() == InteractionHand.OFF_HAND);
			newTail.attachToEntity(player, target);
			if (left == 1) {
				player.setItemInHand(hand(), ItemStack.EMPTY);
				newTail.finishPull();
				return;
			}
			oldTail = newTail;
		}
	}

	private void finishPull() {
		List<BigRedFirecracker> chain = connectedFirecrackers();
		for (BigRedFirecracker part : chain) {
			if (part.entityData.get(HOLDER).isPresent()) {
				part.detachGlue();
			}
			part.entityData.set(HOLDER, Optional.empty());
			part.entityData.set(OFF_HAND, false);
		}
	}

	private ItemStack recoveryStack() {
		ItemStack result = getItem().copyWithCount(1);
		BigRedFirecrackerItem.clearRemaining(result);
		return result;
	}

	public boolean ignite(ServerLevel server, @Nullable UUID owner) {
		return ignite(server, owner, INITIAL_DELAY);
	}

	private boolean ignite(ServerLevel server, @Nullable UUID owner, int delay) {
		if (isRemoved() || entityData.get(SPENT) || entityData.get(BURNING)) {
			return false;
		}
		entityData.set(BURNING, true);
		entityData.set(BURN_OWNER, Optional.ofNullable(owner));
		entityData.set(FUSE_DEADLINE, server.getGameTime() + delay);
		PyroProgress.entityLit(this, owner);
		YearEchoSounds.ignite(server, centerPoint(1.0F));
		return true;
	}

	public void igniteNear(ServerLevel server, @Nullable UUID owner, Vec3 center, int delay) {
		BigRedFirecracker nearest = null;
		double distance = Double.POSITIVE_INFINITY;
		for (BigRedFirecracker part : connectedFirecrackers()) {
			if (part.entityData.get(SPENT)) {
				continue;
			}
			double next = part.position().distanceToSqr(center);
			if (next < distance) {
				distance = next;
				nearest = part;
			}
		}
		if (nearest != null) {
			nearest.ignite(server, owner, delay);
		}
	}

	private void pop(ServerLevel server) {
		if (!entityData.get(BURNING) || entityData.get(SPENT)) {
			return;
		}
		UUID owner = entityData.get(BURN_OWNER).orElse(null);
		entityData.set(BURNING, false);
		entityData.set(SPENT, true);
		List<BigRedFirecracker> chain = connectedFirecrackers();
		long remaining = chain.stream().filter(part -> !part.entityData.get(SPENT)).count();
		FirecrackerExplosion.burstLight(server, centerPoint(1.0F), this, owner,
				remaining == 0 ? Style.STRING_FINALE : Style.STRING_POP);
		// 只沿节序向相邻节传火，防止鞭串折叠时跳过中间几节。
		for (BigRedFirecracker neighbor : chain) {
			if (Math.abs(neighbor.index() - index()) == 1 && !neighbor.entityData.get(SPENT)) {
				neighbor.ignite(server, owner, POP_INTERVAL);
			}
		}
		if (remaining == 0) {
			for (BigRedFirecracker part : chain) {
				part.discard();
			}
		}
	}

	@Override
	public void tick() {
		if (level() instanceof ServerLevel server && entityData.get(HOLDER).isPresent() && !isRemoved()) {
			// 绳索解算前先延长鞭串。原末节留在已有绳链的末端，
			// 只有新生成的一节跟随手部移动。
			pull(server);
		}
		super.tick();
	}

	@Override
	protected void afterPhysicsTick() {
		if (!(level() instanceof ServerLevel server) || isRemoved()) {
			return;
		}
		if (entityData.get(BURNING) && server.getGameTime() >= entityData.get(FUSE_DEADLINE)) {
			pop(server);
		}
	}

	@Override
	public @NotNull InteractionResult interact(@NotNull Player player, @NotNull InteractionHand hand) {
		if (player == holder()) {
			if (!level().isClientSide) {
				finishPull();
			}
			return InteractionResult.sidedSuccess(level().isClientSide);
		}
		if (isBurning()) {
			return InteractionResult.PASS;
		}
		ItemStack held = player.getItemInHand(hand);
		if (FuseIgnitionUtil.isIgniter(held)) {
			if (level() instanceof ServerLevel server && ignite(server, player.getUUID())) {
				if (IncenseItem.isLit(held)) {
					IncenseItem.litCracker(player);
				}
				FuseIgnitionUtil.consumeIgniter(player, hand, held);
				return InteractionResult.sidedSuccess(level().isClientSide);
			}
			return InteractionResult.PASS;
		}
		InteractionResult wax = PropInteractionUtil.tryWaxOrUnwax(this, player, hand,
				FirecrackerWaterproof.hasCoating(getItem()), coated -> setItem(coated
						? FirecrackerWaterproof.applyCoating(getItem())
						: FirecrackerWaterproof.removeCoating(getItem())));
		if (wax.consumesAction()) {
			return wax;
		}
		if (holder() != null || PropInteractionUtil.hasPendingOffhandIgnition(player, hand)) {
			return InteractionResult.PASS;
		}
		return PropInteractionUtil.recover(this, player, hand, recoveryStack(), SoundEvents.WOOL_BREAK, .7F, 1.0F);
	}

	@Override
	public boolean skipAttackInteraction(@NotNull Entity attacker) {
		if (attacker instanceof Player player && !isBurning() && holder() == null) {
			PropInteractionUtil.breakByPlayer(this, player, recoveryStack(),
					SoundEvents.WOOL_BREAK, .7F, 1.0F);
		}
		return true;
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putInt("BigRedFirecrackerIndex", index());
		tag.put("BigRedFirecrackerItem", getItem().save(registryAccess()));
		tag.putBoolean("BigRedFirecrackerBurning", entityData.get(BURNING));
		tag.putBoolean("BigRedFirecrackerSpent", entityData.get(SPENT));
		tag.putLong("BigRedFirecrackerFuseDelay", Math.max(0L, entityData.get(FUSE_DEADLINE) - level().getGameTime()));
		UUID owner = entityData.get(BURN_OWNER).orElse(null);
		if (owner != null) {
			tag.putUUID("BigRedFirecrackerBurnOwner", owner);
		}
		UUID holder = entityData.get(HOLDER).orElse(null);
		if (holder != null) {
			tag.putUUID("BigRedFirecrackerHolder", holder);
			tag.putBoolean("BigRedFirecrackerOffHand", entityData.get(OFF_HAND));
		}
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		entityData.set(INDEX, Math.max(0, tag.getInt("BigRedFirecrackerIndex")));
		if (tag.contains("BigRedFirecrackerItem")) {
			setItem(ItemStack.parseOptional(registryAccess(), tag.getCompound("BigRedFirecrackerItem")));
		}
		entityData.set(BURNING, tag.getBoolean("BigRedFirecrackerBurning"));
		entityData.set(SPENT, tag.getBoolean("BigRedFirecrackerSpent"));
		entityData.set(FUSE_DEADLINE, level().getGameTime() + Math.max(0L, tag.getLong("BigRedFirecrackerFuseDelay")));
		entityData.set(BURN_OWNER, tag.hasUUID("BigRedFirecrackerBurnOwner")
				? Optional.of(tag.getUUID("BigRedFirecrackerBurnOwner")) : Optional.empty());
		entityData.set(HOLDER, tag.hasUUID("BigRedFirecrackerHolder")
				? Optional.of(tag.getUUID("BigRedFirecrackerHolder")) : Optional.empty());
		entityData.set(OFF_HAND, tag.getBoolean("BigRedFirecrackerOffHand"));
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 4096.0;
	}

	@Override
	public boolean canUsePortal(boolean allowPassengers) {
		return false;
	}
}
