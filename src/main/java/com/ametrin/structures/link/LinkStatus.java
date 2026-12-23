package com.ametrin.structures.link;

import net.minecraft.util.StringRepresentable;
import org.jspecify.annotations.Nullable;

import java.util.Locale;

/// How a build in the world relates to the template in the project's resources.
public enum LinkStatus implements StringRepresentable {
    UP_TO_DATE(null),
    /// Only the build changed since the base.
    EDITED(0xFF3C6EFF),
    /// Only the resources changed since the base.
    OUTDATED(0xFFFFD21E),
    /// Both changed since the base, or the base is unknown.
    CONFLICTED(0xFFFF2020),
    /// The resources never had the template.
    NEW(0xFF3C6EFF),
    /// The resources no longer have the template.
    REMOVED(0xFFFF2020);

    public static final StringRepresentable.EnumCodec<LinkStatus> CODEC = StringRepresentable.fromEnum(LinkStatus::values);

    private final @Nullable Integer color;

    LinkStatus(@Nullable Integer color) {
        this.color = color;
    }

    /// The beam's color, or null for none.
    public @Nullable Integer color() {
        return color;
    }

    /// @param base       what the build and the resources last agreed on, null when they never did
    /// @param resource   null when the resources don't have the template
    /// @param difference between the build and the resource
    static LinkStatus of(@Nullable TemplateContent base, TemplateContent build, @Nullable TemplateContent resource, TemplateDifference difference) {
        if (resource == null) {
            return base == null ? NEW : REMOVED;
        }
        if (difference.isEmpty()) {
            return UP_TO_DATE;
        }
        if (base == null) {
            return CONFLICTED;
        }
        if (resource.matches(base)) {
            return EDITED;
        }
        return build.matches(base) ? OUTDATED : CONFLICTED;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
