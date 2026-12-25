package top.ctnstudio.yearecho.common.gameplay.placement;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import top.ctnstudio.yearecho.world.entity.firecracker.FlyingBasinEntity;
import top.ctnstudio.yearecho.world.entity.firework.FirecrackerChainEntity;
import top.ctnstudio.yearecho.world.entity.firework.FireworkCarrierEntity;
import top.ctnstudio.yearecho.world.entity.firework.FireworkTubeEntity;
import top.ctnstudio.yearecho.world.entity.firework.LargeFireworkTubeEntity;
import top.ctnstudio.yearecho.world.entity.firework.TwoStageFirecrackerEntity;
import top.ctnstudio.yearecho.world.entity.physics.PhysicsPropEntity;
import top.ctnstudio.yearecho.world.entity.projectile.firecracker.ThrownFirecracker;
import top.ctnstudio.yearecho.common.gameplay.granular.GrainSnapshot;
import top.ctnstudio.yearecho.world.item.granular.GrainTool;
import top.ctnstudio.yearecho.world.item.firecracker.FirecrackerItem;
import top.ctnstudio.yearecho.registry.YearEchoBlocks;
import top.ctnstudio.yearecho.registry.YearEchoDataComponents;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;
import top.ctnstudio.yearecho.registry.YearEchoItemTags;
import top.ctnstudio.yearecho.registry.YearEchoItems;
import top.ctnstudio.yearecho.server.firecracker.PyroProgress;
import top.ctnstudio.yearecho.util.collision.EntityContactBoxes;
import top.ctnstudio.yearecho.common.collision.OrientedBox;
import top.ctnstudio.yearecho.util.firecracker.FirecrackerAdhesion;
import top.ctnstudio.yearecho.util.firecracker.FirecrackerWaterproof;
import top.ctnstudio.yearecho.util.firecracker.FuseIgnitionUtil;
import top.ctnstudio.yearecho.util.server.firecracker.FuseStackUtil;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@SuppressWarnings("deprecation")
public class PropPlacement {
	private static final Vec3 WORLD_UP = new Vec3(0, 1, 0);
	private static final double SEPARATION = 0.0001;
	private static final double SEARCH_STEP = 0.125;
	private static final int SEARCH_STEPS = 6;
	private static final List<Vec3> FACE_OFFSETS = faceOffsets();

	public static InteractionResult tryStandUpright(PhysicsPropEntity prop, Player player, InteractionHand hand) {
		if (hand != InteractionHand.MAIN_HAND || !player.getMainHandItem().isEmpty() || player.isShiftKeyDown()
				|| !player.mayBuild() || player.isSpectator() || FuseIgnitionUtil.isIgniter(player.getOffhandItem())) {
			return InteractionResult.PASS;
		}
		if (!prop.isAlive() || prop.isAirborne() || prop.isGlued() || prop.isPassenger() || prop.isVehicle()
				|| hasActiveFirework(prop)) {
			return InteractionResult.PASS;
		}

		if (prop.level() instanceof ServerLevel server && server.mayInteract(player, prop.blockPosition())) {
			standUpright(server, prop);
		}
		return InteractionResult.SUCCESS;
	}

	private static boolean hasActiveFirework(PhysicsPropEntity prop) {
		if (prop instanceof FireworkCarrierEntity carrier) {
			return carrier.mounted() || carrier.isIgnited();
		}
		if (prop instanceof ThrownFirecracker cracker) {
			return cracker.isLit();
		}
		return prop instanceof FirecrackerChainEntity chain && chain.isBurning();
	}

	private static void standUpright(ServerLevel level, PhysicsPropEntity prop) {
		// 保持接地高度，先检查回正后的空间，避免长筒穿入天花板。
		OrientedBox current = EntityContactBoxes.at(prop);
		Vec3 half = current.halfExtents();
		Vec3 center = new Vec3(current.center().x, current.bounds().minY + half.y, current.center().z);
		AABB bounds = new AABB(center.subtract(half), center.add(half));
		if (!fits(level, OrientedBox.fromAabb(bounds), obstacles(level, prop, null, bounds, 1))) {
			return;
		}

		double offset = prop instanceof FlyingBasinEntity basin ? EntityContactBoxes.basinOffsetZ(basin) : 0;
		prop.setDeltaMovement(Vec3.ZERO);
		prop.setAngularVelocity(0, 0, 0);
		prop.setPos(center.x, bounds.minY, center.z - offset);
		prop.setPhysicsRotation(new Quaternionf());
		if (prop instanceof FirecrackerChainEntity chain) {
			chain.resetChainBody();
		}
	}

	public static InteractionResult place(Player player, InteractionHand hand, HitResult hit) {
		if (hand != InteractionHand.MAIN_HAND && !player.getItemInHand(hand).is(YearEchoItems.IRON_BASIN.get())) {
			return InteractionResult.PASS;
		}
		ItemStack stack = player.getItemInHand(hand);
		Contact original = findContact(player, stack, hit, 1.0F);
		if (original == null) {
			return InteractionResult.PASS;
		}
		PhysicsPropEntity prop = create(player, stack);
		Contact contact = resolve(player, stack, prop, original, 1.0F);
		if (contact == null) {
			return InteractionResult.FAIL;
		}
		if (!(player.level() instanceof ServerLevel server)) {
			return InteractionResult.SUCCESS;
		}
		boolean slime = player.getOffhandItem().is(Tags.Items.SLIME_BALLS);
		boolean sticky = FirecrackerAdhesion.isSticky(stack);
		if (sticky || slime || naturalHang(stack, contact)) {
			boolean attached = contact.support == null
					? prop.attachToBlock(contact.block, contact.point, contact.blockFace())
					: prop.attachToEntity(contact.support, contact.point);
			if (!attached) {
				return InteractionResult.FAIL;
			}
		} else {
			if (prop instanceof FlyingBasinEntity basin && contact.support instanceof PrimedTnt tnt
					&& contact.normal.y > 0.99 && !basin.trySupportOnTnt(server, tnt)) {
				return InteractionResult.FAIL;
			}
		}
		var activeFuse = FuseStackUtil.explosiveFuse(stack);
		if (stack.has(YearEchoDataComponents.FUSE.get())) {
			if (prop instanceof FireworkTubeEntity firework) {
				firework.ignite(player.getUUID());
			}
			if (prop instanceof TwoStageFirecrackerEntity cracker) {
				cracker.ignite(player.getUUID());
			}
			if (prop instanceof LargeFireworkTubeEntity rideable) {
				rideable.ignite(player.getUUID());
			}
			if (prop instanceof FirecrackerChainEntity chain && activeFuse != null) {
				chain.resume(server, activeFuse);
			}
		}
		// 实体加入世界且未被事件移除后，才能扣除物品并移交点火记录。
		if (!server.addFreshEntity(prop) || prop.isRemoved()) {
			return InteractionResult.FAIL;
		}
		if (player.getAbilities().instabuild && loadedBasin(stack)) {
			GrainTool.identify(stack, 0);
		}
		if (!player.getAbilities().instabuild || stack.has(YearEchoDataComponents.FUSE.get())) {
			stack.shrink(1);
		}
		if (slime && prop instanceof TwoStageFirecrackerEntity stage && contact.support instanceof LivingEntity) {
			stage.markSlimePlacement(player.getUUID());
		}
		if (slime && prop instanceof FirecrackerChainEntity chain && contact.support == null && contact.blockFace() != Direction.UP) {
			chain.markSlimePlacement(player.getUUID());
		}
		if (activeFuse != null && (prop instanceof FireworkCarrierEntity || prop instanceof FirecrackerChainEntity)) {
			PyroProgress.transferred(server, prop, activeFuse);
		}
		if (slime && !sticky && !player.getAbilities().instabuild) {
			player.getOffhandItem().shrink(1);
		}
		server.playSound(null, contact.point.x, contact.point.y, contact.point.z,
				prop instanceof FlyingBasinEntity ? SoundEvents.LANTERN_PLACE
						: SoundEvents.WOOL_PLACE,
				SoundSource.BLOCKS, 0.85F, 1.0F);
		if (prop instanceof ThrownFirecracker cracker) {
			cracker.checkFuse(server);
		}
		return InteractionResult.CONSUME;
	}

	public static PhysicsPropEntity createPreview(Player player, ItemStack stack) {
		return create(player, stack);
	}

	public static @Nullable Boolean updatePreview(
			Player player,
			ItemStack stack,
			HitResult hit,
			PhysicsPropEntity prop,
			float partialTick) {
		if (hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK && !isBasin(stack)
				&& !player.isShiftKeyDown() && !player.getOffhandItem().is(Tags.Items.SLIME_BALLS)
				&& usesBlockFirst(player.level(), block.getBlockPos())) {
			return null;
		}
		Contact contact = findContact(player, stack, hit, partialTick);
		if (contact == null) {
			return null;
		}
		boolean valid = resolve(player, stack, prop, contact, partialTick) != null;
		// The cached preview never ticks. Sync only the final pose after the placement search.
		if (prop instanceof FirecrackerChainEntity chain) {
			chain.resetChainBody();
		}
		return valid;
	}

	private static boolean usesBlockFirst(Level level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return state.getMenuProvider(level, pos) != null
				|| state.is(BlockTags.BUTTONS)
				|| state.is(Blocks.LEVER)
				|| state.is(BlockTags.FENCE_GATES)
				|| state.getBlock() instanceof DoorBlock door
				&& door.type().canOpenByHand()
				|| state.is(BlockTags.TRAPDOORS)
				&& !state.is(Blocks.IRON_TRAPDOOR);
	}

	private static @Nullable Contact findContact(Player player, ItemStack stack, HitResult hit, float partialTick) {
		if (!canPlace(player, stack) || player.isSpectator() || !player.mayBuild() || player.isUsingItem()) {
			return null;
		}
		Level level = player.level();
		boolean slime = player.getOffhandItem().is(Tags.Items.SLIME_BALLS);
		if (hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK && !player.isShiftKeyDown()
				&& stack.is(YearEchoItemTags.FIRECRACKERS) && level.getBlockState(block.getBlockPos()).is(Blocks.DECORATED_POT)) {
			return null;
		}
		if ((FirecrackerItem.canLight(stack) || stack.is(YearEchoItems.FIREWORK_TUBE_LONG.get()))
				&& !player.isShiftKeyDown() && !slime
				&& (stack.has(YearEchoDataComponents.FUSE.get()) || FuseIgnitionUtil.canIgnite(stack, player.getOffhandItem()))) {
			return null;
		}
		Vec3 eye = player.getEyePosition(partialTick);
		Vec3 view = player.getViewVector(partialTick);
		if (stack.is(Items.BUCKET)) {
			BlockHitResult fluidHit = level.clip(new ClipContext(eye, eye.add(view.scale(player.blockInteractionRange())),
					ClipContext.Block.OUTLINE, ClipContext.Fluid.SOURCE_ONLY, player));
			if (fluidHit.getType() == HitResult.Type.BLOCK && (hit.getType() == HitResult.Type.MISS
					|| eye.distanceToSqr(fluidHit.getLocation()) <= eye.distanceToSqr(hit.getLocation()) + SEPARATION)) {
				BlockPos pos = fluidHit.getBlockPos();
				var state = level.getBlockState(pos);
				var fluid = level.getFluidState(pos);
				if (state.getBlock() instanceof BucketPickup
						&& (fluid.isSource() || state.is(Blocks.POWDER_SNOW))) {
					return null;
				}
			}
		}
		if (hit.getType() == HitResult.Type.BLOCK && hit instanceof BlockHitResult block) {
			BlockPos pos = block.getBlockPos();
			var state = level.getBlockState(pos);
			if (!player.isShiftKeyDown() && state.is(YearEchoBlocks.PORCELAIN_PLATE.get())) {
				return null;
			}
			if (stack.is(YearEchoItems.IRON_BASIN.get()) && state.is(YearEchoBlocks.TRASH_BIN.get())) {
				return null;
			}
			if (stack.is(Items.BUCKET) && (state.getBlock() instanceof AbstractCauldronBlock || state.is(Blocks.POWDER_SNOW))) {
				return null;
			}
			return new Contact(pos, block.getLocation(), Vec3.atLowerCornerOf(block.getDirection().getNormal()), null);
		}
		if (!(hit instanceof EntityHitResult entityHit)) {
			return null;
		}
		Entity support = entityHit.getEntity();
		if (!isSupportEntity(support)) {
			return null;
		}
		Vec3 end = eye.add(view.scale(player.entityInteractionRange()));
		BlockHitResult obstacle = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER,
				ClipContext.Fluid.NONE, player));
		var surface = EntityContactBoxes.clip(EntityContactBoxes.at(support, partialTick), eye,
				obstacle.getType() == HitResult.Type.MISS ? end : obstacle.getLocation());
		return surface.map(face -> new Contact(BlockPos.containing(face.position()), face.position(), face.normal(),
				support)).orElse(null);
	}

	private static boolean naturalHang(ItemStack stack, Contact contact) {
		return stack.is(YearEchoItems.FIRECRACKER_CHAIN.get()) && contact.support == null && contact.normal.y < 0.5;
	}

	private static @Nullable Contact tryCover(Player player, ItemStack stack, PhysicsPropEntity prop,
	                                           Contact contact, float partialTick) {
		if (!player.isShiftKeyDown() || !stack.is(YearEchoItems.IRON_BASIN.get()) || loadedBasin(stack)) {
			return null;
		}

		Contact target = basinTarget(player, contact, partialTick);
		if (target == null) {
			return null;
		}

		Level level = player.level();
		Vec3 eye = player.getEyePosition(partialTick);
		OrientedBox cover = positionProp(prop, target, player, stack, eye);
		if (fits(level, cover, obstacles(level, prop, null, cover.bounds(), partialTick))) {
			return target;
		}

		// 预览实体会复用，吸附受阻时恢复原始落点再走常规放置。
		positionProp(prop, contact, player, stack, eye);
		return null;
	}

	private static @Nullable Contact basinTarget(Player player, Contact hit, float partialTick) {
		if (hit.support instanceof ThrownFirecracker cracker) {
			return coverPoint(player, cracker, partialTick);
		}
		if (hit.support != null || hit.normal.y < 0.99) {
			return null;
		}

		// 只吸附到盆口范围内、与准星落在同一地面上的鞭炮。
		double radius = YearEchoEntityTypes.BASIN_WIDTH / 32.0;
		double nearest = radius * radius;
		Contact selected = null;
		AABB area = new AABB(hit.point, hit.point).inflate(radius, 0.125, radius);
		for (var cracker : player.level().getEntitiesOfClass(ThrownFirecracker.class, area)) {
			OrientedBox body = EntityContactBoxes.at(cracker, partialTick);
			double distance = body.center().subtract(hit.point).horizontalDistanceSqr();
			if (distance > nearest || Math.abs(body.bounds().minY - hit.point.y) > 0.125) {
				continue;
			}
			Contact candidate = coverPoint(player, cracker, partialTick);
			if (candidate != null) {
				selected = candidate;
				nearest = distance;
			}
		}
		return selected;
	}

	private static @Nullable Contact coverPoint(Player player, ThrownFirecracker cracker, float partialTick) {
		if (!isSupportEntity(cracker) || cracker.isAirborne()) {
			return null;
		}

		OrientedBox body = EntityContactBoxes.at(cracker, partialTick);
		Vec3 top = new Vec3(body.center().x, body.bounds().maxY, body.center().z);
		Vec3 eye = player.getEyePosition(partialTick);
		double reach = player.entityInteractionRange();
		BlockPos pos = BlockPos.containing(top);
		Level level = player.level();
		if (eye.distanceToSqr(top) > reach * reach || !level.hasChunkAt(pos) || !level.mayInteract(player, pos)) {
			return null;
		}

		BlockHitResult obstacle = level.clip(new ClipContext(eye, body.center(), ClipContext.Block.COLLIDER,
				ClipContext.Fluid.NONE, player));
		return obstacle.getType() == HitResult.Type.MISS ? new Contact(pos, top, WORLD_UP, cracker) : null;
	}

	private static @Nullable Contact resolve(Player player, ItemStack stack, PhysicsPropEntity prop, Contact contact,
	                                         float partialTick) {
		Level level = player.level();
		Vec3 eye = player.getEyePosition(partialTick);
		OrientedBox originalBody = positionProp(prop, contact, player, stack, eye);
		if (!level.hasChunkAt(contact.block)
				|| !level.mayInteract(player, contact.block)
				|| contact.support == null
				&& !player.mayUseItemAt(contact.block, contact.blockFace(), stack)) {
			return null;
		}
		if (contact.support instanceof PrimedTnt tnt && isBasin(stack) && contact.normal.y > 0.99
				&& !player.getOffhandItem().is(Tags.Items.SLIME_BALLS) && FlyingBasinEntity.hasTntBasin(level, tnt)) {
			return null;
		}
		boolean requiresGlue = FirecrackerAdhesion.isSticky(stack) || player.getOffhandItem().is(Tags.Items.SLIME_BALLS)
				|| naturalHang(stack, contact);
		Contact cover = requiresGlue ? null : tryCover(player, stack, prop, contact, partialTick);
		if (cover != null) {
			return cover;
		}

		OrientedBox support = contact.support == null ? null : EntityContactBoxes.at(contact.support, partialTick);
		if (onSurface(level, contact, support, requiresGlue)
				&& fits(level, originalBody, obstacles(level, prop, contact.support, originalBody.bounds(), partialTick))) {
			return contact;
		}
		double searchRadius = SEARCH_STEPS * SEARCH_STEP + 2 * originalBody.halfExtents().length() + SEPARATION;
		AABB region = new AABB(contact.point, contact.point).inflate(searchRadius);
		List<Obstacle> obstacles = obstacles(level, prop, contact.support, region, partialTick);
		Vec3 tangent = Math.abs(contact.normal.y) < 0.9 ? WORLD_UP.cross(contact.normal).normalize()
				: new Vec3(0, 0, 1).cross(contact.normal).normalize();
		Vec3 bitangent = contact.normal.cross(tangent);
		double reach = contact.support == null ? player.blockInteractionRange() : player.entityInteractionRange();
		for (Vec3 offset : candidateOffsets(originalBody, obstacles, contact.normal, tangent, bitangent)) {
			Vec3 point = contact.point.add(tangent.scale(offset.x)).add(bitangent.scale(offset.y));
			Contact candidate = contact.at(point);
			if (point.distanceToSqr(eye) > reach * reach || !onSurface(level, candidate, support, requiresGlue)
					|| !candidate.block.equals(contact.block) && !level.mayInteract(player, candidate.block)) {
				continue;
			}
			if (fits(level, positionProp(prop, candidate, player, stack, eye), obstacles)) {
				return candidate;
			}
		}
		positionProp(prop, contact, player, stack, eye);
		return null;
	}

	private static List<Vec3> faceOffsets() {
		List<Vec3> offsets = new ArrayList<>();
		for (int horizontal = -SEARCH_STEPS; horizontal <= SEARCH_STEPS; horizontal++) {
			for (int vertical = -SEARCH_STEPS; vertical <= SEARCH_STEPS; vertical++) {
				int squared = horizontal * horizontal + vertical * vertical;
				if (squared > 0 && squared <= SEARCH_STEPS * SEARCH_STEPS) {
					offsets.add(new Vec3(horizontal * SEARCH_STEP, vertical * SEARCH_STEP, 0));
				}
			}
		}
		offsets.sort(Comparator.comparingDouble(Vec3::lengthSqr));
		return List.copyOf(offsets);
	}

	private static List<Vec3> candidateOffsets(
			OrientedBox body,
			List<Obstacle> obstacles,
			Vec3 normal, Vec3 tangent, Vec3 bitangent) {
		Set<Double> horizontal = new LinkedHashSet<>();
		Set<Double> vertical = new LinkedHashSet<>();
		horizontal.add(0.0);
		vertical.add(0.0);
		double normalRadius = body.projectedRadius(normal);
		double tangentRadius = body.projectedRadius(tangent);
		double bitangentRadius = body.projectedRadius(bitangent);
		for (Obstacle entry : obstacles) {
			OrientedBox obstacle = entry.shape;
			Vec3 delta = obstacle.center().subtract(body.center());
			if (Math.abs(delta.dot(normal)) >= normalRadius + obstacle.projectedRadius(normal)) {
				continue;
			}
			addEdges(horizontal, delta.dot(tangent), tangentRadius + obstacle.projectedRadius(tangent));
			addEdges(vertical, delta.dot(bitangent), bitangentRadius + obstacle.projectedRadius(bitangent));
		}
		if (horizontal.size() == 1 && vertical.size() == 1) {
			return FACE_OFFSETS;
		}
		List<Vec3> offsets = new ArrayList<>(FACE_OFFSETS);
		double radius = SEARCH_STEPS * SEARCH_STEP;
		for (double across : horizontal) {
			for (double along : vertical) {
				double distance = across * across + along * along;
				if (distance > 0.0 && distance <= radius * radius) {
					offsets.add(new Vec3(across, along, 0));
				}
			}
		}
		offsets.sort(Comparator.comparingDouble(Vec3::lengthSqr));
		return offsets;
	}

	private static void addEdges(Set<Double> offsets, double center, double radius) {
		double lower = center - radius - SEPARATION;
		double upper = center + radius + SEPARATION;
		if (Math.abs(lower) <= SEARCH_STEPS * SEARCH_STEP) {
			offsets.add(lower);
		}
		if (Math.abs(upper) <= SEARCH_STEPS * SEARCH_STEP) {
			offsets.add(upper);
		}
	}

	private static boolean isSupportEntity(Entity support) {
		if (!support.isAlive() || support.isSpectator()) {
			return false;
		}
		if (support instanceof PhysicsPropEntity other) {
			return other.participatesInObbContact();
		}
		return support instanceof PrimedTnt || support.canBeCollidedWith() || support.isPickable();
	}

	private static boolean onSurface(Level level, Contact contact, @Nullable OrientedBox support, boolean requiresGlue) {
		if (support == null) {
			if (PhysicsPropEntity.hasGlueSurface(level, contact.block, contact.point, contact.blockFace())) {
				return true;
			}
			return !requiresGlue && level.hasChunkAt(contact.block)
					&& level.getBlockState(contact.block).getCollisionShape(level, contact.block).isEmpty();
		}
		Vec3 probe = contact.normal.scale(0.002);
		return EntityContactBoxes.clip(support, contact.point.add(probe), contact.point.subtract(probe))
				.filter(hit -> hit.normal().dot(contact.normal) > 0.999 && hit.position().distanceToSqr(contact.point) < 1.0E-8)
				.isPresent();
	}

	private static OrientedBox positionProp(
			PhysicsPropEntity prop,
			Contact contact,
			Player player,
			ItemStack stack,
			Vec3 eye) {
		boolean hanging = naturalHang(stack, contact);
		prop.setPhysicsRotation(orientation(contact, player, stack, eye, hanging));
		OrientedBox body = EntityContactBoxes.at(prop, Vec3.ZERO, 1.0F);
		Vec3 normal = contact.normal;
		Vec3 anchor = body.deepestContactPoint(normal);
		anchor = anchor.add(normal.scale(body.center().subtract(anchor).dot(normal) - body.projectedRadius(normal)));
		if (hanging && !player.isShiftKeyDown() && Math.abs(normal.y) < 0.5) {
			anchor = anchor.add(0, body.bounds().maxY - anchor.y, 0);
		}
		Vec3 position = contact.point.subtract(anchor).add(normal.scale(SEPARATION));
		prop.setPos(position.x, position.y, position.z);
		prop.setOldPosAndRot();
		return body.move(position);
	}

	private static List<Obstacle> obstacles(
			Level level,
			PhysicsPropEntity prop,
			@Nullable Entity support,
			AABB region, float partialTick) {
		List<Obstacle> obstacles = new ArrayList<>();
		for (VoxelShape collision : level.getBlockCollisions(prop, region)) {
			for (AABB box : collision.toAabbs()) {
				obstacles.add(new Obstacle(OrientedBox.fromAabb(box), box));
			}
		}
		for (Entity other : level.getEntities(prop, region.inflate(EntityContactBoxes.BROAD_PHASE_MARGIN),
				entity -> entity != support && !entity.isSpectator() && (entity instanceof PhysicsPropEntity otherProp
						? otherProp.participatesInObbContact() : entity.canBeCollidedWith()))) {
			OrientedBox shape = EntityContactBoxes.at(other, partialTick);
			obstacles.add(new Obstacle(shape, shape.bounds()));
		}
		return obstacles;
	}

	private static boolean fits(Level level, OrientedBox body, List<Obstacle> obstacles) {
		AABB bounds = body.bounds();
		if (!level.getWorldBorder().isWithinBounds(bounds) || bounds.minY < level.getMinBuildHeight()
				|| bounds.maxY > level.getMaxBuildHeight()) {
			return false;
		}
		for (Obstacle obstacle : obstacles) {
			if (bounds.intersects(obstacle.bounds) && body.minimumTranslationVector(obstacle.shape) != null) {
				return false;
			}
		}
		return true;
	}

	private static Quaternionf orientation(Contact contact, Player player, ItemStack stack, Vec3 eye, boolean hanging) {
		Vec3 normal = contact.normal;
		boolean wall = Math.abs(normal.y) < 0.5;
		Vec3 heading = Vec3.directionFromRotation(0.0F, player.getYRot());
		Vec3 up = normal;
		Vec3 front = wall ? WORLD_UP : heading;
		if (player.isShiftKeyDown() && !isBasin(stack)) {
			Vec3 toPlayer = eye.subtract(contact.point);
			up = toPlayer.lengthSqr() < 1.0E-10 ? normal : toPlayer.normalize();
			front = Math.abs(up.y) < 0.99 ? WORLD_UP : heading;
		} else {
			if (hanging || player.isShiftKeyDown() && wall) {
				up = WORLD_UP;
				front = wall ? normal : heading;
			} else {
			if (player.isShiftKeyDown() && !loadedBasin(stack)) {
					up = normal.scale(-1.0);
				}
		}
		}
		front = front.subtract(up.scale(front.dot(up))).normalize();
		return new Quaternionf().lookAlong(front.scale(-1.0).toVector3f(), up.toVector3f()).conjugate();
	}

	private static boolean isBasin(ItemStack stack) {
		return stack.is(YearEchoItems.IRON_BASIN.get()) || stack.is(Items.BUCKET);
	}

	private static boolean loadedBasin(ItemStack stack) {
		return stack.is(YearEchoItems.IRON_BASIN.get()) && GrainSnapshot.hasLoad(stack);
	}

	public static boolean canPlace(Player player, ItemStack stack) {
		return isPlaceable(stack) && (player.isShiftKeyDown() || !stack.is(Items.FIREWORK_ROCKET) && !loadedBasin(stack));
	}

	public static boolean isPlaceable(ItemStack stack) {
		return isBasin(stack)
				|| stack.is(Items.FIREWORK_ROCKET)
				|| FirecrackerItem.canLight(stack)
				|| stack.is(YearEchoItems.FIREWORK_TUBE_LONG.get())
				|| stack.is(YearEchoItems.FIREWORK_TUBE_NORMAL.get())
				|| stack.is(YearEchoItems.FIRECRACKER_TWO_STAGE.get())
				|| stack.is(YearEchoItems.FIREWORK_TUBE_LARGE.get());
	}

	private static PhysicsPropEntity create(Player player, ItemStack stack) {
		return create(player.level(), stack, player);
	}

	public static PhysicsPropEntity create(Level level, ItemStack stack, @Nullable Player player) {
		if (!isPlaceable(stack)) {
			throw new IllegalArgumentException("Not a physical prop: " + stack);
		}
		if (isBasin(stack)) {
			FlyingBasinEntity basin = new FlyingBasinEntity(YearEchoEntityTypes.FLYING_BASIN.get(), level);
			basin.setBucket(stack.is(Items.BUCKET));
			if (!basin.isBucket()) {
				basin.vesselId(GrainTool.vesselId(stack));
				basin.cargo(GrainSnapshot.read(stack));
			}
			return basin;
		}
		if (FirecrackerItem.isThrowable(stack)) {
			ThrownFirecracker cracker = new ThrownFirecracker(FirecrackerItem.projectileType(stack), level);
			cracker.setOwner(player);
			cracker.setItem(stack.copyWithCount(1));
			return cracker;
		}
		if (stack.is(YearEchoItems.FIRECRACKER_CHAIN.get())) {
			return FirecrackerChainEntity.create(level, stack);
		}
		FireworkCarrierEntity carrier;
		boolean rocket = stack.is(Items.FIREWORK_ROCKET);
		boolean tube = stack.is(YearEchoItems.FIREWORK_TUBE_LONG.get());
		if (rocket || tube || stack.is(YearEchoItems.FIREWORK_TUBE_NORMAL.get())) {
			var type = tube ? YearEchoEntityTypes.FIREWORK_TUBE_LONG : rocket ? YearEchoEntityTypes.FIREWORK_ROCKET : YearEchoEntityTypes.FIREWORK_TUBE_NORMAL;
			FireworkTubeEntity firework = new FireworkTubeEntity(type.get(), level);
			firework.setIgnited(false);
			firework.setFuseTicks(0);
			carrier = firework;
		} else {
			if (stack.is(YearEchoItems.FIRECRACKER_TWO_STAGE.get())) {
				TwoStageFirecrackerEntity cracker = new TwoStageFirecrackerEntity(YearEchoEntityTypes.FIRECRACKER_TWO_STAGE.get(), level);
				cracker.setIgnited(false);
				cracker.setFuseTicks(0);
				carrier = cracker;
			} else {
				carrier = new LargeFireworkTubeEntity(YearEchoEntityTypes.FIREWORK_TUBE_LARGE.get(), level);
			}
		}
		carrier.setWaterproof(FirecrackerWaterproof.hasCoating(stack));
		carrier.loadProgram(stack);
		return carrier;
	}

	private record Obstacle(OrientedBox shape, AABB bounds) {
	}

	private record Contact(BlockPos block, Vec3 point, Vec3 normal, @Nullable Entity support) {

		Direction blockFace() {
			return Direction.getNearest(normal.x, normal.y, normal.z);
		}

		Contact at(Vec3 position) {
			return new Contact(support == null ? block : BlockPos.containing(position), position, normal, support);
		}
	}
}
