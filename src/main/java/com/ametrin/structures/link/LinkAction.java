package com.ametrin.structures.link;

import net.minecraft.util.StringRepresentable;

import java.util.Locale;

public enum LinkAction implements StringRepresentable {
    /// Writes the build to the resources.
    PUSH,
    /// Writes the build to the world's saved templates, for builds that can't be pushed.
    SAVE_TO_WORLD,
    /// Replaces the build with the template from the resources.
    PULL,
    /// Moves the world's saved copy out of the way, see [LinkReport#hidden()].
    MOVE_SAVED_COPY;

    public static final StringRepresentable.EnumCodec<LinkAction> CODEC = StringRepresentable.fromEnum(LinkAction::values);

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
