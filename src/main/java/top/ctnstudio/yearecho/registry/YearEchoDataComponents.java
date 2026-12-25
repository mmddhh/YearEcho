package top.ctnstudio.yearecho.registry;

import top.ctnstudio.yearecho.common.decoration.Ink;
import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import top.ctnstudio.yearecho.YearEcho;
import top.ctnstudio.yearecho.common.gameplay.firecracker.fuse.FuseState;

import java.util.Objects;

public final class YearEchoDataComponents {
	public static final DeferredRegister.DataComponents COMPONENTS =
			DeferredRegister.createDataComponents(Objects.requireNonNull(Registries.DATA_COMPONENT_TYPE), YearEcho.MOD_ID);

	public static final DeferredHolder<DataComponentType<?>, DataComponentType<CompoundTag>> SCORE =
			COMPONENTS.registerComponentType("instrument_score", builder -> builder.persistent(CompoundTag.CODEC)
					.networkSynchronized(ByteBufCodecs.COMPOUND_TAG));
	public static final DeferredHolder<DataComponentType<?>, DataComponentType<CompoundTag>> ENSEMBLE_DATA =
			COMPONENTS.registerComponentType("ensemble_data", builder -> builder.persistent(CompoundTag.CODEC)
					.networkSynchronized(ByteBufCodecs.COMPOUND_TAG));
	public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> TUBE_LAUNCH =
			COMPONENTS.registerComponentType("tube_launch", builder -> builder.persistent(Codec.BOOL)
					.networkSynchronized(ByteBufCodecs.BOOL));
	public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> SHOW =
			COMPONENTS.registerComponentType("show", builder -> builder.persistent(Codec.STRING)
					.networkSynchronized(ByteBufCodecs.stringUtf8(2048)));
	public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> SALVO_INDEX =
			COMPONENTS.registerComponentType("salvo_index", builder -> builder.persistent(Codec.intRange(0, 8))
					.networkSynchronized(ByteBufCodecs.VAR_INT));

	public static final DeferredHolder<DataComponentType<?>, DataComponentType<FuseState>> FUSE =
			COMPONENTS.registerComponentType("fuse", builder -> builder
					.persistent(FuseState.CODEC)
					.networkSynchronized(FuseState.STREAM_CODEC));

	public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> ARTWORK =
			COMPONENTS.registerComponentType("artwork", builder -> builder
					.persistent(Codec.STRING.xmap(data -> Ink.current(data) ? data : "", data -> data))
					.networkSynchronized(ByteBufCodecs.stringUtf8(Ink.MAX_DATA)));

	public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> SPARKLER_REMAINING =
			COMPONENTS.registerComponentType("sparkler_remaining", builder -> builder
					.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));

	public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> INCENSE_LIT =
			COMPONENTS.registerComponentType("incense_lit", builder -> builder
					.persistent(Codec.BOOL)
					.networkSynchronized(ByteBufCodecs.BOOL));

	public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> STICKY =
			COMPONENTS.registerComponentType("sticky", builder -> builder
					.persistent(Codec.BOOL)
					.networkSynchronized(ByteBufCodecs.BOOL));
	public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> HONEYCOMB_WATERPROOF =
			COMPONENTS.registerComponentType("honeycomb_waterproof", builder -> builder
					.persistent(Codec.BOOL)
					.networkSynchronized(ByteBufCodecs.BOOL));
}
