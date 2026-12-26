package com.trapicheocity.worldgen.city.config;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trapicheocity.worldgen.city.asset.Facing;

/** Regla de un slot (chunk 16x16) dentro de la mesa 4x4. kitId vacío = sin edificio. */
public record MesaSlotPlan(String kitId, Facing facing, int minFloors, int maxFloors, String variant) {
    public static final Codec<MesaSlotPlan> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.STRING.optionalFieldOf("kit", "").forGetter(MesaSlotPlan::kitId),
            Codec.STRING.xmap(s -> Facing.valueOf(s.toUpperCase()), e -> e.name().toLowerCase())
                    .optionalFieldOf("facing", Facing.OUTWARDS).forGetter(MesaSlotPlan::facing),
            Codec.INT.optionalFieldOf("min_floors", 0).forGetter(MesaSlotPlan::minFloors),
            Codec.INT.optionalFieldOf("max_floors", 2).forGetter(MesaSlotPlan::maxFloors),
            Codec.STRING.optionalFieldOf("variant", "").forGetter(MesaSlotPlan::variant)
    ).apply(inst, MesaSlotPlan::new));

    public MesaSlotPlan {
        if (kitId == null) kitId = "";
        if (variant == null) variant = "";
        if (facing == null) facing = Facing.OUTWARDS;
        minFloors = Math.max(0, minFloors);
        maxFloors = Math.max(minFloors, maxFloors);
    }

    /** Sin variante forzada: el resolutor elige al azar entre las variantes compatibles con el slot. */
    public MesaSlotPlan(String kitId, Facing facing, int minFloors, int maxFloors) {
        this(kitId, facing, minFloors, maxFloors, "");
    }

    public static MesaSlotPlan empty() {
        return new MesaSlotPlan("", Facing.OUTWARDS, 0, 2, "");
    }

    public boolean isEmpty() {
        return kitId == null || kitId.isBlank();
    }
}
