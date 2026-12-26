package com.trapicheocity.worldgen.city.building;

import net.minecraft.core.Vec3i;
import net.minecraft.resources.Identifier;

/** Supplies template sizes without coupling shared placement math to client or server template managers. */
@FunctionalInterface
public interface TemplateSizeLookup {
    /** Returns the template size, or {@code null} when the template is unavailable. */
    Vec3i size(Identifier templateId);
}
