package com.ametrin.structures;

import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public final class ASConfig {
    public static final String WATCH_TEMPLATES_KEY = "ametrin_structures.configuration.watch_templates";
    public static final String CHECK_LINKS_ON_CHUNK_SAVE_KEY = "ametrin_structures.configuration.check_links_on_chunk_save";

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue WATCH_TEMPLATES = BUILDER
            .comment("Check template links when a template in the project's resources changes, for example after a git pull. Only does something in a development environment.")
            .translation(WATCH_TEMPLATES_KEY)
            .worldRestart()
            .define("watch_templates", false);

    public static final ModConfigSpec.BooleanValue CHECK_LINKS_ON_CHUNK_SAVE = BUILDER
            .comment("Check a template link when a chunk of its build is saved, which happens shortly after a block changes. Turn off if big builds cause lag while you edit them.")
            .translation(CHECK_LINKS_ON_CHUNK_SAVE_KEY)
            .define("check_links_on_chunk_save", true);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private ASConfig() {}
}
