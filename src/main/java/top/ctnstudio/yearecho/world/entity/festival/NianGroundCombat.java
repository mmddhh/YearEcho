package top.ctnstudio.yearecho.world.entity.festival;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import top.ctnstudio.yearecho.registry.YearEchoItems;

class NianGroundCombat {
	static final int FLIGHT_COOLDOWN = 600;
	int flightCooldown = FLIGHT_COOLDOWN;
	int groundSkill;
	int kitchen;
	int followUp;
	private int nextAttack = 30;

	static boolean festivalFood(ItemStack food) {
		return food.is(YearEchoItems.DUMPLING.get()) || food.is(YearEchoItems.TANGYUAN.get())
				|| food.is(YearEchoItems.YUANXIAO.get()) || food.is(YearEchoItems.CANDY.get())
				|| food.is(YearEchoItems.RED_DATE.get()) || food.is(YearEchoItems.RICE_CAKE.get())
				|| food.is(YearEchoItems.POON_CHOI.get()) || food.is(YearEchoItems.WHOLE_FISH.get())
				|| food.is(YearEchoItems.KITCHEN_GOD_CANDY.get()) || food.is(YearEchoItems.GRANDMAS_PICKLED_GREENS.get())
				|| food.is(YearEchoItems.BEIJING_SAUCE_PORK.get()) || food.is(YearEchoItems.PINE_NUT_CORN.get())
				|| food.is(YearEchoItems.GINGER_COLA.get()) || food.is(YearEchoItems.BRAISED_LIONS_HEAD.get())
				|| food.is(YearEchoItems.CANDIED_SWEET_POTATO.get()) || food.is(YearEchoItems.LANGFANG_PORK_GARLIC_SCAPES.get())
				|| food.is(YearEchoItems.BAODING_BRAISED_CHICKEN.get()) || food.is(YearEchoItems.CRISPY_PORK.get())
				|| food.is(YearEchoItems.JIANFU_PORK.get()) || food.is(YearEchoItems.ROAST_CHICKEN.get());
	}

	void advance(NianBeast beast, ServerLevel server, LivingEntity target) {
		if (followUp > 0) {
			finishCombo(beast, server, target);
			return;
		}
		if (--flightCooldown <= 0 && kitchen == 0) {
			beast.prepareFlight();
			return;
		}
		if (--nextAttack > 0) {
			approach(beast, target);
			return;
		}
		if (beast.distanceToSqr(target) > 13 || !beast.hasLineOfSight(target)) {
			if (beast.tickCount % 8 == 0) {
				beast.getNavigation().moveTo(target, beast.cooking() ? 1.65 : 1.15);
			}
			return;
		}

		attack(beast, server, target);
	}

	private void finishCombo(NianBeast beast, ServerLevel server, LivingEntity target) {
		if (--followUp != 0) {
			return;
		}

		if (groundSkill == 2) {
			beast.sweep(server);
		} else {
			beast.claw(target, groundSkill == 3);
		}
	}

	private void approach(NianBeast beast, LivingEntity target) {
		if (beast.cooking() && nextAttack % 6 == 0) {
			beast.getNavigation().moveTo(target, 1.65);
		}
		if (nextAttack % 20 == 0 && !beast.cooking()) {
			beast.circle(target);
		}
	}

	private void attack(NianBeast beast, ServerLevel server, LivingEntity target) {
		if (beast.cooking()) {
			beast.claw(target, true);
			followUp = 12;
			nextAttack = 16;
			return;
		}

		groundSkill = (groundSkill + 1) % 5;
		nextAttack = 36 + beast.getRandom().nextInt(20);
		switch (groundSkill) {
			case 0 -> {
				beast.claw(target, false);
				followUp = 12;
			}
			case 1 -> beast.bite(target);
			case 2 -> {
				beast.sweep(server);
				followUp = 12;
			}
			case 3 -> {
				kitchen = 140;
				beast.getNavigation().moveTo(target, 1.65);
				beast.claw(target, true);
				followUp = 12;
			}
			case 4 -> beast.callSnow(server);
		}
	}
}
