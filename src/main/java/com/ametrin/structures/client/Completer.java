package com.ametrin.structures.client;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContextBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.commands.suggestions.SuggestionContext;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import java.util.function.Supplier;

@FunctionalInterface
interface Completer {
    /// best first, empty when there are none
    List<Completion> complete(String value);

    static Completer filtering(Supplier<List<String>> candidates) {
        return value -> {
            String needle = value.toLowerCase(Locale.ROOT);
            List<String> prefixed = new ArrayList<>();
            List<String> containing = new ArrayList<>();
            for (String candidate : candidates.get()) {
                String lower = candidate.toLowerCase(Locale.ROOT);
                if (lower.equals(needle)) {
                    return List.of();
                }
                if (lower.startsWith(needle) || lower.substring(lower.indexOf(':') + 1).startsWith(needle)) {
                    prefixed.add(candidate);
                } else if (lower.contains(needle)) {
                    containing.add(candidate);
                }
            }
            prefixed.sort(Comparator.naturalOrder());
            containing.sort(Comparator.naturalOrder());
            prefixed.addAll(containing);
            return prefixed.stream().map(Completion::of).toList();
        };
    }

    static Completer blockState(Predicate<String> block) {
        return value -> blockStateSuggestions(value)
                .join()
                .getList()
                .stream()
                .map(suggestion -> new Completion(suggestion.getText(), suggestion.apply(value)))
                .filter(completion -> !completion.result().equals(value))
                .filter(completion -> value.contains("[") || block.test(completion.result()))
                .toList();
    }

    private static CompletableFuture<Suggestions> blockStateSuggestions(String value) {
        var source = Objects.requireNonNull(Minecraft.getInstance().getConnection(), "the screens only open in a level").getSuggestionsProvider();
        // The parser only reads the source, so the rest of the context can be empty.
        var dispatcher = new CommandDispatcher<SuggestionContext>();
        var context = new CommandContextBuilder<>(dispatcher, source, dispatcher.getRoot(), 0).build(value);
        try {
            return BlockStateParser.fillSuggestions(context, new SuggestionsBuilder(value, 0), false, false);
        } catch (CommandSyntaxException _) {
            return Suggestions.empty();
        }
    }

    record Completion(String label, String result) {
        public static Completion of(String value) {
            return new Completion(value, value);
        }
    }
}
