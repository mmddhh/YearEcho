package top.ctnstudio.yearecho.common.advancement;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.advancements.Criterion;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;
import java.util.Optional;

public class SimpleEventTrigger extends SimpleCriterionTrigger<SimpleEventTrigger.TriggerInstance> {
	public static Criterion<TriggerInstance> createCriterion(SimpleEventTrigger trigger) {
		return trigger.createCriterion(new TriggerInstance(Optional.empty()));
	}

	@Override
	public @NotNull Codec<TriggerInstance> codec() {
		return TriggerInstance.CODEC;
	}

	public void trigger(ServerPlayer player) {
		trigger(player, instance -> true);
	}

	public record TriggerInstance(Optional<ContextAwarePredicate> player) implements SimpleInstance {
		public static final Codec<TriggerInstance> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				EntityPredicate.ADVANCEMENT_CODEC.optionalFieldOf("player").forGetter(TriggerInstance::player)
		).apply(instance, TriggerInstance::new));

		@Override
		public boolean equals(Object other) {
			if (this == other) {
				return true;
			}
			if (!(other instanceof TriggerInstance(Optional<ContextAwarePredicate> player1))) {
				return false;
			}
			return Objects.equals(player, player1);
		}

		@Override
		public @NotNull String toString() {
			return "TriggerInstance[player=" + player + "]";
		}
	}
}
