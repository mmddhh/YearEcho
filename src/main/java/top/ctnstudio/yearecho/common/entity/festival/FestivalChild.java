package top.ctnstudio.yearecho.common.entity.festival;

import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;
import top.ctnstudio.yearecho.common.item.festival.RedEnvelopeItem;
import top.ctnstudio.yearecho.registry.YearEchoEntityTypes;
import top.ctnstudio.yearecho.registry.YearEchoItems;

public class FestivalChild extends PathfinderMob implements GeoEntity {
	private static final String NEXT_GIFT = "yearecho_child_gift";
	private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
	private static final RawAnimation WALK = RawAnimation.begin().thenLoop("walk");
	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

	public FestivalChild(EntityType<? extends FestivalChild> type, Level level) {
		super(type, level);
	}

	public static void visit(Villager villager) {
		Level level = villager.level();
		if (!level.getEntitiesOfClass(FestivalChild.class, villager.getBoundingBox().inflate(32)).isEmpty()) {
			return;
		}
		FestivalChild child = new FestivalChild(YearEchoEntityTypes.FESTIVAL_CHILD.get(), level);
		for (Direction direction : Direction.Plane.HORIZONTAL) {
			var pos = villager.blockPosition().relative(direction);
			if (!level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) {
				continue;
			}
			child.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
			if (level.noCollision(child) && level.getFluidState(pos).isEmpty() && level.addFreshEntity(child)) {
				child.triggerAnim("festival", "greet");
				return;
			}
		}
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 8));
		goalSelector.addGoal(2, new WaterAvoidingRandomStrollGoal(this, 0.8));
		goalSelector.addGoal(3, new RandomLookAroundGoal(this));
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		ItemStack held = player.getItemInHand(hand);
		if (!player.isAlive() || player.isSpectator() || !isAlive()) {
			return InteractionResult.PASS;
		}
		if (!held.isEmpty() && !held.is(YearEchoItems.LUCKY_MONEY.get()) && RedEnvelopeItem.gift(held).isEmpty()) {
			return super.mobInteract(player, hand);
		}
		if (player instanceof ServerPlayer server) {
			var data = player.getPersistentData();
			var saved = data.getCompound(Player.PERSISTED_NBT_TAG);
			long now = level().getGameTime();
			if (held.is(YearEchoItems.LUCKY_MONEY.get()) && !player.isShiftKeyDown()) {
				server.displayClientMessage(Component.translatable("message.yearecho.child.return_gift"), true);
			} else {
				if (!held.isEmpty()) {
					held.shrink(1);
					triggerAnim("festival", "receive");
					server.sendSystemMessage(Component.translatable("message.yearecho.child.thanks"));
				} else {
				if (saved.getLong(NEXT_GIFT) <= now) {
						saved.putLong(NEXT_GIFT, now + 24000L);
						data.put(Player.PERSISTED_NBT_TAG, saved);
						player.setItemInHand(hand, new ItemStack(YearEchoItems.LUCKY_MONEY.get()));
						triggerAnim("festival", "give");
					} else {
						triggerAnim("festival", "greet");
						server.sendSystemMessage(Component.translatable("message.yearecho.child.greet"));
					}
			}
			}
		}
		return InteractionResult.sidedSuccess(level().isClientSide());
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<FestivalChild>(this, "festival", 3,
				state -> state.setAndContinue(state.isMoving() ? WALK : IDLE))
				.triggerableAnim("greet", RawAnimation.begin().thenPlay("greet"))
				.triggerableAnim("receive", RawAnimation.begin().thenPlay("receive"))
				.triggerableAnim("give", RawAnimation.begin().thenPlay("give")));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return cache;
	}
}
