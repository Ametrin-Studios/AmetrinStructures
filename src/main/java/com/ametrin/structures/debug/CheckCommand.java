package com.ametrin.structures.debug;

import com.ametrin.structures.util.ASLog;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.jspecify.annotations.Nullable;

import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/// `/ametrin structures check [namespace]` looks for broken references in every structure, or the ones in a namespace. See [StructureCheck].
///
/// Chat shows the first problems, the log has all of them.
public final class CheckCommand {
    public static final class Keys {
        public static final String NONE = "commands.ametrin_structures.check.none";
        public static final String STARTED = "commands.ametrin_structures.check.started";
        public static final String FAILED = "commands.ametrin_structures.check.failed";
        public static final String CLEAN = "commands.ametrin_structures.check.clean";
        public static final String SUMMARY = "commands.ametrin_structures.check.summary";
        public static final String SKIPPED = "commands.ametrin_structures.check.skipped";
        public static final String PROBLEM = "commands.ametrin_structures.check.problem";
        public static final String MORE = "commands.ametrin_structures.check.more";

        private Keys() {}
    }

    private static final int MAX_LINES = 50;

    private CheckCommand() {}

    static LiteralArgumentBuilder<CommandSourceStack> check() {
        return Commands.literal("check")
                .executes(context -> check(context.getSource(), null))
                .then(namespace().executes(context -> check(context.getSource(), StringArgument.getString(context, "namespace"))));
    }

    /// The argument `namespace`, which suggests every namespace that has structures.
    static RequiredArgumentBuilder<CommandSourceStack, String> namespace() {
        return Commands.argument("namespace", StringArgument.word())
                .suggests(SuggestionProviders.serverOnly((server, _, builder) -> SuggestionContext.suggest(
                        server.registryAccess().lookupOrThrow(Registries.STRUCTURE).listElementIds()
                                .map(key -> key.identifier().getNamespace())
                                .distinct(),
                        builder)));
    }

    private static int check(CommandSourceStack source, @Nullable String namespace) {
        Predicate<Holder.Reference<Structure>> structures = namespace == null
                ? _ -> true
                : structure -> structure.key().identifier().getNamespace().equals(namespace);
        var count = source.getServer().registryAccess().lookupOrThrow(Registries.STRUCTURE).listElements().filter(structures).count();
        if (count == 0) {
            source.sendFailure(Component.translatable(Keys.NONE, String.valueOf(namespace)));
            return 0;
        }

        var server = source.getServer();
        source.sendSuccess(() -> Component.translatable(Keys.STARTED, count), false);
        CompletableFuture.supplyAsync(() -> StructureCheck.run(server, structures), Util.backgroundExecutor())
                .whenCompleteAsync((report, error) -> {
                    if (error != null) {
                        ASLog.error("structure check failed", error);
                        source.sendFailure(Component.translatable(Keys.FAILED, error.toString()));
                        return;
                    }
                    send(source, report);
                }, server);
        return (int) count;
    }

    private static void send(CommandSourceStack source, StructureCheck.Report report) {
        var problems = report.problems();
        if (problems.isEmpty()) {
            line(source, Component.translatable(Keys.CLEAN, report.structures(), report.templates())
                    .withStyle(ChatFormatting.GREEN));
        } else {
            line(source, Component.translatable(Keys.SUMMARY, report.structures(), report.templates(), problems.size()));
        }
        if (!report.skipped().isEmpty()) {
            var types = report.skipped().entrySet().stream()
                    .map(entry -> entry.getKey() + " (" + entry.getValue() + ")")
                    .collect(Collectors.joining(", "));
            line(source, Component.translatable(Keys.SKIPPED,
                    report.skipped().values().stream().mapToInt(Integer::intValue).sum(), types));
        }

        for (int i = 0; i < problems.size(); i++) {
            var problem = problems.get(i);
            var subject = Component.translatable(
                    problem.subject().translationKey(),
                    Component.literal(problem.id().toString()).withStyle(ChatFormatting.AQUA));
            ASLog.warn("structure check: {}: {}", subject.getString(), problem.message().getString());
            if (i < MAX_LINES) {
                line(source, Component.translatable(Keys.PROBLEM, subject, problem.message()));
            }
        }
        if (problems.size() > MAX_LINES) {
            line(source, Component.translatable(Keys.MORE, problems.size() - MAX_LINES));
        }
    }

    private static void line(CommandSourceStack source, Component line) {
        source.sendSuccess(() -> line, false);
    }
}
