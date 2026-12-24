package com.ametrin.structures.debug;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;

import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;

/// Game tests rather than unit tests, since a report needs a server level.
public final class SpreadGameTests {
    public static final Map<String, Consumer<GameTestHelper>> TESTS = Map.of(
            "spread_accounts_for_every_candidate", SpreadGameTests::accountsForEveryCandidate);

    private SpreadGameTests() {}

    private static void accountsForEveryCandidate(GameTestHelper helper) {
        // The test level is a desert, so only one of the villages fits.
        var villages = villages(helper, _ -> true);
        helper.assertValueEqual(villages.structures().size(), 5, "villages in the set");
        helper.assertTrue(villages.candidateCount() > 1, "more than one candidate, got " + villages.candidateCount());
        for (var structure : villages.structures()) {
            int rejections = structure.rejections().values().stream().mapToInt(Integer::intValue).sum();
            helper.assertValueEqual(structure.found().size() + rejections, villages.candidateCount(), "spots and rejections of " + structure.id());
        }
        var desert = villages.structures().getFirst();
        helper.assertValueEqual(desert.id(), BuiltinStructures.VILLAGE_DESERT.identifier(), "village with the most spots");
        helper.assertValueEqual(desert.found(), villages.found(), "spots of the set");

        // Alone it reports the same as within the whole set.
        var alone = villages(helper, structure -> structure.is(BuiltinStructures.VILLAGE_DESERT));
        helper.assertValueEqual(alone.structures().size(), 1, "reported structures");
        helper.assertValueEqual(alone.structures().getFirst().rejections(), desert.rejections(), "rejections");
        helper.assertValueEqual(alone.found(), villages.found(), "spots");
        helper.succeed();
    }

    private static StructureSpread.SetReport villages(GameTestHelper helper, Predicate<Holder<Structure>> structures) {
        var center = ChunkPos.containing(helper.absolutePos(BlockPos.ZERO));
        var report = StructureSpread.analyze(helper.getLevel(), set -> set.is(BuiltinStructureSets.VILLAGES), structures, center, 100, 1000, true, null);
        helper.assertValueEqual(report.sets().size(), 1, "reported sets");
        return report.sets().getFirst();
    }
}
