package com.trapicheocity.worldgen.city.config;

import com.mojang.serialization.Codec;
import com.trapicheocity.worldgen.city.asset.Facing;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.List;

public record MesaPlan(List<MesaSlotPlan> slots) {
    /** 4x4 mesa interior chunks (row=z slot 0..3, col=x slot 0..3), index = z*4 + x. */
    public static final int SIZE = 4;
    public static final int SLOT_COUNT = SIZE * SIZE;
    /** Familias (paletas) de edificio, repartidas por el anillo para que dos vecinos no se parezcan. */
    private static final String[] FAMILIES = {"ladrillo", "arena", "blanco", "gris"};

    public static final Codec<MesaPlan> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            MesaSlotPlan.CODEC.listOf().optionalFieldOf("slots", defaultSlots()).forGetter(MesaPlan::slots)
    ).apply(inst, MesaPlan::new));

    public MesaPlan {
        slots = normalize(slots);
    }

    /** Posición 0..11 de un slot del borde recorriendo el anillo en sentido horario desde la esquina noroeste. */
    private static int ringIndex(int sx, int sz) {
        int last = SIZE - 1;
        if (sz == 0) return sx;
        if (sx == last) return last + sz;
        if (sz == last) return 2 * last + (last - sx);
        return 3 * last + (last - sz);
    }

    public static MesaPlan defaults() {
        return new MesaPlan(defaultSlots());
    }

    public static List<MesaSlotPlan> defaultSlots() {
        List<MesaSlotPlan> out = new ArrayList<>(SLOT_COUNT);
        for (int i = 0; i < SLOT_COUNT; i++) {
            int sx = i % SIZE;
            int sz = i / SIZE;
            boolean border = sx == 0 || sz == 0 || sx == SIZE - 1 || sz == SIZE - 1;
            if (!border) {
                // los cuatro chunks interiores son el patio: solo base, un cuarto de patio cada uno
                String quarter = (sz == 1 ? "n" : "s") + (sx == 1 ? "w" : "e");
                out.add(new MesaSlotPlan("patio_" + quarter, Facing.INWARDS, 0, 0));
            } else {
                // los doce chunks del borde son edificios con la fachada hacia fuera; cuatro llevan un pasaje escondido al patio
                // (no en las esquinas) uno una armería y dos tiendas de ultramarinos
                String variant = "";
                if ((sx == 1 && sz == 0) || (sx == 2 && sz == SIZE - 1) || (sx == 0 && sz == 2) || (sx == SIZE - 1 && sz == 1)) {
                    variant = "pasaje";
                }
                if (sx == 2 && sz == 0) {
                    variant = "armeria";
                }
                // dos portales con tiendas de ultramarinos (tenderos de Trapicheo: colmado + herbolario, curiosidades + chuches)
                if (sx == 1 && sz == SIZE - 1) {
                    variant = "tienda_colmado";
                }
                if (sx == 0 && sz == 1) {
                    variant = "tienda_curiosidades";
                }
                out.add(new MesaSlotPlan(FAMILIES[ringIndex(sx, sz) % FAMILIES.length], Facing.OUTWARDS, 1, 3, variant));
            }
        }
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
