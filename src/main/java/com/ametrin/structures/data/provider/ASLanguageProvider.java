package com.ametrin.structures.data.provider;

import com.ametrin.structures.ASConfig;
import com.ametrin.structures.client.ASClientConfig;
import com.ametrin.structures.client.FixtureScreen;
import com.ametrin.structures.client.FixtureTooltip;
import com.ametrin.structures.client.TemplateLinkScreen;
import com.ametrin.structures.client.compat.SpreadWaypointsClient;
import com.ametrin.structures.debug.*;
import com.ametrin.structures.foam.FoamPresets;
import com.ametrin.structures.foam.FoamSpread;
import com.ametrin.structures.foam.FoamSpreadBehavior;
import com.ametrin.structures.foam.FoamSpreadRestriction;
import com.ametrin.structures.link.LinkStatus;
import com.ametrin.structures.link.TemplateLinkBlockEntity;
import com.ametrin.structures.link.TemplateLinkItem;
import com.ametrin.structures.registry.ASBlocks;
import com.ametrin.structures.registry.ASFoamSpreadBehaviors;
import com.ametrin.structures.registry.ASFoamSpreadRestrictions;
import net.minecraft.data.PackOutput;
import net.neoforged.neoforge.common.data.LanguageProvider;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

public class ASLanguageProvider extends LanguageProvider {
    public ASLanguageProvider(PackOutput output) {
        super(output, "en_us");
    }

    @Override
    protected void addTranslations() {
        blocksAndItems();
        foam();
        fixtureScreen();
        add(ASClientConfig.STRUCTURE_BLOCK_NAME_TAGS_KEY, "Structure Block Name Tags");
        add(ASClientConfig.STRUCTURE_BLOCK_NAME_TAGS_KEY + ".tooltip", "Shows a structure block's template name above it.");
        add(ASClientConfig.JIGSAW_NAME_TAGS_KEY, "Jigsaw Name Tags");
        add(ASClientConfig.JIGSAW_NAME_TAGS_KEY + ".tooltip", "Shows a jigsaw's pool above it.");
        add(ASClientConfig.VANILLA_SCREEN_COMPLETIONS_KEY, "Vanilla Screen Completions");
        add(ASClientConfig.VANILLA_SCREEN_COMPLETIONS_KEY + ".tooltip", "Suggests completions in the screens of structure blocks and jigsaws. Turn this off if another mod does too.");
        add(ASConfig.WATCH_TEMPLATES_KEY, "Watch Templates");
        add(ASConfig.WATCH_TEMPLATES_KEY + ".tooltip", "Checks template links when a template in the project's resources changes, for example after a git pull. Only does something in a development environment.");
        add(ASConfig.CHECK_LINKS_ON_CHUNK_SAVE_KEY, "Check Links on Chunk Save");
        add(ASConfig.CHECK_LINKS_ON_CHUNK_SAVE_KEY + ".tooltip", "Checks a template link when a chunk of its build is saved, which happens shortly after a block changes. Turn this off if big builds cause lag while you edit them.");
        add(ASConfig.TEMPLATE_BACKUPS_KEY, "Template Backups");
        add(ASConfig.TEMPLATE_BACKUPS_KEY + ".tooltip", "How many replaced versions of each template to keep in the world when template links push, pull or save. 0 turns backups off, so replaced versions are lost.");
        reports();
        lootStats();
        pieces();
        spread();
        check();
        structureBlocks();
        templateLink();
    }

    private void blocksAndItems() {
        addBlock(ASBlocks.FOAM, "Foam");
        addBlock(ASBlocks.FOAM_SPREADER, "Foam Spreader");
        addBlock(ASBlocks.FIXTURE, "Fixture");
        addBlock(ASBlocks.TEMPLATE_LINK, "Template Link");
        // `indoor_orthogonal` → `Indoor Orthogonal Foam`
        for (var preset : FoamPresets.ALL) {
            var words = Arrays.stream(preset.name().split("_")).map(word -> word.substring(0, 1).toUpperCase(Locale.ROOT) + word.substring(1));
            add(preset.translationKey(), words.collect(Collectors.joining(" ")) + " Foam");
        }
    }

    private void foam() {
        add(FoamSpread.Keys.FILL, "Hold %s while placing to fill the space:");
        add(FoamSpread.Keys.UNBOUNDED, "Never stops, only walls contain it");
        add(FoamSpreadBehavior.descriptionKey(ASFoamSpreadBehaviors.FACES.getId()), "Spreads to the six adjacent blocks");
        add(FoamSpreadBehavior.descriptionKey(ASFoamSpreadBehaviors.EDGES.getId()), "Spreads diagonally across block edges");
        add(FoamSpreadBehavior.descriptionKey(ASFoamSpreadBehaviors.FACES_AND_EDGES.getId()), "Spreads to adjacent blocks and across block edges");
        add(FoamSpreadBehavior.descriptionKey(ASFoamSpreadBehaviors.PLANAR.getId()), "Spreads flat, across the plane you are looking at");
        add(FoamSpreadRestriction.descriptionKey(ASFoamSpreadRestrictions.MAX_DISTANCE.getId()), "Stops %s blocks from where it was placed");
        add(FoamSpreadRestriction.descriptionKey(ASFoamSpreadRestrictions.REQUIRES_SHELTER.getId()), "Only spreads under a roof");
        add(FoamSpreadRestriction.descriptionKey(ASFoamSpreadRestrictions.STACK_COUNT_DISTANCE.getId()), "Reaches as many blocks as the stack has items");
    }

    private void fixtureScreen() {
        add(FixtureTooltip.Keys.HOLD_SHIFT, "%s alternatives, hold Shift to list them");
        add(FixtureTooltip.Keys.CHANCE, ", runs %s of the time");

        add(FixtureScreen.Keys.FIXTURE, "Fixture");
        add(FixtureScreen.Keys.PAGE_FIXTURES, "Fixtures");
        add(FixtureScreen.Keys.PAGE_SETTINGS, "Settings");
        add(FixtureScreen.Keys.ALTERNATIVES, "Alternative %s of %s");
        add(FixtureScreen.Keys.PREVIOUS, "Previous alternative");
        add(FixtureScreen.Keys.NEXT, "Next alternative");
        add(FixtureScreen.Keys.ADD, "Add a copy of this alternative");
        add(FixtureScreen.Keys.REMOVE, "Remove this alternative");
        add(FixtureScreen.Keys.TYPE, "Type");
        add(FixtureScreen.Keys.WEIGHT, "Weight");
        add(FixtureScreen.Keys.GENERATION_CHANCE, "Generation chance");
        add(FixtureScreen.Keys.GENERATION_CHANCE_TOOLTIP, "The chance, from 0 to 1, that this alternative runs once it's drawn. Blank for always.");
        add(FixtureScreen.Keys.CONDITIONS, "Conditions");
        add(FixtureScreen.Keys.CONDITIONS_TOOLTIP, "Conditions as SNBT that must all pass where the fixture acts, or this alternative isn't drawn. Takes biomes, dimensions, heights and NeoForge conditions like neoforge:mod_loaded. Blank for always.");
        add(FixtureScreen.Keys.PARAMETERS, "Parameters");
        add(FixtureScreen.Keys.REQUIRED, "Required");
        add(FixtureScreen.Keys.NONE, "None");
        add(FixtureScreen.Keys.CUSTOM_NAME, "Name");
        add(FixtureScreen.Keys.OFFSET, "Offset");
        add(FixtureScreen.Keys.OFFSET_TOOLTIP, "Where the fixture acts, from the bottom center of the marker, along the template's axes. At most %s blocks along each axis.");
        add(FixtureScreen.Keys.BECOMES, "Becomes");
        add(FixtureScreen.Keys.BECOMES_HINT, "air, or water if waterlogged");
        add(FixtureScreen.Keys.USE_GRAVITY, "Snap to ground");
        add(FixtureScreen.Keys.MARK_POST_PROCESSING, "Mark for post-processing");
        add(FixtureScreen.Keys.GENERATE, "Generate now");
        add(FixtureScreen.Keys.GENERATE_TOOLTIP, "Saves, then runs this marker in place. The marker goes back into your inventory first.");
    }

    private void reports() {
        add(ChatReport.Keys.LINE, " %s × %s (%s%%)");
        add(ChatReport.Keys.MORE, " [+%s more]");
        add(ChatReport.Keys.GONE, "That report is no longer kept, run the command again");
        add(ChatReport.Keys.COPY, "[copy]");
        add(ChatReport.Keys.COPY_HOVER, "Copy as tab-separated values, e.g. for a spreadsheet");
    }

    private void lootStats() {
        add(LootStatsCommand.Keys.SUMMARY, "%s opened %s times with luck %s, %s%% empty");
        add(LootStatsCommand.Keys.RANGE_CHEST, "%s to %s per chest");
        add(LootStatsCommand.Keys.RANGE_STRUCTURE, "%s to %s per structure");
        add(LootStatsCommand.Keys.RANGE_TEMPLATE, "%s to %s per template");
        add(LootStatsCommand.Keys.TEMPLATE_SUMMARY, "%s placed %s times with luck %s, %s%% without loot");
        add(LootStatsCommand.Keys.UNKNOWN_TEMPLATE, "Template %s doesn't exist");
        add(LootStatsCommand.Keys.FAILED, "The loot stats report failed: %s");
        add(LootStatsCommand.Keys.STRUCTURE_STARTED, "Looking for %s layouts of %s within %s chunks…");
        add(LootStatsCommand.Keys.NO_LAYOUTS, "%s doesn't generate within %s chunks");
        add(LootStatsCommand.Keys.STRUCTURE_SUMMARY, "%s: %s layouts within %s chunks with luck %s, %s%% without loot");
        add(LootStatsCommand.Keys.STRUCTURE_MIX, " Layouts per structure: %s");
        add(LootStatsCommand.Keys.SOURCES, " %s loot sources, hover to list them");
        add(LootStatsCommand.Keys.CODE_PIECES, " Not counted: %s pieces per %s that place their contents in code");
        add(LootStatsCommand.Keys.DATA_MARKERS, " Not counted: %s data markers per %s, which the pieces turn into containers or entities in code");
    }

    private void pieces() {
        add(PiecesCommand.Keys.STARTED, "Laying out %2$s at %1$s random seeds…");
        add(PiecesCommand.Keys.FAILED, "The pieces report failed: %s");
        add(PiecesCommand.Keys.NONE, "%s laid out no pieces in %s tries");
        add(PiecesCommand.Keys.SUMMARY, "%s: %s layouts at random seeds, %s%% laid out no pieces");
        add(PiecesCommand.Keys.COUNT, " %s pieces per layout, %s to %s");
        add(PiecesCommand.Keys.SIZE, " %s × %s × %s blocks on average, up to %s × %s × %s");
        add(PiecesCommand.Keys.OPEN_JIGSAWS, " %s open jigsaws per layout");
        add(PiecesCommand.Keys.RANGE, "%s to %s per layout");
        add(PiecesCommand.Keys.DEPTH, "%s to %s jigsaws deep, %s on average");

        add(GalleryCommand.Keys.STARTED, "Laying out %2$s at %1$s random seeds…");
        add(GalleryCommand.Keys.FAILED, "The gallery failed: %s");
        add(GalleryCommand.Keys.PLACED, "Placed %s layouts of %s in rows of %s");
    }

    private void spread() {
        add(SpreadCommand.Keys.STARTED, "Checking where %s would generate within %s chunks…");
        add(SpreadCommand.Keys.FAILED, "The spread report failed: %s");
        add(SpreadCommand.Keys.ALL, "structures");
        add(SpreadCommand.Keys.NAMESPACE, "%s structures");
        add(SpreadCommand.Keys.NONE_IN_DIMENSION, "This dimension has no structure sets with %s");
        add(SpreadCommand.Keys.NO_SET, "%s is in no structure set of this dimension, so it never generates here");
        add(SpreadCommand.Keys.SET_UNUSED, "%s isn't a structure set of this dimension, so it never generates here");
        add(SpreadCommand.Keys.INVALID_PLACEMENT, "Not a valid placement: %s");
        add(SpreadCommand.Keys.RINGS_PLACEMENT, "Concentric rings are worked out when the world loads, so only a set's own can be reported");
        add(SpreadCommand.Keys.PLACEMENT, "Placement %s");
        add(SpreadCommand.Keys.WITH_PLACEMENT, "%s with placement %s");
        add(SpreadCommand.Keys.PLACEMENT_STARTED, "Checking which chunks %s picks within %s chunks…");
        add(SpreadCommand.Keys.CANDIDATES, "%s picks %s chunks within %s chunks");
        add(SpreadCommand.Keys.SUMMARY, "%s within %s chunks: %s candidate chunks, %s generate (%s%%)");
        add(SpreadCommand.Keys.LIMITED, " Stopped after the nearest %s");
        add(SpreadCommand.Keys.GENERATED, " %s: %s");
        add(SpreadCommand.Keys.SETS_SUMMARY, "%s within %s chunks: %s generate, from %s structure sets");
        add(SpreadCommand.Keys.SET, " %s: %s of %s candidate chunks generate");
        add(SpreadCommand.Keys.SET_STRUCTURES, "  %s");
        add(SpreadCommand.Keys.SET_STRUCTURE, "%s × %s");
        add(SpreadCommand.Keys.SETS_WITHOUT_CANDIDATES, " %s more sets have no candidate chunks here");
        add(SpreadCommand.Keys.REJECTED, "  %s × %s");
        add(SpreadCommand.Keys.HEIGHTS, "  Start height: average %s, lowest %s, highest %s");
        add(SpreadCommand.Keys.HEIGHT_AT, "%s at %s");
        add(SpreadCommand.Keys.SPACING, " Distance to the nearest other: average %s, closest %s blocks");
        add(SpreadCommand.Keys.NEAREST, " Nearest: %s blocks away at %s");
        add(SpreadCommand.Keys.VISIT_HINT, " [Visit them, nearest first]");
        add(SpreadCommand.Keys.OUTSIDE_BIOME_HIDDEN, " %s rejected spots outside the structure's biomes aren't waypoints, add \"all\" to show them");
        add(SpreadCommand.Keys.WAYPOINTS_LIMITED, " Waypoints show the nearest %s of each kind");
        add(SpreadCommand.Keys.CLEARED, "Removed the spread waypoints");
        add(SpreadCommand.Keys.TIMING, "  Time: %s over %s tries, %s per try");
        add(SpreadCommand.Keys.TIMING_STEPS, "   %s");
        add(SpreadCommand.Keys.TIMING_STEP, "%s %s (%s%%)");
        add(SpreadCommand.Keys.VISIT_NONE, "Nothing to visit, run /ametrin structures spread and find some spots first");
        add(SpreadCommand.Keys.VISIT_ARRIVED, "%s of %s: %s at %s, %s blocks");
        add(SpreadCommand.Keys.VISIT_ARRIVED_CANDIDATE, "%s of %s: picked chunk at %s");

        reason(StructureSpread.Reason.BIOME, "wrong biome at the start", "biome");
        reason(StructureSpread.Reason.NO_PIECES, "no pieces", "no pieces");
        reason(StructureSpread.Reason.NO_START_HEIGHT, "empty start height range", "start height");
        reason(StructureSpread.Reason.filtered(""), "filter %s", "%s");
        reason(StructureSpread.Reason.takenBy(""), "taken by %s from the same set", "taken by %s");
        reason(StructureSpread.Reason.NO_GENERATION_POINT, "no generation point or wrong biome", "no generation point");
        reason(StructureSpread.Reason.NOT_PICKED_FIRST, "another structure of the set was picked first", "not picked first");

        add(StructureSpread.Step.BIOME_PRECHECK.translationKey(), "biome pre-check");
        add(StructureSpread.Step.PIECES.translationKey(), "pieces");
        add(StructureSpread.Step.START_HEIGHT.translationKey(), "start height");
        add(StructureSpread.Step.filter("").translationKey(), "filter %s");
    }

    /// @param waypoint the shorter label of a rejected spot's waypoint
    private void reason(StructureSpread.Reason reason, String report, String waypoint) {
        add(reason.translationKey(), report);
        add(SpreadWaypointsClient.rejectedKey(reason.key()), waypoint);
    }

    private void check() {
        add(CheckCommand.Keys.STARTED, "Checking %s structures…");
        add(CheckCommand.Keys.NONE, "There are no structures in the namespace %s");
        add(CheckCommand.Keys.FAILED, "The structure check failed: %s");
        add(CheckCommand.Keys.CLEAN, "Checked %s structures and %s templates: no problems found");
        add(CheckCommand.Keys.SUMMARY, "Checked %s structures and %s templates: %s problems");
        add(CheckCommand.Keys.SKIPPED, " Skipped %s structures of types it can't look into: %s");
        add(CheckCommand.Keys.PROBLEM, " %s: %s");
        add(CheckCommand.Keys.MORE, " …and %s more, all listed in the log");

        add(StructureCheck.Problem.Subject.STRUCTURE.translationKey(), "Structure %s");
        add(StructureCheck.Problem.Subject.TEMPLATE.translationKey(), "Template %s");
        add(StructureCheck.Problem.Subject.FIXTURE_PRESET.translationKey(), "Fixture preset %s");
        add(StructureCheck.Keys.AT, "at %s");
        add(StructureCheck.Keys.ALTERNATIVE, "alternative %s");
        add(StructureCheck.Keys.MISSING_TEMPLATE, "template %s doesn't exist");
        add(StructureCheck.Keys.MISSING_POOL, "jigsaw %s in %s names pool %s, which doesn't exist");
        add(StructureCheck.Keys.EMPTY_POOL, "jigsaw %s in %s names pool %s, which is empty");
        add(StructureCheck.Keys.EMPTY_FALLBACK, "pool %s falls back to %s, which is empty");
        add(StructureCheck.Keys.UNMATCHED_JIGSAW, "jigsaw %s in %s targets %s, but no jigsaw in pool %s or its fallback has that name");
        add(StructureCheck.Keys.MISFACING_JIGSAW, "jigsaw %s in %s targets %s, but every jigsaw of that name in pool %s faces the wrong way");
        add(StructureCheck.Keys.START_JIGSAW, "no template in the start pool %s has a jigsaw named %s");
        add(StructureCheck.Keys.IGNORED_CONDITIONS, "pool %s has a conditional element for %s, vanilla jigsaw structures will ignore these conditions");
        add(StructureCheck.Keys.MISSING_LOOT_TABLE, "container %s names loot table %s, which doesn't exist");
        add(StructureCheck.Keys.UNREADABLE_FIXTURE, "fixture %s doesn't read: %s");
        add(StructureCheck.Keys.MISSING_REFERENCE, "fixture %s names %s %s, which doesn't exist");
        add(StructureCheck.Keys.EMPTY_FIXTURE, "fixture %s has only empty alternatives");
        add(StructureCheck.Keys.FIXTURE_OFFSET, "fixture %s is offset %s, more than %s blocks along an axis, so it acts at the marker");
    }

    private void structureBlocks() {
        add(SaveStructuresCommand.Keys.SAVED, "Saved %s structures within %s blocks");
        add(SaveStructuresCommand.Keys.FAILED, "Could not save: %s");
        add(ExportTemplatesCommand.Keys.EXPORTED, "Exported %s new and %s changed templates to the resources, %s were unchanged");
        add(ExportTemplatesCommand.Keys.NONE, "This world has no saved templates to export");
        add(ExportTemplatesCommand.Keys.SKIPPED, "Skipped namespaces the resources have no data folder for: %s");
        add(ExportTemplatesCommand.Keys.FAILED, "Could not export the templates: %s");
    }

    private void templateLink() {
        add(TemplateLinkItem.Keys.CONVERTED, "Linked %s");
        add(TemplateLinkItem.Keys.NOT_SAVING, "Only structure blocks in save mode can be linked");
        add(TemplateLinkItem.Keys.UNNAMED, "This structure block has no structure name");
        add(TemplateLinkItem.Keys.ROTATED, "Structure blocks with a rotation or mirror can't be linked");
        add(TemplateLinkItem.Keys.NO_BOX, "This structure block has no size");

        add(TemplateLinkBlockEntity.Keys.NO_PROJECT, "Compared with the installed mods and data packs. Pushing needs a development environment.");
        add(TemplateLinkBlockEntity.Keys.NO_FOLDERS, "Compared with the resources the game loaded. To push, set the system property %s to resource folders that exist.");
        add(TemplateLinkBlockEntity.Keys.NO_TEMPLATE, "Enter a template name");
        add(TemplateLinkBlockEntity.Keys.INVALID_TEMPLATE, "%s isn't a valid template name");
        add(TemplateLinkBlockEntity.Keys.NO_NAMESPACE, "Compared with the resources the game loaded. To push, the project's resources need a data folder for the namespace %s.");
        add(TemplateLinkBlockEntity.Keys.NO_SIZE, "The resources don't have this template. Enter the size of your build to add it.");
        add(TemplateLinkBlockEntity.Keys.NOT_LOADED, "Not all of the build's chunks are loaded. Move closer.");
        add(TemplateLinkBlockEntity.Keys.FAILED, "Failed: %s");
        add(TemplateLinkBlockEntity.Keys.CHANGED, "Nothing was changed, because the template or its status is different now. Check it again.");
        add(TemplateLinkBlockEntity.Keys.OBSTRUCTED, "%s doesn't fit, %s blocks or entities are in the way, e.g. at %s");
        add(TemplateLinkBlockEntity.Keys.PUSHED, "Pushed %s to the resources");
        add(TemplateLinkBlockEntity.Keys.PULLED, "Pulled %s from the resources");
        add(TemplateLinkBlockEntity.Keys.BACKUP, ". The replaced version is saved as %s");
        add(TemplateLinkBlockEntity.Keys.SAVED, "Saved %s in the world folder at %s");
        add(TemplateLinkBlockEntity.Keys.MOVED, "The world's saved copy is now %s");

        add(TemplateLinkScreen.Keys.TITLE, "Template Link");
        add(TemplateLinkScreen.Keys.TEMPLATE, "Template");
        add(TemplateLinkScreen.Keys.OFFSET, "Offset");
        add(TemplateLinkScreen.Keys.SIZE, "Size");
        add(TemplateLinkScreen.Keys.LINKED, "Linked");
        add(TemplateLinkScreen.Keys.LINKED_TOOLTIP, "While off, the build isn't checked and can't be pushed or pulled. Use this for older versions and experiments.");
        add(TemplateLinkScreen.Keys.INCLUDE_ENTITIES, "Entities");
        add(TemplateLinkScreen.Keys.INCLUDE_ENTITIES_TOOLTIP, "Whether entities are part of the template. Always on when the template in the resources has some.");
        add(TemplateLinkScreen.Keys.UNLINKED, "Not linked");
        add(TemplateLinkScreen.Keys.CHECKING, "Checking…");
        add(TemplateLinkScreen.Keys.DIFFERENCE, "Compared to the resources, %s blocks and %s entities are different");
        add(TemplateLinkScreen.Keys.SIZE_DIFFERS, "The template in the resources has another size");
        add(TemplateLinkScreen.Keys.HIDDEN, "This world has a saved copy of the template, which the game loads instead of the resources");
        add(TemplateLinkScreen.Keys.APPLY, "Apply");
        add(TemplateLinkScreen.Keys.APPLY_TOOLTIP, "Saves the settings and compares again");
        add(TemplateLinkScreen.Keys.PUSH, "Push");
        add(TemplateLinkScreen.Keys.PUSH_TOOLTIP, "Writes your build to the resources");
        add(TemplateLinkScreen.Keys.SAVE_TO_WORLD, "Save to world");
        add(TemplateLinkScreen.Keys.SAVE_TO_WORLD_TOOLTIP, "Saves your build in the world folder, like a structure block. Send the file to someone with the project to add it to the resources.");
        add(TemplateLinkScreen.Keys.USE_MINE, "Use mine");
        add(TemplateLinkScreen.Keys.USE_MINE_TOOLTIP, "Replaces the template in the resources with your build. The replaced version is backed up in this world, unless backups are turned off.");
        add(TemplateLinkScreen.Keys.ADD_AGAIN, "Add again");
        add(TemplateLinkScreen.Keys.ADD_AGAIN_TOOLTIP, "Writes your build to the resources, although someone removed or renamed the template");
        add(TemplateLinkScreen.Keys.PULL, "Pull");
        add(TemplateLinkScreen.Keys.REVERT, "Revert");
        add(TemplateLinkScreen.Keys.USE_THEIRS, "Use theirs");
        add(TemplateLinkScreen.Keys.REPLACE_TOOLTIP, "Replaces your build with the template from the resources. Your build is backed up in this world, unless backups are turned off.");
        add(TemplateLinkScreen.Keys.MOVE_SAVED_COPY, "Move saved copy");
        add(TemplateLinkScreen.Keys.MOVE_SAVED_COPY_TOOLTIP, "Moves the world's saved copy to the backups, so the game loads the template from the resources");
        add(TemplateLinkScreen.Keys.status(LinkStatus.UP_TO_DATE), "Up to date");
        add(TemplateLinkScreen.Keys.status(LinkStatus.EDITED), "Your build has changes that aren't in the resources");
        add(TemplateLinkScreen.Keys.status(LinkStatus.OUTDATED), "The resources have a different version");
        add(TemplateLinkScreen.Keys.status(LinkStatus.CONFLICTED), "Your build and the resources both changed");
        add(TemplateLinkScreen.Keys.status(LinkStatus.NEW), "The resources don't have this template yet");
        add(TemplateLinkScreen.Keys.status(LinkStatus.REMOVED), "The template was removed from the resources");
    }
}
