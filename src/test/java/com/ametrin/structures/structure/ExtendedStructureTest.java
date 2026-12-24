package com.ametrin.structures.structure;

import com.ametrin.structures.structure.modular.*;
import com.mojang.serialization.Lifecycle;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.neoforged.testframework.junit.EphemeralTestServerProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(EphemeralTestServerProvider.class)
class ExtendedStructureTest {
    @Test
    void aStructureIsPickedFirstOnlyWhereItsSetTriesItFirst() {
        var first = structure();
        var second = structure();
        var set = new StructureSet(
                List.of(StructureSet.entry(Holder.direct(first)), StructureSet.entry(Holder.direct(second))),
                new RandomSpreadStructurePlacement(8, 4, RandomSpreadType.LINEAR, 0));
        var registries = registriesWith(set);
        var chunk = new ChunkPos(0, 0);
        var firstIsPicked = StructureSetOrder.of(set, 0, chunk).getFirst().structure().value() == first;
        assertEquals(firstIsPicked, first.isPickedFirst(registries, 0, chunk));
        assertEquals(!firstIsPicked, second.isPickedFirst(registries, 0, chunk));
        assertTrue(structure().isPickedFirst(registries, 0, chunk), "outside a set it counts as picked");
    }

    private static ExtendedStructure structure() {
        return new ModularStructure(
                new Structure.StructureSettings(HolderSet.empty()),
                ExtendedStructureSettings.DEFAULT,
                new PieceSources.SingleSource(TemplateEntry.of(Identifier.withDefaultNamespace("igloo/top"))),
                StartHeight.at(HeightAnchor.absolute(64)),
                LiquidSettings.IGNORE_WATERLOGGING,
                Optional.empty(),
                Optional.empty());
    }

    private static RegistryAccess registriesWith(StructureSet set) {
        var sets = new MappedRegistry<>(Registries.STRUCTURE_SET, Lifecycle.stable());
        Registry.register(sets, Identifier.fromNamespaceAndPath("test", "set"), set);
        return new RegistryAccess.ImmutableRegistryAccess(List.of(sets));
    }
}
