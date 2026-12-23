package com.ametrin.structures.util;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public final class TemplateVersion {
    // What the game assumes for templates without a data version, see TemplateSource.
    private static final int UNVERSIONED = 500;

    private TemplateVersion() {}

    /// The data version a structure template was saved in.
    public static int of(CompoundTag template) {
        return NbtUtils.getDataVersion(template, UNVERSIONED);
    }
}
