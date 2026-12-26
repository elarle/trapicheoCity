package com.trapicheocity.worldgen.city.config;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.List;

public record MesaPlan(List<MesaSlotPlan> slots) {
    /** 4x4 mesa interior chunks (row=z slot 0..3, col=x slot 0..3), index = z*4 + x. */
    public static final int SIZE = 4;
    public static final int SLOT_COUNT = SIZE * SIZE;

    public static final Codec<MesaPlan> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            MesaSlotPlan.CODEC.listOf().optionalFieldOf("slots", defaultSlots()).forGetter(MesaPlan::slots)
    ).apply(inst, MesaPlan::new));

    public MesaPlan {
        slots = normalize(slots);
    }

    public static MesaPlan defaults() {
        return new MesaPlan(defaultSlots());
    }

    public static List<MesaSlotPlan> defaultSlots() {
        List<MesaSlotPlan> out = new ArrayList<>(SLOT_COUNT);
        for (int i = 0; i < SLOT_COUNT; i++) out.add(MesaSlotPlan.empty());
        return out;
    }

    private static List<MesaSlotPlan> normalize(List<MesaSlotPlan> in) {
        List<MesaSlotPlan> out = new ArrayList<>(SLOT_COUNT);
        for (int i = 0; i < SLOT_COUNT; i++) {
            out.add(in != null && i < in.size() && in.get(i) != null ? in.get(i) : MesaSlotPlan.empty());
        }
        return List.copyOf(out);
    }

    public MesaSlotPlan slot(int slotX, int slotZ) {
        if (slotX < 0 || slotX >= SIZE || slotZ < 0 || slotZ >= SIZE) return MesaSlotPlan.empty();
        return slots.get(slotZ * SIZE + slotX);
    }

    public MesaPlan withSlot(int slotX, int slotZ, MesaSlotPlan plan) {
        List<MesaSlotPlan> next = new ArrayList<>(slots);
        if (slotX >= 0 && slotX < SIZE && slotZ >= 0 && slotZ < SIZE) {
            next.set(slotZ * SIZE + slotX, plan == null ? MesaSlotPlan.empty() : plan);
        }
        return new MesaPlan(next);
    }
}
