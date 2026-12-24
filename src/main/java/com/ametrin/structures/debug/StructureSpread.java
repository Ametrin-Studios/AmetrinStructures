package com.ametrin.structures.debug;

import com.ametrin.structures.registry.ASRegistries;
import com.ametrin.structures.structure.ExtendedStructure;
import com.ametrin.structures.structure.StructureBuilder;
import com.ametrin.structures.structure.StructureSetOrder;
import com.ametrin.structures.structure.filter.PlacementFilter;
import com.mojang.datafixers.util.Either;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import org.jspecify.annotations.Nullable;

import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;

/// Works out where structures would generate around a chunk, and why the other candidate chunks fail,
/// without generating anything. It follows `ChunkGenerator#createStructures`: each set's placement picks
/// the chunks, a set with several structures tries them by weight until one fits, and each structure
/// checks the biome at its start position. The library's structures report which step failed. For
/// other structures every failure is reported as no generation point.
///
/// Only evaluates terrain noise, so it is safe to run off the server thread.
public final class StructureSpread {
    private StructureSpread() {}

    /// Why a candidate chunk did not generate the structure. `argument` names a filter or structure, or is empty.
    public record Reason(String key, String argument) {
        public static final Reason BIOME = new Reason("biome", "");
        public static final Reason NO_PIECES = new Reason("no_pieces", "");
        public static final Reason NO_START_HEIGHT = new Reason("no_start_height", "");
        public static final Reason NO_GENERATION_POINT = new Reason("no_generation_point", "");
        public static final Reason NOT_PICKED_FIRST = new Reason("not_picked_first", "");

        static final String FILTER = "filter";
        static final String TAKEN = "taken";

        public static Reason filtered(String filter) {
            return new Reason(FILTER, filter);
        }

        public static Reason takenBy(String structure) {
            return new Reason(TAKEN, structure);
        }

        public String translationKey() {
            return "commands.ametrin_structures.spread.reason." + key;
        }
    }

    public record Found(Holder<Structure> structure, BlockPos origin, BoundingBox box, BlockPos visit) {
        public Identifier id() {
            return StructureSpread.id(structure);
        }
    }

    /// @param inBiome whether `position` is in one of the structure's biomes
    public record RejectedSpot(Identifier structure, BlockPos position, Reason reason, boolean inBiome) {}

    public record Timing(long nanos, int attempts, Map<Step, Long> steps) {}

    /// @param argument names a filter or is empty
    public record Step(String key, String argument) {
        public static final Step BIOME_PRECHECK = new Step("biome_precheck", "");
        public static final Step PIECES = new Step("pieces", "");
        public static final Step START_HEIGHT = new Step("start_height", "");

        static Step filter(PlacementFilter filter) {
            return filter(filterName(filter));
        }

        public static Step filter(String filter) {
            return new Step("filter", filter);
        }

        public String translationKey() {
            return "commands.ametrin_structures.spread.step." + key;
        }
    }

    /// How one structure did at its set's candidate chunks. The found spots and the rejections add up to the set's candidates.
    public record StructureReport(Identifier id, List<Found> found, Map<Reason, Integer> rejections, Timing timing) {
        public IntSummaryStatistics startHeights() {
            return found.stream().mapToInt(spot -> spot.origin().getY()).summaryStatistics();
        }
    }

    /// @param radius         how far it looked, in chunks. When it stopped at the limit, the distance of the last structure.
    /// @param limited        whether it stopped at the limit
    /// @param candidateCount chunks the set's placement picked
    /// @param structures     the targets in the set, those with the most spots first
    /// @param rejectedSpots  candidates where no target generated, with the most useful reason. Only when asked for.
    /// @param spacing        each spot's horizontal distance to the closest other one (in blocks); empty with fewer than 2 spots
    public record SetReport(Identifier id, int radius, boolean limited, int candidateCount, List<StructureReport> structures, List<Found> found,
                            List<RejectedSpot> rejectedSpots, Optional<DoubleSummaryStatistics> spacing) {}

    /// @param sets          those with the most spots first
    /// @param found         of all sets, nearest first
    /// @param rejectedSpots of all sets, nearest first
    public record Report(List<SetReport> sets, List<Found> found, List<RejectedSpot> rejectedSpots) {}

    /// @param radius  as in [SetReport]
    /// @param limited as in [SetReport]
    /// @param spots   the picked chunks' centers on the surface, nearest first
    /// @param spacing as in [SetReport]
    public record Candidates(int radius, boolean limited, List<BlockPos> spots, Optional<DoubleSummaryStatistics> spacing) {}

    // Compares every pair, which is fine for the limited number of spots a report has.
    private static Optional<DoubleSummaryStatistics> spacing(List<BlockPos> spots) {
        if (spots.size() < 2) {
            return Optional.empty();
        }
        return Optional.of(spots.stream()
                .mapToDouble(spot -> spots.stream()
                        .filter(other -> other != spot)
                        .mapToDouble(other -> horizontalDistance(spot, other))
                        .min()
                        .orElseThrow())
                .summaryStatistics());
    }

    private static final class Tally implements ExtendedStructure.Timer {
        private final List<Found> found = new ArrayList<>();
        private final Map<Reason, Integer> rejections = new HashMap<>();
        private long nanos;
        private int attempts;
        private final Map<Step, Long> steps = new LinkedHashMap<>();

        void attempted(long nanos) {
            this.nanos += nanos;
            attempts++;
        }

        @Override
        public void biomePrecheck(long nanos) {
            steps.merge(Step.BIOME_PRECHECK, nanos, Long::sum);
        }

        @Override
        public void pieces(long nanos) {
            steps.merge(Step.PIECES, nanos, Long::sum);
        }

        @Override
        public void startHeight(long nanos) {
            steps.merge(Step.START_HEIGHT, nanos, Long::sum);
        }

        @Override
        public void filter(PlacementFilter filter, long nanos) {
            steps.merge(Step.filter(filter), nanos, Long::sum);
        }

        StructureReport report(Holder<Structure> structure) {
            return new StructureReport(id(structure), List.copyOf(found), Map.copyOf(rejections), new Timing(nanos, attempts, Collections.unmodifiableMap(steps)));
        }
    }

    private sealed interface Outcome {
        record Generated(Found found) implements Outcome {}

        record Rejected(Reason reason, Optional<BlockPos> position) implements Outcome {
            Rejected(Reason reason) {
                this(reason, Optional.empty());
            }
        }
    }

    /// Checks the chunks within `radius` chunks of `center`, nearest first, for each of the dimension's structure sets that
    /// `sets` accepts, until `limit` structures of the set generate. Structures that `targets` accepts are reported, the others in those sets can only
    /// take their spots. With `locateRejected`, the report also lists where each rejected candidate would
    /// have been. `placement` replaces the sets' placements if given.
    public static Report analyze(
            ServerLevel level, Predicate<Holder<StructureSet>> sets, Predicate<Holder<Structure>> targets,
            ChunkPos center, int radius, int limit, boolean locateRejected, @Nullable StructurePlacement placement) {
        // Sets don't affect each other. Exclusion zones only look at where another set's placement could generate something.
        var reports = level.getChunkSource().getGeneratorState().possibleStructureSets().stream()
                .filter(sets)
                .map(set -> analyzeSet(level, set, targets, center, radius, limit, locateRejected, placement != null ? placement : set.value().placement()))
                .sorted(Comparator.comparingInt((SetReport report) -> report.found().size()).reversed().thenComparing(SetReport::id))
                .toList();
        var centerBlock = new BlockPos(center.getMiddleBlockX(), 0, center.getMiddleBlockZ());
        return new Report(
                reports,
                reports.stream()
                        .flatMap(report -> report.found().stream())
                        .sorted(Comparator.comparingDouble(spot -> horizontalDistance(spot.origin(), centerBlock)))
                        .toList(),
                reports.stream()
                        .flatMap(report -> report.rejectedSpots().stream())
                        .sorted(Comparator.comparingDouble(spot -> horizontalDistance(spot.position(), centerBlock)))
                        .toList());
    }

    private static SetReport analyzeSet(
            ServerLevel level, Holder<StructureSet> holder, Predicate<Holder<Structure>> targets,
            ChunkPos center, int radius, int limit, boolean locateRejected, StructurePlacement placement) {
        var state = level.getChunkSource().getGeneratorState();
        var set = holder.value();
        var tallies = new LinkedHashMap<Holder<Structure>, Tally>();
        set.structures().forEach(entry -> tallies.put(entry.structure(), new Tally()));

        int candidates = 0;
        var found = new ArrayList<Found>();
        var rejectedSpots = new ArrayList<RejectedSpot>();
        int reached = radius;
        var nearest = new StructureCandidates<>(state, List.of(placement), Function.identity(), center, radius);
        while (found.size() < limit && nearest.hasNext()) {
            var chunk = nearest.next().chunk();
            candidates++;
            var rejected = new LinkedHashMap<Holder<Structure>, Outcome.Rejected>();
            boolean generated = false;
            for (var entry : tryChunk(level, state, set, chunk, tallies).entrySet()) {
                var structure = entry.getKey();
                if (!targets.test(structure)) {
                    continue;
                }
                var tally = tallies.get(structure);
                switch (entry.getValue()) {
                    case Outcome.Generated(Found spot) -> {
                        tally.found.add(spot);
                        found.add(spot);
                        reached = distance(center, chunk);
                        generated = true;
                    }
                    case Outcome.Rejected rejection -> {
                        tally.rejections.merge(rejection.reason(), 1, Integer::sum);
                        rejected.put(structure, rejection);
                    }
                }
            }
            if (locateRejected && !generated) {
                rejectedSpot(level, state, chunk, rejected).ifPresent(rejectedSpots::add);
            }
        }
        boolean limited = found.size() == limit;

        var structures = tallies.entrySet().stream()
                .filter(entry -> targets.test(entry.getKey()))
                .map(entry -> entry.getValue().report(entry.getKey()))
                .sorted(Comparator.comparingInt((StructureReport report) -> report.found().size()).reversed().thenComparing(StructureReport::id))
                .toList();
        return new SetReport(holder.unwrapKey().orElseThrow().identifier(), limited ? reached : radius, limited, candidates, structures,
                List.copyOf(found), List.copyOf(rejectedSpots), spacing(found.stream().map(Found::origin).toList()));
    }

    /// The up to `limit` nearest chunks `placement` picks within `radius` chunks of `center`, whatever would generate there.
    public static Candidates candidates(ServerLevel level, StructurePlacement placement, ChunkPos center, int radius, int limit) {
        var state = level.getChunkSource().getGeneratorState();
        var spots = new ArrayList<BlockPos>();
        int reached = radius;
        var nearest = new StructureCandidates<>(state, List.of(placement), Function.identity(), center, radius);
        while (spots.size() < limit && nearest.hasNext()) {
            var chunk = nearest.next().chunk();
            spots.add(surface(level, chunk.getMiddleBlockX(), chunk.getMiddleBlockZ()));
            reached = distance(center, chunk);
        }
        boolean limited = spots.size() == limit;
        return new Candidates(limited ? reached : radius, limited, List.copyOf(spots), spacing(spots));
    }

    /// In chunks, rounded up.
    static int distance(ChunkPos from, ChunkPos to) {
        return (int) Math.ceil(Math.sqrt(from.distanceSquared(to)));
    }

    /// What happens to each of the set's structures in one chunk, decided like vanilla does: the structures are tried
    /// in a weighted order seeded by the chunk, and the first one that fits wins. The ones after it are rejected as taken,
    /// and so are those skipped by [StructureBuilder#onlyWhenPickedFirst].
    private static Map<Holder<Structure>, Outcome> tryChunk(
            ServerLevel level, ChunkGeneratorStructureState state, StructureSet set, ChunkPos chunk, Map<Holder<Structure>, Tally> tallies) {
        var outcomes = new LinkedHashMap<Holder<Structure>, Outcome>();
        Outcome.@Nullable Rejected taken = null;
        for (var selected : StructureSetOrder.of(set, state.getLevelSeed(), chunk)) {
            var structure = selected.structure();
            if (taken != null) {
                outcomes.putIfAbsent(structure, taken);
                continue;
            }
            var outcome = attempt(level, state, structure, chunk, tallies.get(structure));
            outcomes.put(structure, outcome);
            if (outcome instanceof Outcome.Generated) {
                taken = new Outcome.Rejected(Reason.takenBy(name(structure)));
            }
        }
        if (taken != null) {
            var takenSpot = taken;
            outcomes.replaceAll((_, outcome) -> outcome instanceof Outcome.Rejected(var reason, _) && reason.equals(Reason.NOT_PICKED_FIRST) ? takenSpot : outcome);
        }
        return outcomes;
    }

    /// The most useful of the reasons structures were rejected for at `chunk`, preferring structures whose biome is there and that were tried.
    private static Optional<RejectedSpot> rejectedSpot(
            ServerLevel level, ChunkGeneratorStructureState state, ChunkPos chunk, Map<Holder<Structure>, Outcome.Rejected> rejected) {
        var surface = surface(level, chunk.getMiddleBlockX(), chunk.getMiddleBlockZ());
        return rejected.entrySet().stream()
                .map(entry -> {
                    var structure = entry.getKey();
                    var reason = entry.getValue().reason();
                    var position = entry.getValue().position().orElse(surface);
                    return new RejectedSpot(id(structure), position, reason, isInBiome(level, state, structure, chunk, reason, position));
                })
                .min(Comparator.comparing((RejectedSpot spot) -> !spot.inBiome())
                        .thenComparing(spot -> spot.reason().key().equals(Reason.TAKEN) || spot.reason().equals(Reason.NOT_PICKED_FIRST)));
    }

    private static Outcome attempt(ServerLevel level, ChunkGeneratorStructureState state, Holder<Structure> holder, ChunkPos chunk, Tally tally) {
        var context = context(level, state, holder.value(), chunk);
        long start = System.nanoTime();
        var evaluated = evaluate(holder.value(), context, tally);
        // Jigsaw structures only assemble their pieces when asked, so include that in the time.
        var pieces = evaluated.left().map(Structure.GenerationStub::getPiecesBuilder);
        tally.attempted(System.nanoTime() - start);
        return evaluated.<Outcome>map(stub -> found(holder, context, stub.position(), pieces.orElseThrow()), rejected -> rejected);
    }

    /// Where the structure generates, or why it doesn't.
    private static Either<Structure.GenerationStub, Outcome.Rejected> evaluate(Structure structure, Structure.GenerationContext context, ExtendedStructure.Timer timer) {
        if (!(structure instanceof ExtendedStructure extended)) {
            // Only the library's structures can say why they failed. For others this includes the biome check.
            return structure.findValidGenerationPoint(context)
                    .<Either<Structure.GenerationStub, Outcome.Rejected>>map(Either::left)
                    .orElseGet(() -> Either.right(new Outcome.Rejected(Reason.NO_GENERATION_POINT)));
        }
        return switch (extended.evaluateGenerationPoint(context, timer)) {
            case ExtendedStructure.Evaluation.Generated generated -> Either.left(generated.stub());
            case ExtendedStructure.Evaluation.WrongBiome wrongBiome ->
                    Either.right(new Outcome.Rejected(Reason.BIOME, Optional.of(wrongBiome.origin())));
            case ExtendedStructure.Evaluation.NoPieces ignored -> Either.right(new Outcome.Rejected(Reason.NO_PIECES));
            case ExtendedStructure.Evaluation.NoStartHeight ignored ->
                    Either.right(new Outcome.Rejected(Reason.NO_START_HEIGHT));
            case ExtendedStructure.Evaluation.Filtered filtered -> Either.right(new Outcome.Rejected(
                    Reason.filtered(filterName(filtered.filter())), Optional.of(filtered.origin())));
            case ExtendedStructure.Evaluation.NotPickedFirst ignored -> Either.right(new Outcome.Rejected(Reason.NOT_PICKED_FIRST));
        };
    }

    private static Outcome found(Holder<Structure> structure, Structure.GenerationContext context, BlockPos origin, StructurePiecesBuilder pieces) {
        if (pieces.isEmpty()) {
            return new Outcome.Rejected(Reason.NO_PIECES);
        }
        var box = pieces.getBoundingBox();
        var center = box.getCenter();
        int surface = context.chunkGenerator().getFirstFreeHeight(
                center.getX(), center.getZ(), Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
        var visit = new BlockPos(center.getX(), Math.max(box.maxY() + 1, surface), center.getZ());
        return new Outcome.Generated(new Found(structure, origin, box, visit));
    }

    static Structure.GenerationContext context(ServerLevel level, ChunkGeneratorStructureState state, Structure structure, ChunkPos chunk) {
        return context(level, state.getLevelSeed(), chunk, structure.biomes()::contains);
    }

    static Structure.GenerationContext context(ServerLevel level, long seed, ChunkPos chunk, Predicate<Holder<Biome>> validBiome) {
        var generator = level.getChunkSource().getGenerator();
        var randomState = level.getChunkSource().randomState();
        return new Structure.GenerationContext(
                level.registryAccess(),
                generator,
                generator.getBiomeSource(),
                randomState.createClimateSampler(SamplerContext.builder().enableCaches().build()),
                randomState,
                level.getServer().getStructureTemplateManager(),
                seed,
                chunk,
                level,
                validBiome);
    }

    private static boolean isInBiome(
            ServerLevel level, ChunkGeneratorStructureState state, Holder<Structure> structure, ChunkPos chunk, Reason reason, BlockPos position) {
        // The library's structures check the biome before their filters.
        return reason.key().equals(Reason.FILTER) || ExtendedStructure.isValidBiome(context(level, state, structure.value(), chunk), position);
    }

    private static BlockPos surface(ServerLevel level, int x, int z) {
        var chunkSource = level.getChunkSource();
        return new BlockPos(x, chunkSource.getGenerator().getFirstFreeHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, chunkSource.randomState()), z);
    }

    private static String filterName(PlacementFilter filter) {
        return String.valueOf(ASRegistries.PLACEMENT_FILTER_TYPES.getKey(filter.type()));
    }

    private static Identifier id(Holder<Structure> structure) {
        return structure.unwrapKey().orElseThrow().identifier();
    }

    private static String name(Holder<Structure> structure) {
        return structure.unwrapKey().map(key -> key.identifier().toString()).orElse("?");
    }

    static double horizontalDistance(BlockPos a, BlockPos b) {
        return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ());
    }
}
