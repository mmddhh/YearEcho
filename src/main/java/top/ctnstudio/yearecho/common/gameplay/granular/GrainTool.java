package top.ctnstudio.yearecho.common.gameplay.granular;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import top.ctnstudio.yearecho.registry.YearEchoBlocks;
import top.ctnstudio.yearecho.registry.YearEchoItems;
import top.ctnstudio.yearecho.server.physics.GrainToolContacts;

import java.util.List;

public class GrainTool extends Item {
	public static final int STROKE_TICKS = 14;

	public GrainTool() {
		this(new Properties().stacksTo(1));
	}

	protected GrainTool(Properties properties) {
		super(properties);
	}

	public static boolean vessel(ItemStack stack) {
		return stack.is(YearEchoItems.DUSTPAN.get());
	}

	// 标识跟随容器本身。物品和数据包都不保存逐粒的运动数据。
	public static int vesselId(ItemStack stack) {
		return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getInt("VesselId");
	}

	public static void identify(ItemStack stack, int id) {
		if (id == 0) {
			CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.remove("VesselId"));
			GrainSnapshot.EMPTY.write(stack);
			return;
		}
		CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt("VesselId", id));
	}

	public static BlockState output(ItemStack sample) {
		if (sample.is(Items.POWDER_SNOW_BUCKET)) {
			return Blocks.POWDER_SNOW.defaultBlockState();
		}
		if (!sample.isEmpty() && sample.getItem() instanceof BlockItem item) {
			BlockState state = item.getBlock().defaultBlockState();
			if (isPowder(state)) {
				return state.is(Blocks.SNOW) ? Blocks.SNOW_BLOCK.defaultBlockState() : state;
			}
		}
		return Blocks.AIR.defaultBlockState();
	}

	public static boolean isSnow(BlockState state) {
		return state.is(Blocks.POWDER_SNOW) || state.is(BlockTags.SNOW);
	}

	public static boolean isPowder(BlockState state) {
		return !state.hasBlockEntity() && (isSnow(state) || state.is(BlockTags.SAND)
				|| state.is(Tags.Blocks.SANDS) || state.is(Tags.Blocks.GRAVELS) || state.is(BlockTags.CONCRETE_POWDER));
	}

	public static int size(ItemStack stack) {
		var tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
		return tag.contains("GrainSize") ? Math.clamp(tag.getInt("GrainSize"), 0, 10) : 4;
	}

	public static double radius(ItemStack stack) {
		return .5 + .25 * size(stack);
	}

	public static int amount(ItemStack stack) {
		return 16 * (size(stack) + 1);
	}

	public static void configure(ItemStack stack, int size) {
		if (size < 0 || size > 10) {
			return;
		}
		CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
			tag.remove("GrainMaterial");
			tag.putInt("GrainSize", size);
		});
	}

	public static Component settings(ItemStack stack) {
		if (stack.is(YearEchoItems.BROOM.get())) {
			return Component.translatable("grain.yearecho.radius", radius(stack));
		}
		return Component.translatable("grain.yearecho.rate", amount(stack));
	}

	private static void act(ServerLevel server, Player player, ItemStack stack, InteractionHand hand, int elapsed) {
		if (stack.is(YearEchoItems.GRAIN_SHOVEL.get()) && elapsed % 2 == 0) {
			int count = amount(stack) / (player.isShiftKeyDown() ? 4 : 1);
			GrainMessage.emit(server, player, hand, count, false);
		} else if (stack.is(YearEchoItems.BROOM.get()) && elapsed % STROKE_TICKS == 0) {
			var hit = player.pick(player.blockInteractionRange(), 1, false);
			if (hit.getType() != HitResult.Type.BLOCK) {
				return;
			}
			Vec3 at = SweepPath.target(player, hit.getLocation(), 1);
			boolean gather = player.isShiftKeyDown();
			boolean reverse = gather ? player.getMainArm() == HumanoidArm.LEFT : (elapsed / STROKE_TICKS & 1) != 0;
			GrainToolContacts.start(player, new SweepPath(at, Vec3.directionFromRotation(0, player.getYRot()),
					radius(stack), gather, reverse));
			GrainMessage.send(server, player, GrainMessage.SWEEP, at, size(stack), (gather ? 1 : 0) | (reverse ? 2 : 0));
			server.playSound(null, BlockPos.containing(at), SoundEvents.BRUSH_GENERIC, SoundSource.PLAYERS, .55f, 1.1f);
		}
	}

	@Override
	public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
		if (level instanceof ServerLevel && vessel(stack) && entity instanceof Player player
				&& (selected || player.getOffhandItem() == stack) && vesselId(stack) == 0) {
			identify(stack, level.random.nextInt(0x7ffffe) + 1);
		}
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
		lines.add(Component.translatable("grain.yearecho.help." + BuiltInRegistries.ITEM.getKey(this).getPath()));
		if (!vessel(stack)) {
			lines.add(settings(stack));
			return;
		}
		var cargo = GrainSnapshot.read(stack);
		int total = cargo.total();
		lines.add(Component.translatable("grain.yearecho.space", total, GrainSnapshot.CAPACITY - total));
		cargo.counts().forEach((state, amount) -> {
			var name = state.isAir() ? Component.translatable("grain.yearecho.paper") : state.getBlock().getName();
			lines.add(Component.translatable("grain.yearecho.share", name, amount, Math.round(100f * amount / total)));
		});
	}

	@Override
	public int getUseDuration(ItemStack stack, LivingEntity user) {
		return 72000;
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		ItemStack tool = player.getItemInHand(hand);
		if (player.isSpectator() || !player.mayBuild()) {
			return InteractionResultHolder.pass(tool);
		}
		if (hand == InteractionHand.OFF_HAND && player.getMainHandItem().is(YearEchoItems.BROOM.get())) {
			return InteractionResultHolder.pass(tool);
		}
		if (tool.is(YearEchoItems.GRAIN_SHOVEL.get()) && (hand != InteractionHand.MAIN_HAND || output(player.getOffhandItem()).isAir())) {
			if (level.isClientSide) {
				player.displayClientMessage(Component.translatable("grain.yearecho.sample"), true);
			}
			return InteractionResultHolder.fail(tool);
		}
		player.startUsingItem(hand);
		if (level instanceof ServerLevel server) {
			act(server, player, tool, hand, 0);
		}
		return InteractionResultHolder.consume(tool);
	}

	@Override
	public InteractionResult useOn(UseOnContext ctx) {
		Player player = ctx.getPlayer();
		if (player == null || player.isSpectator() || !player.mayBuild()) {
			return InteractionResult.PASS;
		}
		Level level = ctx.getLevel();
		BlockPos pos = ctx.getClickedPos();
		ItemStack tool = ctx.getItemInHand();
		if (ctx.getHand() == InteractionHand.OFF_HAND && player.getMainHandItem().is(YearEchoItems.BROOM.get())) {
			return InteractionResult.PASS;
		}
		if (vessel(tool) && level.getBlockState(pos).is(YearEchoBlocks.TRASH_BIN.get())) {
			if (level instanceof ServerLevel server) {
				GrainSnapshot.EMPTY.write(tool);
				GrainMessage.send(server, player, GrainMessage.EMPTY, ctx.getClickLocation(), vesselId(tool), 0);
			}
			return InteractionResult.sidedSuccess(level.isClientSide);
		}
		if (player.isShiftKeyDown() && tool.is(YearEchoItems.DUSTPAN.get())) {
			BlockPos at = pos.above();
			if (ctx.getClickedFace() != Direction.UP || !level.isEmptyBlock(at) || !level.mayInteract(player, at)
					|| !Block.canSupportCenter(level, pos, Direction.UP)) {
				return InteractionResult.FAIL;
			}
			if (level instanceof ServerLevel server) {
				if (!server.setBlockAndUpdate(at, YearEchoBlocks.DUSTPAN.get().defaultBlockState()
						.setValue(GrainBlock.FACING, player.getDirection()))) {
					return InteractionResult.FAIL;
				}
				if (!(server.getBlockEntity(at) instanceof GrainCell cell)) {
					server.removeBlock(at, false);
					return InteractionResult.FAIL;
				}
				cell.identify(vesselId(tool));
				cell.cargo(GrainSnapshot.read(tool));
				if (player.getAbilities().instabuild) {
					identify(tool, 0);
				} else {
					tool.shrink(1);
				}
			}
			return InteractionResult.sidedSuccess(level.isClientSide);
		}
		return use(level, player, ctx.getHand()).getResult();
	}

	@Override
	public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
		if (!(level instanceof ServerLevel server) || !(user instanceof Player player) || !player.mayBuild() || player.isSpectator()) {
			return;
		}
		int elapsed = getUseDuration(stack, user) - remaining;
		if (elapsed > 0) {
			act(server, player, stack, player.getUsedItemHand(), elapsed);
		}
	}
}
