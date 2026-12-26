package com.trapicheocity.client.editor;

import com.trapicheocity.network.CityPayloads;
import com.trapicheocity.network.SaveMesaPlanPayload;
import com.trapicheocity.worldgen.city.asset.Facing;
import com.trapicheocity.worldgen.city.config.BuildingKitDef;
import com.trapicheocity.worldgen.city.config.CityEditorConfig;
import com.trapicheocity.worldgen.city.config.MesaPlan;
import com.trapicheocity.worldgen.city.config.MesaSlotPlan;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * UI simple: grid 4x4 de la mesa (izq) + panel de regla del slot seleccionado (der).
 * Sin "ON/OFF" confuso: un slot vacío = sin edificio; elegir un kit = hay edificio.
 */
public class MesaBuilderScreen extends Screen {
    private static final int PANEL_BG = 0xD0101018;
    private static final int PANEL_BORDER = 0xFF3A3A4A;
    private static final int COLOR_TEXT = 0xFFE8E8F0;
    private static final int COLOR_MUTED = 0xFFAAAAAA;
    private static final int COLOR_OK = 0xFF9CFF9C;
    private static final int COLOR_WARN = 0xFFFFDD66;

    private final int mesaStartChunkX;
    private final int mesaStartChunkZ;
    private final int clickedChunkX;
    private final int clickedChunkZ;
    private final List<BuildingKitDef> kits;
    private MesaPlan plan;
    private int selectedSlotX;
    private int selectedSlotZ;
    private boolean dirty = false;
    private String status = "Elige una casilla y define el edificio de ese chunk.";

    private final List<Button> slotButtons = new ArrayList<>();
    private Button kitPrev;
    private Button kitNext;
    private Button clearButton;
    private Button facingButton;
    private EditBox minFloorsBox;
    private EditBox maxFloorsBox;

    public MesaBuilderScreen(int mesaStartChunkX, int mesaStartChunkZ, int clickedChunkX, int clickedChunkZ, CityEditorConfig config) {
        super(Component.literal("Mesa Builder"));
        this.mesaStartChunkX = mesaStartChunkX;
        this.mesaStartChunkZ = mesaStartChunkZ;
        this.clickedChunkX = clickedChunkX;
        this.clickedChunkZ = clickedChunkZ;
        this.kits = new ArrayList<>(config.buildingKits());
        this.plan = config.mesaPlan() == null ? MesaPlan.defaults() : config.mesaPlan();
        this.selectedSlotX = clamp(clickedChunkX - mesaStartChunkX, 0, MesaPlan.SIZE - 1);
        this.selectedSlotZ = clamp(clickedChunkZ - mesaStartChunkZ, 0, MesaPlan.SIZE - 1);
    }

    @Override
    protected void init() {
        super.init();
        clearWidgets();
        slotButtons.clear();
        Layout l = layout();

        int cell = l.cell;
        for (int z = 0; z < MesaPlan.SIZE; z++) {
            for (int x = 0; x < MesaPlan.SIZE; x++) {
                final int sx = x;
                final int sz = z;
                Button b = Button.builder(Component.literal(""), btn -> selectSlot(sx, sz))
                        .bounds(l.gridLeft + x * (cell + l.gap), l.gridTop + z * (cell + l.gap), cell, cell)
                        .build();
                slotButtons.add(addRenderableWidget(b));
            }
        }

        kitPrev = addRenderableWidget(Button.builder(Component.literal("<"), b -> cycleKit(-1))
                .bounds(l.rightX, l.formY, 20, 20).build());
        kitNext = addRenderableWidget(Button.builder(Component.literal(">"), b -> cycleKit(1))
                .bounds(l.rightX + l.rightW - 20, l.formY, 20, 20).build());
        clearButton = addRenderableWidget(Button.builder(Component.literal("Quitar edificio"), b -> clearSlot())
                .bounds(l.rightX, l.formY + 28, l.rightW, 20).build());
        facingButton = addRenderableWidget(Button.builder(Component.literal(""), b -> cycleFacing())
                .bounds(l.rightX, l.formY + 76, l.rightW, 20).build());

        minFloorsBox = new EditBox(this.font, l.rightX, l.formY + 124, 58, 20, Component.literal("min"));
        minFloorsBox.setMaxLength(2);
        minFloorsBox.setResponder(v -> onFloorsChanged());
        addRenderableWidget(minFloorsBox);
        maxFloorsBox = new EditBox(this.font, l.rightX + 70, l.formY + 124, 58, 20, Component.literal("max"));
        maxFloorsBox.setMaxLength(2);
        maxFloorsBox.setResponder(v -> onFloorsChanged());
        addRenderableWidget(maxFloorsBox);

        addRenderableWidget(Button.builder(Component.literal("Guardar"), b -> save())
                .bounds(l.left + l.panelW - 182, l.top + l.panelH - 28, 84, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Cerrar"), b -> onClose())
                .bounds(l.left + l.panelW - 92, l.top + l.panelH - 28, 84, 20).build());

        syncWidgets();
    }

    private void selectSlot(int x, int z) {
        selectedSlotX = x;
        selectedSlotZ = z;
        status = "Editando chunk de mesa [" + x + ", " + z + "].";
        syncWidgets();
    }

    private void cycleKit(int delta) {
        if (kits.isEmpty()) {
            status = "No hay kits en data/trapicheocity/structure/city/pisos.";
            return;
        }
        MesaSlotPlan current = plan.slot(selectedSlotX, selectedSlotZ);
        int idx = kitIndexOf(current.kitId());
        int next = idx < 0 ? (delta > 0 ? 0 : kits.size() - 1) : Math.floorMod(idx + delta, kits.size());
        BuildingKitDef kit = kits.get(next);
        plan = plan.withSlot(selectedSlotX, selectedSlotZ,
                new MesaSlotPlan(kit.id(), current.facing(), current.minFloors(), current.maxFloors()));
        dirty = true;
        status = "Edificio: " + kit.id();
        syncWidgets();
    }

    private void clearSlot() {
        plan = plan.withSlot(selectedSlotX, selectedSlotZ, MesaSlotPlan.empty());
        dirty = true;
        status = "Slot vacío (no se generará edificio).";
        syncWidgets();
    }

    private void cycleFacing() {
        MesaSlotPlan current = plan.slot(selectedSlotX, selectedSlotZ);
        if (current.isEmpty()) {
            status = "Primero elige un edificio para este slot.";
            return;
        }
        Facing[] values = new Facing[]{Facing.OUTWARDS, Facing.INWARDS, Facing.FORWARD, Facing.BACKWARD, Facing.LEFT, Facing.RIGHT};
        int idx = 0;
        for (int i = 0; i < values.length; i++) if (values[i] == current.facing()) idx = i;
        Facing next = values[(idx + 1) % values.length];
        plan = plan.withSlot(selectedSlotX, selectedSlotZ, new MesaSlotPlan(current.kitId(), next, current.minFloors(), current.maxFloors()));
        dirty = true;
        syncWidgets();
    }

    private void onFloorsChanged() {
        if (minFloorsBox == null || maxFloorsBox == null) return;
        if (!minFloorsBox.isFocused() && !maxFloorsBox.isFocused()) return;
        MesaSlotPlan current = plan.slot(selectedSlotX, selectedSlotZ);
        if (current.isEmpty()) return;
        int min = parseInt(minFloorsBox.getValue(), current.minFloors(), 0, 64);
        int max = parseInt(maxFloorsBox.getValue(), current.maxFloors(), 0, 64);
        if (max < min) max = min;
        plan = plan.withSlot(selectedSlotX, selectedSlotZ, new MesaSlotPlan(current.kitId(), current.facing(), min, max));
        dirty = true;
    }

    private void save() {
        // normaliza valores de pisos si el usuario escribió algo raro
        MesaSlotPlan current = plan.slot(selectedSlotX, selectedSlotZ);
        if (!current.isEmpty()) {
            int min = parseInt(minFloorsBox.getValue(), current.minFloors(), 0, 64);
            int max = parseInt(maxFloorsBox.getValue(), current.maxFloors(), 0, 64);
            if (max < min) max = min;
            plan = plan.withSlot(selectedSlotX, selectedSlotZ, new MesaSlotPlan(current.kitId(), current.facing(), min, max));
        }
        ClientPlayNetworking.send(new SaveMesaPlanPayload(CityPayloads.mesaPlanToJson(plan)));
        dirty = false;
        status = "Guardado. Se aplicará a las mesetas (misma plantilla).";
        syncWidgets();
    }

    public void applyConfig(CityEditorConfig config) {
        kits.clear();
        kits.addAll(config.buildingKits());
        if (!dirty) {
            plan = config.mesaPlan() == null ? MesaPlan.defaults() : config.mesaPlan();
        }
        syncWidgets();
    }

    private void syncWidgets() {
        for (int z = 0; z < MesaPlan.SIZE; z++) {
            for (int x = 0; x < MesaPlan.SIZE; x++) {
                int idx = z * MesaPlan.SIZE + x;
                if (idx >= slotButtons.size()) continue;
                MesaSlotPlan slot = plan.slot(x, z);
                boolean selected = x == selectedSlotX && z == selectedSlotZ;
                String label = slot.isEmpty() ? "[ ]" : "[B]";
                if (selected) label = slot.isEmpty() ? "[x]" : "[B]";
                slotButtons.get(idx).setMessage(Component.literal(label));
            }
        }
        MesaSlotPlan current = plan.slot(selectedSlotX, selectedSlotZ);
        boolean hasKit = !current.isEmpty();
        if (clearButton != null) clearButton.active = hasKit;
        if (facingButton != null) {
            facingButton.active = hasKit;
            facingButton.setMessage(Component.literal("Orientación: " + (hasKit ? current.facing().name() : "-")));
        }
        if (minFloorsBox != null) {
            String v = hasKit ? String.valueOf(current.minFloors()) : "";
            if (!minFloorsBox.isFocused() && !minFloorsBox.getValue().equals(v)) minFloorsBox.setValue(v);
            minFloorsBox.setEditable(hasKit);
        }
        if (maxFloorsBox != null) {
            String v = hasKit ? String.valueOf(current.maxFloors()) : "";
            if (!maxFloorsBox.isFocused() && !maxFloorsBox.getValue().equals(v)) maxFloorsBox.setValue(v);
            maxFloorsBox.setEditable(hasKit);
        }
        if (kitPrev != null) kitPrev.active = !kits.isEmpty();
        if (kitNext != null) kitNext.active = !kits.isEmpty();
    }

    private int kitIndexOf(String kitId) {
        for (int i = 0; i < kits.size(); i++) {
            if (kits.get(i).id().equals(kitId)) return i;
        }
        return -1;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        Layout l = layout();
        graphics.fill(l.left, l.top, l.left + l.panelW, l.top + l.panelH, PANEL_BG);
        graphics.outline(l.left, l.top, l.panelW, l.panelH, PANEL_BORDER);
        graphics.centeredText(this.font, this.title, this.width / 2, l.top + 8, 0xFFFFFFFF);

        graphics.text(this.font, "Plantilla de mesa (4x4 chunks):", l.gridLeft, l.top + 24, COLOR_OK);
        graphics.text(this.font, "Click = seleccionar casilla", l.gridLeft, l.top + 36, COLOR_MUTED);

        // panel derecho
        graphics.text(this.font, "Regla del chunk seleccionado", l.rightX, l.top + 24, COLOR_OK);
        graphics.text(this.font, "Casilla: [" + selectedSlotX + ", " + selectedSlotZ + "]  (chunk " + (mesaStartChunkX + selectedSlotX) + "," + (mesaStartChunkZ + selectedSlotZ) + ")", l.rightX, l.top + 36, COLOR_TEXT);

        MesaSlotPlan current = plan.slot(selectedSlotX, selectedSlotZ);
        String kitName = current.isEmpty() ? "(sin edificio)" : current.kitId();
        graphics.text(this.font, "Edificio:", l.rightX, l.formY - 12, COLOR_MUTED);
        drawKitName(graphics, kitName, l.rightX + 24, l.formY + 6, l.rightW - 48);

        graphics.text(this.font, "Orientación:", l.rightX, l.formY + 64, COLOR_MUTED);
        graphics.text(this.font, "Pisos (mín / máx):", l.rightX, l.formY + 112, COLOR_MUTED);
        graphics.text(this.font, "Los 'pisos' son piezas 'medio' apiladas.", l.rightX, l.formY + 150, COLOR_MUTED);
        graphics.text(this.font, "Se aplica igual a todas las mesetas.", l.rightX, l.formY + 162, COLOR_MUTED);

        graphics.text(this.font, clip(status + (dirty ? " (sin guardar)" : ""), l.panelW - 24), l.left + 12, l.top + l.panelH - 42, dirty ? COLOR_WARN : 0xFFFFFF88);
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }

    private void drawKitName(GuiGraphicsExtractor graphics, String name, int x, int y, int maxWidth) {
        String clipped = this.font.plainSubstrByWidth(name, Math.max(0, maxWidth));
        int textW = this.font.width(clipped);
        graphics.text(this.font, clipped, x + Math.max(0, (maxWidth - textW) / 2), y, currentPlanHasKit() ? COLOR_TEXT : COLOR_MUTED);
    }

    private boolean currentPlanHasKit() {
        return !plan.slot(selectedSlotX, selectedSlotZ).isEmpty();
    }

    private Layout layout() {
        Layout l = new Layout();
        l.panelW = Math.min(560, this.width - 20);
        l.panelH = Math.min(300, this.height - 20);
        l.left = (this.width - l.panelW) / 2;
        l.top = (this.height - l.panelH) / 2;
        l.gridLeft = l.left + 18;
        l.gridTop = l.top + 56;
        l.cell = 34;
        l.gap = 4;
        l.rightX = l.gridLeft + MesaPlan.SIZE * (l.cell + l.gap) + 24;
        l.rightW = l.left + l.panelW - l.rightX - 16;
        l.formY = l.top + 72;
        return l;
    }

    private static final class Layout {
        int panelW;
        int panelH;
        int left;
        int top;
        int gridLeft;
        int gridTop;
        int cell;
        int gap;
        int rightX;
        int rightW;
        int formY;
    }

    private String clip(String s, int maxWidthPx) {
        if (s == null) return "";
        return this.font.plainSubstrByWidth(s, Math.max(0, maxWidthPx));
    }

    private static int parseInt(String s, int fallback, int min, int max) {
        try {
            int v = Integer.parseInt(s.trim());
            return Math.max(min, Math.min(max, v));
        } catch (Exception e) {
            return fallback;
        }
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
