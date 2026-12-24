package com.ametrin.structures.debug;

import com.ametrin.structures.AmetrinStructures;
import com.ametrin.structures.network.ASPayloads;
import com.ametrin.structures.util.ASLog;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.*;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.*;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.scores.TeamColor;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.function.IntUnaryOperator;
import java.util.function.Predicate;

/// `/ametrin structures spread <structure_set> [radius] [color] [rejected]` reports where a set's structures
/// would generate around the caller and why the other candidate chunks fail.
/// It doesn't generate anything, see [StructureSpread]. It stops after the nearest [#MAX_STRUCTURES] structures of a set.
/// `spread structure <structure|#tag> …`, `spread namespace <namespace> …` and `spread all …` report on every set that has
/// one of those structures, and list the sets when there are several.
///
/// With Xaero's Minimap installed, the spots also show up as waypoints in `color`, which defaults to a
/// color based on the reported id. For `all` and `namespace` it defaults to a color based on each structure's id. `rejected` adds the failed candidates inside the structures' biomes
/// in gray, and `rejected all` adds every failed candidate. Both replace all earlier waypoints.
/// `spread clear` removes them.
///
/// `spread <structure_set> placement <placement>` uses that placement instead of the set's own.
/// `spread placement <placement> [radius] [color]` only reports the chunks a placement picks.
/// `/ametrin structures visit next|previous|<number>` teleports a player through the spots of their
/// last report, nearest first.
public final class SpreadCommand {
    public static final class Keys {
        public static final String INVALID_PLACEMENT = "commands.ametrin_structures.spread.invalid_placement";
        public static final String RINGS_PLACEMENT = "commands.ametrin_structures.spread.rings_placement";
        public static final String WITH_PLACEMENT = "commands.ametrin_structures.spread.with_placement";
        public static final String STARTED = "commands.ametrin_structures.spread.started";
        public static final String FAILED = "commands.ametrin_structures.spread.failed";
        public static final String PLACEMENT = "commands.ametrin_structures.spread.placement";
        public static final String PLACEMENT_STARTED = "commands.ametrin_structures.spread.placement_started";
        public static final String CANDIDATES = "commands.ametrin_structures.spread.candidates";
        public static final String LIMITED = "commands.ametrin_structures.spread.limited";
        public static final String CLEARED = "commands.ametrin_structures.spread.cleared";
        public static final String SET_UNUSED = "commands.ametrin_structures.spread.set_unused";
        public static final String ALL = "commands.ametrin_structures.spread.all";
        public static final String NAMESPACE = "commands.ametrin_structures.spread.namespace";
        public static final String NONE_IN_DIMENSION = "commands.ametrin_structures.spread.none_in_dimension";
        public static final String NO_SET = "commands.ametrin_structures.spread.no_set";
        public static final String SUMMARY = "commands.ametrin_structures.spread.summary";
        public static final String GENERATED = "commands.ametrin_structures.spread.generated";
        public static final String REJECTED = "commands.ametrin_structures.spread.rejected";
        public static final String SETS_SUMMARY = "commands.ametrin_structures.spread.sets_summary";
        public static final String SET = "commands.ametrin_structures.spread.set";
        public static final String SET_STRUCTURE = "commands.ametrin_structures.spread.set_structure";
        public static final String SET_STRUCTURES = "commands.ametrin_structures.spread.set_structures";
        public static final String SETS_WITHOUT_CANDIDATES = "commands.ametrin_structures.spread.sets_without_candidates";
        public static final String OUTSIDE_BIOME_HIDDEN = "commands.ametrin_structures.spread.outside_biome_hidden";
        public static final String WAYPOINTS_LIMITED = "commands.ametrin_structures.spread.waypoints_limited";
        public static final String HEIGHTS = "commands.ametrin_structures.spread.heights";
        public static final String HEIGHT_AT = "commands.ametrin_structures.spread.height_at";
        public static final String SPACING = "commands.ametrin_structures.spread.spacing";
        public static final String NEAREST = "commands.ametrin_structures.spread.nearest";
        public static final String VISIT_HINT = "commands.ametrin_structures.spread.visit_hint";
        public static final String TIMING = "commands.ametrin_structures.spread.timing";
        public static final String TIMING_STEP = "commands.ametrin_structures.spread.timing.step";
        public static final String TIMING_STEPS = "commands.ametrin_structures.spread.timing.steps";
        public static final String VISIT_NONE = "commands.ametrin_structures.visit.none";
        public static final String VISIT_ARRIVED = "commands.ametrin_structures.visit.arrived";
        public static final String VISIT_ARRIVED_CANDIDATE = "commands.ametrin_structures.visit.arrived_candidate";

        private Keys() {}
    }

    private static final int DEFAULT_RADIUS = 128;
    /// For `all` and `namespace`, which are about what is nearby.
    private static final int NEARBY_RADIUS = 32;
    private static final int MAX_RADIUS = 16_384;
    /// Per structure set, and for the chunks `spread placement` picks.
    private static final int MAX_STRUCTURES = 1000;
    private static final String VISIT_NEXT = "/ametrin structures visit next";

    private static final DynamicCommandExceptionType INVALID_PLACEMENT = new DynamicCommandExceptionType(
            error -> Component.translatableEscape(Keys.INVALID_PLACEMENT, error));
    private static final DynamicCommandExceptionType UNKNOWN_NAMESPACE = new DynamicCommandExceptionType(
            namespace -> Component.translatableEscape(CheckCommand.Keys.NONE, namespace));
    // Concentric ring positions are only computed once per world, for the sets' own placements.
    private static final SimpleCommandExceptionType RINGS_PLACEMENT = new SimpleCommandExceptionType(
            Component.translatable(Keys.RINGS_PLACEMENT));
    // Per player. Each placement report gets a number, so it keeps its own waypoints.
    private static final Map<UUID, Integer> PLACEMENT_REPORTS = new ConcurrentHashMap<>();

    /// For found and for rejected spots each, nearest first, so a dense structure doesn't flood the map mod.
    private static final int MAX_WAYPOINTS = 1000;

    private static final List<TeamColor> WAYPOINT_COLORS = TeamColor.VALUES.stream()
            .filter(color -> color != TeamColor.BLACK && color != TeamColor.GRAY && color != TeamColor.DARK_GRAY && color != TeamColor.WHITE)
            .toList();

    /// Each player's last report, for `visit`.
    private static final Map<UUID, Visits> VISITS = new ConcurrentHashMap<>();

    private SpreadCommand() {}

    private record Visits(ResourceKey<Level> dimension, List<Stop> stops, int index) {
        Visits at(int index) {
            return new Visits(dimension, stops, index);
        }
    }

    /// @param box empty for a chunk a placement picked
    private record Stop(Identifier id, TeamColor color, BlockPos origin, BlockPos target, Optional<BoundingBox> box) {
        static Stop of(StructureSpread.Found spot, TeamColor color) {
            return new Stop(spot.id(), color, spot.origin(), spot.visit(), Optional.of(spot.box()));
        }
    }

    private record Target(Kind kind, Identifier id, Predicate<Holder<StructureSet>> sets,
                          Predicate<Holder<Structure>> structures, @Nullable StructurePlacement placement) {
        enum Kind {
            STRUCTURE,
            TAG,
            SET,
            NAMESPACE,
            ALL;

            /// Whether it reports structures that have nothing to do with each other.
            boolean isMixed() {
                return this == NAMESPACE || this == ALL;
            }
        }

        static Target of(Kind kind, Identifier id, Predicate<Holder<Structure>> structures) {
            return new Target(kind, id, set -> set.unwrapKey().isPresent() && set.value().structures().stream().anyMatch(entry -> structures.test(entry.structure())), structures, null);
        }

        MutableComponent name() {
            return switch (kind) {
                case STRUCTURE, SET -> Component.literal(id.toString());
                case TAG -> Component.literal("#" + id);
                case NAMESPACE -> Component.translatable(Keys.NAMESPACE, id.getNamespace());
                case ALL -> Component.translatable(Keys.ALL);
            };
        }
    }

    @FunctionalInterface
    private interface TargetArgument {
        Target read(CommandContext<CommandSourceStack> context) throws CommandSyntaxException;
    }

    static LiteralArgumentBuilder<CommandSourceStack> spread() {
        return Commands.literal("spread")
                .then(Commands.literal("clear").executes(context -> clear(context.getSource())))
                .then(Commands.literal("placement")
                        .then(withCandidateOptions(Commands.argument("placement", CompoundTagArgument.compoundTag()))))
                .then(withOptions(Commands.literal("all"), SpreadCommand::all, NEARBY_RADIUS))
                .then(Commands.literal("namespace").then(withOptions(CheckCommand.namespace(), SpreadCommand::namespace, NEARBY_RADIUS)))
                .then(Commands.literal("structure")
                        .then(withOptions(Commands.argument("structure", ResourceOrTagArgument.resourceOrTag(Registries.STRUCTURE)), SpreadCommand::structures, DEFAULT_RADIUS)))
                .then(withOptions(Commands.argument("set", ResourceArgument.resource(Registries.STRUCTURE_SET)), SpreadCommand::set, DEFAULT_RADIUS)
                        .then(Commands.literal("placement")
                                .then(withOptions(
                                        Commands.argument("placement", CompoundTagArgument.compoundTag()).suggests(SuggestionProviders.serverOnly(SpreadCommand::suggestSetPlacement)),
                                        SpreadCommand::setWithPlacement, DEFAULT_RADIUS))));
    }

    static LiteralArgumentBuilder<CommandSourceStack> visit() {
        return Commands.literal("visit")
                .then(Commands.literal("next").executes(context -> visit(context.getSource(), index -> index + 1)))
                // Before the first visit (-1) this wraps to the last stop.
                .then(Commands.literal("previous").executes(context -> visit(context.getSource(), index -> Math.max(index, 0) - 1)))
                .then(Commands.argument("number", IntegerArgument.integer(1))
                        .executes(context -> {
                            int number = IntegerArgument.getInteger(context, "number");
                            return visit(context.getSource(), index -> number - 1);
                        }));
    }

    private static <T extends ArgumentBuilder<CommandSourceStack, T>> T withOptions(T node, TargetArgument target, int defaultRadius) {
        return node.executes(context -> spread(context, target.read(context), defaultRadius, null, Rejected.NONE))
                .then(withRejected(Commands.argument("radius", IntegerArgument.integer(1, MAX_RADIUS)), target, _ -> null)
                        .then(withRejected(Commands.argument("color", TeamColorArgument.teamColor()), target, SpreadCommand::color)));
    }

    private static <T extends ArgumentBuilder<CommandSourceStack, T>> T withCandidateOptions(T node) {
        return node.executes(context -> candidates(context, DEFAULT_RADIUS, null))
                .then(Commands.argument("radius", IntegerArgument.integer(1, MAX_RADIUS))
                        .executes(context -> candidates(context, radius(context), null))
                        .then(Commands.argument("color", TeamColorArgument.teamColor())
                                .executes(context -> candidates(context, radius(context), color(context)))));
    }

    private static <T extends ArgumentBuilder<CommandSourceStack, T>> T withRejected(
            T node, TargetArgument target, Function<CommandContext<CommandSourceStack>, @Nullable TeamColor> color) {
        return node.executes(context -> spread(context, target.read(context), radius(context), color.apply(context), Rejected.NONE))
                .then(Commands.literal("rejected")
                        .executes(context -> spread(context, target.read(context), radius(context), color.apply(context), Rejected.IN_BIOME))
                        .then(Commands.literal("all")
                                .executes(context -> spread(context, target.read(context), radius(context), color.apply(context), Rejected.ALL))));
    }

    private static Target structures(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var argument = ResourceOrTagArgument.getResourceOrTag(context, "structure", Registries.STRUCTURE);
        return argument.unwrap().map(
                structure -> Target.of(Target.Kind.STRUCTURE, structure.key().identifier(), argument),
                tag -> Target.of(Target.Kind.TAG, tag.key().location(), argument));
    }

    private static Target all(CommandContext<CommandSourceStack> context) {
        return Target.of(Target.Kind.ALL, AmetrinStructures.locate("all"), SpreadCommand::hasId);
    }

    private static Target namespace(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var namespace = StringArgument.getString(context, "namespace");
        var registered = context.getSource().getServer().registryAccess().lookupOrThrow(Registries.STRUCTURE).listElementIds();
        if (registered.noneMatch(key -> key.identifier().getNamespace().equals(namespace))) {
            throw UNKNOWN_NAMESPACE.create(namespace);
        }
        return Target.of(Target.Kind.NAMESPACE, Identifier.fromNamespaceAndPath(namespace, "all"),
                structure -> structure.unwrapKey().filter(key -> key.identifier().getNamespace().equals(namespace)).isPresent());
    }

    private static Target set(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var key = ResourceArgument.getResource(context, "set", Registries.STRUCTURE_SET).key();
        return new Target(Target.Kind.SET, key.identifier(), set -> set.is(key), SpreadCommand::hasId, null);
    }

    // Structures defined inline in a set have no id to report.
    private static boolean hasId(Holder<Structure> structure) {
        return structure.unwrapKey().isPresent();
    }

    private static Target setWithPlacement(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var target = set(context);
        return new Target(target.kind(), target.id(), target.sets(), target.structures(), placement(context));
    }

    private static CompletableFuture<Suggestions> suggestSetPlacement(MinecraftServer server, CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) throws CommandSyntaxException {
        var placement = ResourceArgument.getResource(context, "set", Registries.STRUCTURE_SET).value().placement();
        if (!(placement instanceof ConcentricRingsStructurePlacement)) {
            StructurePlacement.CODEC.encodeStart(server.registryAccess().createSerializationContext(NbtOps.INSTANCE), placement).result()
                    .map(Tag::toString)
                    .filter(snbt -> snbt.startsWith(builder.getRemaining()))
                    .ifPresent(builder::suggest);
        }
        return builder.buildFuture();
    }

    private static StructurePlacement placement(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var ops = context.getSource().getServer().registryAccess().createSerializationContext(NbtOps.INSTANCE);
        var placement = StructurePlacement.CODEC.parse(ops, CompoundTagArgument.getCompoundTag(context, "placement"))
                .getOrThrow(INVALID_PLACEMENT::create);
        if (placement instanceof ConcentricRingsStructurePlacement) {
            throw RINGS_PLACEMENT.create();
        }
        return placement;
    }

    public static void forget(PlayerEvent.PlayerLoggedOutEvent event) {
        VISITS.remove(event.getEntity().getUUID());
        PLACEMENT_REPORTS.remove(event.getEntity().getUUID());
    }

    private static int nextPlacementReport(CommandSourceStack source) {
        var player = source.getPlayer();
        return PLACEMENT_REPORTS.merge(player != null ? player.getUUID() : Util.NIL_UUID, 1, Integer::sum);
    }

    private static int radius(CommandContext<CommandSourceStack> context) {
        return IntegerArgument.getInteger(context, "radius");
    }

    private static TeamColor color(CommandContext<CommandSourceStack> context) {
        return TeamColorArgument.getTeamColor(context, "color");
    }

    enum Rejected {
        NONE,
        /// Only spots inside the biomes of the rejected structure. It can't generate at the others anyway.
        IN_BIOME,
        ALL;

        boolean accepts(StructureSpread.RejectedSpot spot) {
            return this == ALL || this == IN_BIOME && spot.inBiome();
        }
    }

    private static int spread(CommandContext<CommandSourceStack> context, Target target, int radius, @Nullable TeamColor color, Rejected rejected) {
        var source = context.getSource();
        Identifier reportId;
        Function<Identifier, TeamColor> colors;
        Component name;
        if (target.kind().isMixed()) {
            reportId = target.id();
            colors = color != null ? _ -> color : SpreadCommand::defaultColor;
            name = target.name();
        } else if (target.placement() == null) {
            reportId = target.id();
            var waypointColor = color != null ? color : defaultColor(target.id());
            colors = _ -> waypointColor;
            name = target.name().withColor(waypointColor.textColor());
        } else {
            int number = nextPlacementReport(source);
            reportId = target.id().withSuffix("/placement_" + number);
            var waypointColor = color != null ? color : randomColor();
            colors = _ -> waypointColor;
            name = Component.translatable(Keys.WITH_PLACEMENT, target.name().withColor(waypointColor.textColor()), number);
        }
        var level = source.getLevel();
        var center = ChunkPos.containing(BlockPos.containing(source.getPosition()));
        var player = source.getPlayer();

        source.sendSuccess(() -> Component.translatable(Keys.STARTED, name, radius), false);
        CompletableFuture.supplyAsync(() -> StructureSpread.analyze(
                        level, target.sets(), target.structures(), center, radius, MAX_STRUCTURES, rejected != Rejected.NONE, target.placement()), Util.backgroundExecutor())
                .whenCompleteAsync((report, error) -> {
                    if (error != null) {
                        ASLog.error("structure spread report failed", error);
                        source.sendFailure(Component.translatable(Keys.FAILED, error.toString()));
                        return;
                    }
                    // A player who left in the meantime was already removed. Storing their report would leak it.
                    if (player != null && !player.hasDisconnected()) {
                        var stops = report.found().stream().map(spot -> Stop.of(spot, colors.apply(spot.id()))).toList();
                        VISITS.put(player.getUUID(), new Visits(level.dimension(), stops, -1));
                        sendWaypoints(player, reportId, level.dimension(), rejected, stops, report.rejectedSpots());
                    }
                    send(source, target, radius, name, colors, rejected, report);
                }, source.getServer());
        return 1;
    }

    private static int candidates(CommandContext<CommandSourceStack> context, int radius, @Nullable TeamColor color) throws CommandSyntaxException {
        var placement = placement(context);
        var source = context.getSource();
        int number = nextPlacementReport(source);
        var report = Identifier.fromNamespaceAndPath(AmetrinStructures.MOD_ID, "placement/" + number);
        var waypointColor = color != null ? color : randomColor();
        var name = Component.translatable(Keys.PLACEMENT, number).withColor(waypointColor.textColor());
        var level = source.getLevel();
        var center = ChunkPos.containing(BlockPos.containing(source.getPosition()));
        var player = source.getPlayer();

        source.sendSuccess(() -> Component.translatable(Keys.PLACEMENT_STARTED, name, radius), false);
        CompletableFuture.supplyAsync(() -> StructureSpread.candidates(level, placement, center, radius, MAX_STRUCTURES), Util.backgroundExecutor())
                .whenCompleteAsync((candidates, error) -> {
                    if (error != null) {
                        ASLog.error("placement spread report failed", error);
                        source.sendFailure(Component.translatable(Keys.FAILED, error.toString()));
                        return;
                    }
                    var stops = candidates.spots().stream().map(spot -> new Stop(report, waypointColor, spot, spot, Optional.<BoundingBox>empty())).toList();
                    if (player != null && !player.hasDisconnected()) {
                        VISITS.put(player.getUUID(), new Visits(level.dimension(), stops, -1));
                        sendWaypoints(player, report, level.dimension(), Rejected.NONE, stops, List.of());
                    }
                    line(source, Component.translatable(Keys.CANDIDATES, name, candidates.spots().size(), candidates.radius()));
                    if (candidates.limited()) {
                        line(source, Component.translatable(Keys.LIMITED, MAX_STRUCTURES));
                    }
                    sendSpacing(source, candidates.spacing());
                    if (!candidates.spots().isEmpty()) {
                        sendNearest(source, candidates.spots().getFirst());
                    }
                }, source.getServer());
        return 1;
    }

    static TeamColor defaultColor(Identifier id) {
        return WAYPOINT_COLORS.get(Math.floorMod(id.hashCode(), WAYPOINT_COLORS.size()));
    }

    private static TeamColor randomColor() {
        return WAYPOINT_COLORS.get(ThreadLocalRandom.current().nextInt(WAYPOINT_COLORS.size()));
    }

    private static void sendWaypoints(
            ServerPlayer player, Identifier report, ResourceKey<Level> dimension, Rejected shownRejected,
            List<Stop> stops, List<StructureSpread.RejectedSpot> rejectedSpots) {
        if (!player.connection.hasChannel(ASPayloads.SpreadWaypoints.TYPE)) {
            return;
        }
        var found = stops.stream()
                .limit(MAX_WAYPOINTS)
                .map(stop -> new ASPayloads.SpreadWaypoints.FoundSpot(stop.origin(), stop.id(), stop.color()))
                .toList();
        var rejected = rejectedSpots.stream()
                .filter(shownRejected::accepts)
                .limit(MAX_WAYPOINTS)
                .map(spot -> new ASPayloads.SpreadWaypoints.RejectedSpot(spot.structure(), spot.position(), spot.reason().key(), spot.reason().argument()))
                .toList();
        PacketDistributor.sendToPlayer(player, new ASPayloads.SpreadWaypoints(
                report, dimension, shownRejected != Rejected.NONE, found, rejected));
    }

    private static int clear(CommandSourceStack source) throws CommandSyntaxException {
        var player = source.getPlayerOrException();
        PLACEMENT_REPORTS.remove(player.getUUID());
        if (player.connection.hasChannel(ASPayloads.ClearSpreadWaypoints.TYPE)) {
            PacketDistributor.sendToPlayer(player, ASPayloads.ClearSpreadWaypoints.INSTANCE);
        }
        source.sendSuccess(() -> Component.translatable(Keys.CLEARED), false);
        return 1;
    }

    private static void send(
            CommandSourceStack source, Target target, int radius, Component name, Function<Identifier, TeamColor> colors, Rejected rejected,
            StructureSpread.Report report) {
        switch (report.sets().size()) {
            case 0 -> {
                var reason = switch (target.kind()) {
                    case STRUCTURE, TAG -> Keys.NO_SET;
                    case SET -> Keys.SET_UNUSED;
                    case NAMESPACE, ALL -> Keys.NONE_IN_DIMENSION;
                };
                source.sendFailure(Component.translatable(reason, name));
                return;
            }
            case 1 -> sendSet(source, target, name, colors, report);
            default -> sendSets(source, radius, name, colors, report);
        }

        long shownRejected = report.rejectedSpots().stream().filter(rejected::accepts).count();
        long hiddenRejected = report.rejectedSpots().size() - shownRejected;
        if (hiddenRejected > 0) {
            line(source, Component.translatable(Keys.OUTSIDE_BIOME_HIDDEN, hiddenRejected));
        }
        if (report.found().size() > MAX_WAYPOINTS || shownRejected > MAX_WAYPOINTS) {
            line(source, Component.translatable(Keys.WAYPOINTS_LIMITED, MAX_WAYPOINTS));
        }
        if (!report.found().isEmpty()) {
            sendNearest(source, report.found().getFirst().origin());
        }
    }

    /// Everything about the report's only set.
    private static void sendSet(CommandSourceStack source, Target target, Component name, Function<Identifier, TeamColor> colors, StructureSpread.Report report) {
        var set = report.sets().getFirst();
        int generated = set.found().size();
        int percent = set.candidateCount() == 0 ? 0 : Math.round(100F * generated / set.candidateCount());
        line(source, Component.translatable(Keys.SUMMARY, name, set.radius(), set.candidateCount(), generated, percent));
        if (set.limited()) {
            line(source, Component.translatable(Keys.LIMITED, MAX_STRUCTURES));
        }
        for (var structure : set.structures()) {
            if (target.kind() != Target.Kind.STRUCTURE) {
                line(source, Component.translatable(Keys.GENERATED, structureName(structure, colors), structure.found().size()));
            }
            structure.rejections().entrySet().stream()
                    .sorted(Map.Entry.<StructureSpread.Reason, Integer>comparingByValue().reversed())
                    .forEach(entry -> line(source, Component.translatable(Keys.REJECTED, entry.getValue(), reason(entry.getKey()))));
            if (!structure.found().isEmpty()) {
                sendHeights(source, structure, report.found());
            }
            sendTiming(source, structure.timing());
        }
        sendSpacing(source, set.spacing());
    }

    /// One line per set, which runs the set's own report when clicked.
    private static void sendSets(CommandSourceStack source, int radius, Component name, Function<Identifier, TeamColor> colors, StructureSpread.Report report) {
        line(source, Component.translatable(Keys.SETS_SUMMARY, name, radius, report.found().size(), report.sets().size()));
        var withCandidates = report.sets().stream().filter(set -> set.candidateCount() > 0).toList();
        for (var set : withCandidates) {
            var command = "/ametrin structures spread " + set.id() + " " + radius;
            var id = Component.literal(set.id().toString()).withStyle(style -> style
                    .withUnderlined(true)
                    .withClickEvent(new ClickEvent.RunCommand(command))
                    .withHoverEvent(new HoverEvent.ShowText(Component.literal(command))));
            if (set.structures().size() == 1) {
                id.withColor(colors.apply(set.structures().getFirst().id()).textColor());
            }
            line(source, Component.translatable(Keys.SET, id, set.found().size(), set.candidateCount()));
            if (set.structures().size() > 1 && !set.found().isEmpty()) {
                var structures = set.structures().stream()
                        .filter(structure -> !structure.found().isEmpty())
                        .map(structure -> Component.translatable(Keys.SET_STRUCTURE, structure.found().size(), structureName(structure, colors)))
                        .toList();
                line(source, Component.translatable(Keys.SET_STRUCTURES, ComponentUtils.formatList(structures, Component.literal(", "))));
            }
            if (set.limited()) {
                line(source, Component.translatable(Keys.LIMITED, MAX_STRUCTURES));
            }
        }
        int withoutCandidates = report.sets().size() - withCandidates.size();
        if (withoutCandidates > 0) {
            line(source, Component.translatable(Keys.SETS_WITHOUT_CANDIDATES, withoutCandidates));
        }
    }

    private static Component structureName(StructureSpread.StructureReport structure, Function<Identifier, TeamColor> colors) {
        return Component.literal(structure.id().toString()).withColor(colors.apply(structure.id()).textColor());
    }

    /// @param visits all found spots, in the order `visit` numbers them
    private static void sendHeights(CommandSourceStack source, StructureSpread.StructureReport structure, List<StructureSpread.Found> visits) {
        var found = structure.found();
        var byHeight = Comparator.comparingInt((StructureSpread.Found spot) -> spot.origin().getY());
        line(source, Component.translatable(Keys.HEIGHTS, String.format("%.1f", structure.startHeights().getAverage()),
                visitable(source, visits, Collections.min(found, byHeight)), visitable(source, visits, Collections.max(found, byHeight))));
    }

    /// The spot's height and coordinates. For a player, clicking them visits the spot.
    private static Component visitable(CommandSourceStack source, List<StructureSpread.Found> found, StructureSpread.Found spot) {
        var origin = spot.origin();
        var coordinates = coordinates(origin);
        if (source.getPlayer() != null) {
            var command = "/ametrin structures visit " + (found.indexOf(spot) + 1);
            coordinates.withStyle(style -> style.withUnderlined(true)
                    .withClickEvent(new ClickEvent.RunCommand(command))
                    .withHoverEvent(new HoverEvent.ShowText(Component.literal(command))));
        }
        return Component.translatable(Keys.HEIGHT_AT, origin.getY(), coordinates);
    }

    private static void sendSpacing(CommandSourceStack source, Optional<DoubleSummaryStatistics> spacing) {
        spacing.ifPresent(stats -> line(source, Component.translatable(
                Keys.SPACING, Math.round(stats.getAverage()), Math.round(stats.getMin()))));
    }

    private static void sendNearest(CommandSourceStack source, BlockPos nearest) {
        var here = BlockPos.containing(source.getPosition());
        line(source, Component.translatable(Keys.NEAREST,
                Math.round(StructureSpread.horizontalDistance(nearest, here)), coordinates(nearest)));
        if (source.getPlayer() != null) {
            line(source, Component.translatable(Keys.VISIT_HINT)
                    .withStyle(style -> style.withColor(ChatFormatting.GREEN)
                            .withClickEvent(new ClickEvent.RunCommand(VISIT_NEXT))
                            .withHoverEvent(new HoverEvent.ShowText(Component.literal(VISIT_NEXT)))));
        }
    }

    private static void sendTiming(CommandSourceStack source, StructureSpread.Timing timing) {
        if (timing.attempts() == 0) {
            return;
        }
        line(source, Component.translatable(Keys.TIMING, duration(timing.nanos()), timing.attempts(), duration((double) timing.nanos() / timing.attempts())));
        if (timing.steps().isEmpty()) {
            return;
        }
        var steps = timing.steps().entrySet().stream()
                .map(entry -> Component.translatable(Keys.TIMING_STEP,
                        Component.translatable(entry.getKey().translationKey(), entry.getKey().argument()),
                        duration(entry.getValue()),
                        Math.round(100.0 * entry.getValue() / Math.max(timing.nanos(), 1))))
                .toList();
        line(source, Component.translatable(Keys.TIMING_STEPS, ComponentUtils.formatList(steps, Component.literal(", "))));
    }

    private static String duration(double nanos) {
        if (nanos >= 1e9) {
            return String.format("%.1f s", nanos / 1e9);
        }
        if (nanos >= 1e6) {
            return String.format("%.1f ms", nanos / 1e6);
        }
        return String.format("%.1f µs", nanos / 1e3);
    }

    private static int visit(CommandSourceStack source, IntUnaryOperator step) throws CommandSyntaxException {
        var player = source.getPlayerOrException();
        var visits = VISITS.get(player.getUUID());
        if (visits == null || visits.stops().isEmpty()) {
            source.sendFailure(Component.translatable(Keys.VISIT_NONE));
            return 0;
        }
        var level = source.getServer().getLevel(visits.dimension());
        if (level == null) {
            source.sendFailure(Component.translatable(Keys.VISIT_NONE));
            return 0;
        }

        int count = visits.stops().size();
        int index = Math.floorMod(step.applyAsInt(visits.index()), count);
        VISITS.put(player.getUUID(), visits.at(index));
        var stop = visits.stops().get(index);
        var target = stop.target();
        player.teleportTo(level, target.getX() + 0.5, target.getY(), target.getZ() + 0.5, Set.of(), player.getYRot(), player.getXRot(), true);

        source.sendSuccess(() -> stop.box()
                .map(box -> Component.translatable(Keys.VISIT_ARRIVED,
                        index + 1, count, Component.literal(stop.id().toString()).withColor(stop.color().textColor()), coordinates(stop.origin()),
                        box.getXSpan() + "×" + box.getYSpan() + "×" + box.getZSpan()))
                .orElseGet(() -> Component.translatable(Keys.VISIT_ARRIVED_CANDIDATE, index + 1, count, coordinates(stop.origin()))), false);
        return index + 1;
    }

    private static void line(CommandSourceStack source, Component line) {
        source.sendSuccess(() -> line, false);
    }

    private static Component reason(StructureSpread.Reason reason) {
        return Component.translatable(reason.translationKey(), reason.argument());
    }

    private static MutableComponent coordinates(BlockPos pos) {
        return Component.literal(pos.getX() + " " + pos.getY() + " " + pos.getZ()).withStyle(ChatFormatting.AQUA);
    }
}
