package com.ametrin.structures.processor;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.jspecify.annotations.Nullable;

import java.util.function.Function;
import java.util.function.Predicate;

/// Replaces blocks matching `condition` with `change_to`, each with probability `chance`, rolled per position.
/// `change_to` is a block state or a weighted list of them, picked from per position.
/// With `preserve_state`, properties both blocks have are copied over, and so is block entity data, which is otherwise only kept if the block stays the same.
public class ReplaceBlockProcessor implements StructureProcessor {
    private static final Codec<WeightedList<BlockState>> CHANGE_TO_CODEC = Codec.either(BlockState.CODEC, WeightedList.nonEmptyCodec(BlockState.CODEC)).xmap(
            either -> either.map(WeightedList::of, Function.identity()),
            states -> states.unwrap().size() == 1 ? Either.left(states.unwrap().getFirst().value()) : Either.right(states));

    public static final MapCodec<ReplaceBlockProcessor> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                    Condition.CODEC.fieldOf("condition").forGetter(p -> p.condition),
                    Codec.floatRange(0.0F, 1.0F).optionalFieldOf("chance", 1.0F).forGetter(p -> p.chance),
                    CHANGE_TO_CODEC.fieldOf("change_to").forGetter(p -> p.changeTo),
                    Codec.BOOL.optionalFieldOf("preserve_state", false).forGetter(p -> p.preserveState))
            .apply(instance, ReplaceBlockProcessor::new));

    private final Condition condition;
    private final float chance;
    private final WeightedList<BlockState> changeTo;
    private final boolean preserveState;

    private ReplaceBlockProcessor(Condition condition, float chance, WeightedList<BlockState> changeTo, boolean preserveState) {
        this.condition = condition;
        this.chance = chance;
        this.changeTo = changeTo;
        this.preserveState = preserveState;
    }

    public static Builder replace(Holder<Block> block) {
        return replace(block.value());
    }

    /// Replaces `block` in any state.
    public static Builder replace(Block block) {
        return new Builder(new Condition.IsBlock(block));
    }

    public static Builder replace(TagKey<Block> tag) {
        return new Builder(new Condition.InTag(tag));
    }

    /// Replaces only this exact state.
    public static Builder replace(BlockState state) {
        return new Builder(new Condition.IsState(state));
    }

    @Override
    public StructureTemplate.@Nullable StructureBlockInfo processBlock(LevelReader level, BlockPos targetPosition, BlockPos referencePos, StructureTemplate.StructureBlockInfo original, StructureTemplate.StructureBlockInfo current, StructurePlaceSettings settings, @Nullable StructureTemplate template) {
        if (!condition.test(current.state())) {
            return current;
        }
        var random = settings.getRandom(current.pos());
        if (random.nextFloat() >= chance) {
            return current;
        }
        var replacement = changeTo.getRandomOrThrow(random);
        // Rotation and mirroring apply after processing.
        BlockState state = preserveState ? mergeProperties(current.state(), replacement) : replacement;
        // Another block's block entity data would load into the new block's block entity.
        var keepData = preserveState || state.is(current.state().getBlock());
        return new StructureTemplate.StructureBlockInfo(current.pos(), state, keepData ? current.nbt() : null);
    }

    private static BlockState mergeProperties(BlockState source, BlockState target) {
        var result = target;
        for (var property : source.getProperties()) {
            result = copyProperty(source, result, property);
        }
        return result;
    }

    private static <T extends Comparable<T>> BlockState copyProperty(BlockState source, BlockState target, Property<T> property) {
        return target.hasProperty(property) ? target.setValue(property, source.getValue(property)) : target;
    }

    @Override
    public MapCodec<ReplaceBlockProcessor> codec() {
        return CODEC;
    }

    public static final class Builder {
        private final Condition condition;
        private final WeightedList.Builder<BlockState> changeTo = WeightedList.builder();
        private float chance = 1.0F;
        private boolean preserveState = false;

        private Builder(Condition condition) {
            this.condition = condition;
        }

        /// How likely each matching block is replaced, from 0 to 1. Defaults to 1.
        public Builder chance(float chance) {
            if (!(chance >= 0.0F && chance <= 1.0F)) {
                throw new IllegalArgumentException("chance must be between 0 and 1, got " + chance);
            }
            this.chance = chance;
            return this;
        }

        public Builder with(Holder<Block> block) {
            return with(1, block);
        }

        public Builder with(Block block) {
            return with(1, block);
        }

        public Builder with(BlockState state) {
            return with(1, state);
        }

        /// Adds one of several replacements, picked by weight.
        public Builder with(int weight, Holder<Block> block) {
            return with(weight, block.value());
        }

        /// Adds one of several replacements, picked by weight.
        public Builder with(int weight, Block block) {
            return with(weight, block.defaultBlockState());
        }

        /// Adds one of several replacements, picked by weight.
        public Builder with(int weight, BlockState state) {
            changeTo.add(state, weight);
            return this;
        }

        /// Copies the properties both blocks have, and the block entity data.
        public Builder preserveState() {
            this.preserveState = true;
            return this;
        }

        public ReplaceBlockProcessor build() {
            var changeTo = this.changeTo.build();
            if (changeTo.isEmpty()) {
                throw new IllegalStateException("a replace block processor needs a replacement, add one using with(...)");
            }
            return new ReplaceBlockProcessor(condition, chance, changeTo, preserveState);
        }
    }

    sealed interface Condition extends Predicate<BlockState> {
        Codec<Condition> CODEC = Codec.either(
                        Codec.either(TagKey.hashedCodec(Registries.BLOCK), BuiltInRegistries.BLOCK.byNameCodec()),
                        BlockState.CODEC)
                .xmap(
                        either -> either.map(name -> name.map(InTag::new, IsBlock::new), IsState::new),
                        condition -> switch (condition) {
                            case InTag(TagKey<Block> tag) -> Either.left(Either.left(tag));
                            case IsBlock(Block block) -> Either.left(Either.right(block));
                            case IsState(BlockState state) -> Either.right(state);
                        });

        record IsBlock(Block block) implements Condition {
            @Override
            public boolean test(BlockState state) {
                return state.is(block);
            }
        }

        record InTag(TagKey<Block> tag) implements Condition {
            @Override
            public boolean test(BlockState state) {
                return state.is(tag);
            }
        }

        record IsState(BlockState state) implements Condition {
            @Override
            public boolean test(BlockState other) {
                return other == state;
            }
        }
    }
}
