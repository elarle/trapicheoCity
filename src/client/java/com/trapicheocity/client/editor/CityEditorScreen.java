package com.trapicheocity.client.editor;

import com.trapicheocity.network.CityPayloads;
import com.trapicheocity.network.DeleteRulePayload;
import com.trapicheocity.network.SaveRulePayload;
import com.trapicheocity.worldgen.city.ChunkOrientation;
import com.trapicheocity.worldgen.city.CityConfig;
import com.trapicheocity.worldgen.city.CityLayout;
import com.trapicheocity.worldgen.city.asset.Facing;
import com.trapicheocity.worldgen.city.asset.HeightReference;
import com.trapicheocity.worldgen.city.config.ChunkTypeId;
import com.trapicheocity.worldgen.city.config.CityEditorConfig;
import com.trapicheocity.worldgen.city.config.PlacementRule;
import com.trapicheocity.worldgen.city.config.StructureDef;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * In-game rule editor.
 *
 * UX rules:
 *  - There is always one clear mode: editing an existing rule, or a new unsaved draft.
 *  - Selecting an existing rule loads every field from it; the ID is locked for existing rules.
 *  - "New Rule" starts a fresh draft with a unique default ID (never silently overwrites a rule).
 *  - "Preview" is a live toggle; while ON, edits update the ghost structure immediately.
 */
public class CityEditorScreen extends Screen {
    private static final int PANEL_BG = 0xD0101018;
    private static final int PANEL_BORDER = 0xFF3A3A4A;
    private static final int HEADER_COLOR = 0xFF9CFF9C;
    private static final int LABEL_COLOR = 0xFFB8B8C8;
    private static final int VALUE_COLOR = 0xFFE8E8F0;
    private static final int MUTED_COLOR = 0xFFAAAAAA;
    private static final int STATUS_COLOR = 0xFFFFFF88;
    private static final int ERROR_COLOR = 0xFFFF8888;
    private static final int NEW_MODE_COLOR = 0xFFFFDD66;
    private static final int EDIT_MODE_COLOR = 0xFF9CFF9C;

    private final int chunkX;
    private final int chunkZ;
    private final int localX;
    private final int localZ;
    private final int clickedY;
    private final ChunkTypeId chunkType;

    private final List<StructureDef> structures;
    private final List<PlacementRule> rules;
    private int structureIndex = 0;

    // null == new unsaved rule draft.
    private String selectedRuleId = null;
    private boolean dirty = false;
    private boolean previewActive = false;
    private boolean deleteArmed = false;
    private String pendingSaveId = null;
    private boolean pendingSaveCreated = false;
    private String pendingDeleteId = null;
    private String status = "";

    // Form model (kept independent of widgets so resize/reinit never loses input).
    private String formRuleId = "";
    private String formU = "0";
    private String formV = "0";
    private String formY = "0";
    private HeightReference heightRef = HeightReference.GROUND;
    private Facing facing = Facing.INWARDS;
    private boolean ruleEnabled = true;
    private boolean loadingFields = false;

    private EditBox ruleIdBox;
    private EditBox uBox;
    private EditBox vBox;
    private EditBox yBox;
    private Button prevRuleButton;
    private Button nextRuleButton;
    private Button prevStructButton;
    private Button nextStructButton;
    private Button heightRefButton;
    private Button facingButton;
    private Button enabledButton;
    private Button previewButton;
    private Button saveButton;
    private Button deleteButton;
    private Button newButton;
    private Button closeButton;

    public CityEditorScreen(int chunkX, int chunkZ, int localX, int localZ, int clickedY, ChunkTypeId chunkType, CityEditorConfig config) {
        super(Component.literal("Trapicheo City Editor"));
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.localX = localX;
        this.localZ = localZ;
        this.clickedY = clickedY;
        this.chunkType = chunkType;
        this.structures = new ArrayList<>(config.structures());
        this.rules = new ArrayList<>();
        for (PlacementRule r : config.rules()) {
            if (r.chunkType() == chunkType) this.rules.add(r);
        }
        initializeSelection();
    }

    private void initializeSelection() {
        // Preview is a persistent client toggle: survive closing and reopening the editor.
        previewActive = CityEditorState.previewActive;
        if (!previewActive) {
            CityEditorState.previewRule = null;
            CityEditorState.previewInfo = "";
            CityEditorState.previewChunkType = null;
        }

        if (!rules.isEmpty()) {
            int cu = toU();
            int cv = toV();
            PlacementRule match = null;
            for (PlacementRule r : rules) {
                if (r.u() == cu && r.v() == cv) {
                    match = r;
                    break;
                }
            }
            if (match == null) match = rules.get(0);
            loadRuleIntoForm(match);
            status = "Editing existing rule " + match.id() + ".";
        } else {
            loadNewRuleDraft();
            status = "No rules for this chunk type yet. Fill the form and click Create Rule.";
        }
        if (previewActive) {
            refreshPreview();
        }
    }

    @Override
    protected void init() {
        Layout l = layout();

        ruleIdBox = new EditBox(this.font, l.fieldX, l.rowY, l.fieldW, l.rowH, Component.literal("Rule ID"));
        ruleIdBox.setMaxLength(80);
        ruleIdBox.setValue(formRuleId);
        ruleIdBox.setResponder(v -> onFieldEdited(() -> formRuleId = v));
        addRenderableWidget(ruleIdBox);

        int posRowY = l.rowY + l.rowStep;
        uBox = new EditBox(this.font, l.uBoxX, posRowY, l.posBoxW, l.rowH, Component.literal("u"));
        uBox.setMaxLength(4);
        uBox.setValue(formU);
        uBox.setResponder(v -> onFieldEdited(() -> formU = v));
        addRenderableWidget(uBox);

        vBox = new EditBox(this.font, l.vBoxX, posRowY, l.posBoxW, l.rowH, Component.literal("v"));
        vBox.setMaxLength(4);
        vBox.setValue(formV);
        vBox.setResponder(v -> onFieldEdited(() -> formV = v));
        addRenderableWidget(vBox);

        int yRowY = l.rowY + l.rowStep * 3;
        yBox = new EditBox(this.font, l.fieldX, yRowY, l.fieldW, l.rowH, Component.literal("Y offset"));
        yBox.setMaxLength(6);
        yBox.setValue(formY);
        yBox.setResponder(v -> onFieldEdited(() -> formY = v));
        addRenderableWidget(yBox);

        // Rule navigation lives in the mode bar.
        int modeBtnX = l.left + 2;
        int modeBtnW = l.compact ? 14 : 16;
        int modeBtnH = Math.max(11, l.modeH - 2);
        int modeBtnY = l.modeY + (l.modeH - modeBtnH) / 2;
        prevRuleButton = addRenderableWidget(Button.builder(Component.literal("<"), b -> cycleRule(-1))
                .bounds(modeBtnX, modeBtnY, modeBtnW, modeBtnH).build());
        nextRuleButton = addRenderableWidget(Button.builder(Component.literal(">"), b -> cycleRule(1))
                .bounds(l.left + l.panelW - 2 - modeBtnW, modeBtnY, modeBtnW, modeBtnH).build());

        // Structure navigation inside the left panel.
        int structBtnW = l.compact ? 15 : 17;
        prevStructButton = addRenderableWidget(Button.builder(Component.literal("<"), b -> cycleStructure(-1))
                .bounds(l.leftX + 4, l.rowY, structBtnW, l.rowH).build());
        nextStructButton = addRenderableWidget(Button.builder(Component.literal(">"), b -> cycleStructure(1))
                .bounds(l.leftX + l.colW - 4 - structBtnW, l.rowY, structBtnW, l.rowH).build());

        int heightRowY = l.rowY + l.rowStep * 2;
        heightRefButton = addRenderableWidget(Button.builder(heightRefLabel(), b -> {
            HeightReference[] values = HeightReference.values();
            heightRef = values[(heightRef.ordinal() + 1) % values.length];
            onFormToggle("Height mode: " + heightRef.name());
        }).bounds(l.fieldX, heightRowY, l.fieldW, l.rowH).build());

        int facingRowY = l.rowY + l.rowStep * 4;
        facingButton = addRenderableWidget(Button.builder(facingLabel(), b -> {
            Facing[] values = Facing.values();
            facing = values[(facing.ordinal() + 1) % values.length];
            onFormToggle("Facing: " + facing.name());
        }).bounds(l.fieldX, facingRowY, l.fieldW, l.rowH).build());

        int enabledRowY = l.rowY + l.rowStep * 5;
        enabledButton = addRenderableWidget(Button.builder(enabledLabel(), b -> {
            ruleEnabled = !ruleEnabled;
            onFormToggle("Rule " + (ruleEnabled ? "enabled" : "disabled") + ".");
        }).bounds(l.fieldX, enabledRowY, l.fieldW, l.rowH).build());

        // Bottom action bar.
        int x = l.left;
        previewButton = addRenderableWidget(Button.builder(previewLabel(), b -> togglePreview())
                .bounds(x, l.actionY, l.actionW, l.actionH).build());
        x += l.actionW + l.actionGap;
        saveButton = addRenderableWidget(Button.builder(Component.literal(saveLabel()), b -> save())
                .bounds(x, l.actionY, l.actionW, l.actionH).build());
        x += l.actionW + l.actionGap;
        deleteButton = addRenderableWidget(Button.builder(Component.literal("Delete"), b -> delete())
                .bounds(x, l.actionY, l.actionW, l.actionH).build());
        x += l.actionW + l.actionGap;
        newButton = addRenderableWidget(Button.builder(Component.literal("New Rule"), b -> newRule())
                .bounds(x, l.actionY, l.actionW, l.actionH).build());
        x += l.actionW + l.actionGap;
        closeButton = addRenderableWidget(Button.builder(Component.literal("Close"), b -> onClose())
                .bounds(x, l.actionY, l.actionW, l.actionH).build());

        pushFormToWidgets();
        updateControls();
    }

    private Layout layout() {
        Layout l = new Layout();
        l.compact = this.height < 215;
        int marginX = this.width >= 360 ? 6 : 3;
        l.panelW = Math.max(1, Math.min(620, this.width - marginX * 2));
        l.left = Math.max(0, (this.width - l.panelW) / 2);

        int titleH = 9;
        l.contextH = l.compact ? 10 : 11;
        l.modeH = l.compact ? 14 : 16;
        l.rowH = l.compact ? 13 : 14;
        l.rowGap = l.compact ? 1 : 2;
        int mainTitleH = l.compact ? 9 : 10;
        l.actionH = l.compact ? 16 : 18;
        int statusH = 9;

        if (this.height < 178) {
            // Extra-tiny fallback so the editor still fits on screen.
            l.rowH = 12;
            l.rowGap = 0;
            mainTitleH = 8;
            l.modeH = 13;
            l.contextH = 9;
            l.actionH = 14;
        }
        l.rowStep = l.rowH + l.rowGap;
        l.mainH = 2 + mainTitleH + 7 * l.rowStep + 2;

        int gapTitleContext = l.compact ? 0 : 1;
        int gapContextMode = 2;
        int gapModeMain = l.compact ? 2 : 3;
        int gapMainAction = l.compact ? 2 : 3;
        int gapActionStatus = l.compact ? 1 : 2;
        int total = titleH + gapTitleContext + l.contextH + gapContextMode + l.modeH + gapModeMain
                + l.mainH + gapMainAction + l.actionH + gapActionStatus + statusH;

        l.top = Math.max(1, (this.height - total) / 2);
        l.titleY = l.top;
        l.contextY = l.titleY + titleH + gapTitleContext;
        l.modeY = l.contextY + l.contextH + gapContextMode;
        l.mainY = l.modeY + l.modeH + gapModeMain;
        l.actionY = l.mainY + l.mainH + gapMainAction;
        l.statusY = l.actionY + l.actionH + gapActionStatus;

        l.colGap = l.compact ? 4 : 6;
        l.colW = Math.max(1, (l.panelW - l.colGap) / 2);
        l.leftX = l.left;
        l.rightX = l.left + l.colW + l.colGap;

        l.mainTitleY = l.mainY + 2;
        l.rowY = l.mainTitleY + mainTitleH;
        l.labelW = Math.min(48, Math.max(30, l.colW / 3));
        l.fieldX = l.rightX + 4 + l.labelW;
        l.fieldW = Math.max(24, l.rightX + l.colW - 4 - l.fieldX);

        l.posBoxW = Math.max(8, (l.fieldW - 8 - 2 - 8 - 2) / 2);
        l.uBoxX = l.fieldX + 8;
        l.vLabelX = l.uBoxX + l.posBoxW + 2;
        l.vBoxX = l.vLabelX + 8;

        l.actionGap = l.compact ? 3 : 4;
        l.actionW = Math.max(24, (l.panelW - l.actionGap * 4) / 5);
        return l;
    }

    private void pushFormToWidgets() {
        boolean previous = loadingFields;
        loadingFields = true;
        if (ruleIdBox != null) {
            ruleIdBox.setValue(formRuleId);
            ruleIdBox.setEditable(selectedRuleId == null);
        }
        if (uBox != null) uBox.setValue(formU);
        if (vBox != null) vBox.setValue(formV);
        if (yBox != null) yBox.setValue(formY);
        loadingFields = previous;
    }

    private void onFieldEdited(Runnable apply) {
        apply.run();
        if (loadingFields) return;
        dirty = true;
        deleteArmed = false;
        status = "Unsaved changes — click " + (selectedRuleId == null ? "Create Rule." : "Save Changes.");
        refreshPreviewIfActive();
        updateControls();
    }

    private void onFormToggle(String message) {
        dirty = true;
        deleteArmed = false;
        status = message + " Unsaved changes.";
        refreshPreviewIfActive();
        updateControls();
    }

    private ChunkOrientation orientation() {
        CityLayout layout = new CityLayout(CityConfig.defaults());
        if (layout.chunkEsCalleX(chunkX, chunkZ)) return ChunkOrientation.EAST;
        if (layout.chunkEsCalleZ(chunkX, chunkZ)) return ChunkOrientation.SOUTH;
        return ChunkOrientation.EAST;
    }

    private int toU() { return orientation().toU(localX, localZ); }
    private int toV() { return orientation().toV(localX, localZ); }

    private String uniqueDefaultRuleId() {
        String base = (chunkType.name().toLowerCase(Locale.ROOT) + "_" + chunkX + "_" + chunkZ + "_" + localX + "_" + localZ)
                .replace('-', 'm');
        String candidate = base;
        int suffix = 2;
        while (findRule(candidate) != null) {
            candidate = base + "_" + suffix++;
        }
        return candidate;
    }

    private PlacementRule findRule(String id) {
        if (id == null) return null;
        for (PlacementRule r : rules) {
            if (r.id().equals(id)) return r;
        }
        return null;
    }

    private int structureIndexOf(String id) {
        for (int i = 0; i < structures.size(); i++) {
            if (structures.get(i).id().equals(id)) return i;
        }
        return -1;
    }

    private void loadRuleIntoForm(PlacementRule r) {
        selectedRuleId = r.id();
        formRuleId = r.id();
        formU = String.valueOf(r.u());
        formV = String.valueOf(r.v());
        formY = String.valueOf(r.yOffset());
        heightRef = r.heightReference();
        facing = r.facing();
        ruleEnabled = r.enabled();
        int index = structureIndexOf(r.structureId());
        if (index >= 0) structureIndex = index;
        dirty = false;
        deleteArmed = false;
        pushFormToWidgets();
    }

    private void loadNewRuleDraft() {
        selectedRuleId = null;
        formRuleId = uniqueDefaultRuleId();
        formU = String.valueOf(toU());
        formV = String.valueOf(toV());
        formY = "0";
        heightRef = HeightReference.GROUND;
        facing = Facing.INWARDS;
        ruleEnabled = true;
        dirty = false;
        deleteArmed = false;
        if (structures.isEmpty()) structureIndex = 0;
        else if (structureIndex < 0 || structureIndex >= structures.size()) structureIndex = 0;
        pushFormToWidgets();
    }

    private void cycleStructure(int delta) {
        if (structures.isEmpty()) {
            status = "No structures registered.";
            return;
        }
        structureIndex = Math.floorMod(structureIndex + delta, structures.size());
        StructureDef def = structures.get(structureIndex);
        dirty = true;
        deleteArmed = false;
        status = "Structure: " + def.id() + " (" + def.templateId() + ") — unsaved changes.";
        refreshPreviewIfActive();
        updateControls();
    }

    private void cycleRule(int delta) {
        if (rules.isEmpty()) {
            status = "No rules for " + typeLabel() + " chunks yet.";
            updateControls();
            return;
        }
        if (rules.size() == 1 && selectedRuleId != null) return;
        int index;
        if (selectedRuleId == null) {
            index = delta > 0 ? 0 : rules.size() - 1;
        } else {
            int current = -1;
            for (int i = 0; i < rules.size(); i++) {
                if (rules.get(i).id().equals(selectedRuleId)) {
                    current = i;
                    break;
                }
            }
            index = current < 0 ? 0 : Math.floorMod(current + delta, rules.size());
        }
        PlacementRule rule = rules.get(index);
        pendingSaveId = null;
        pendingDeleteId = null;
        loadRuleIntoForm(rule);
        status = "Editing existing rule " + rule.id() + " (" + (index + 1) + "/" + rules.size() + ").";
        refreshPreviewIfActive();
        updateControls();
    }

    private void newRule() {
        pendingSaveId = null;
        pendingDeleteId = null;
        loadNewRuleDraft();
        status = "New rule draft — fill the form and click Create Rule.";
        refreshPreviewIfActive();
        updateControls();
    }

    private Component heightRefLabel() {
        return Component.literal("Height: " + heightRef.name());
    }

    private Component facingLabel() {
        return Component.literal("Facing: " + facing.name());
    }

    private Component enabledLabel() {
        return Component.literal("Enabled: " + (ruleEnabled ? "ON" : "OFF"));
    }

    private Component previewLabel() {
        return Component.literal(previewActive ? "Preview ON" : "Preview OFF");
    }

    private String saveLabel() {
        return selectedRuleId == null ? "Create Rule" : "Save Changes";
    }

    private void togglePreview() {
        deleteArmed = false;
        previewActive = !previewActive;
        CityEditorState.previewActive = previewActive;
        if (previewActive) {
            CityPreviewRenderer.clearTemplateCache();
            refreshPreview();
            status = "Preview ON — ghost structure updates live on all " + typeLabel() + " chunks.";
        } else {
            CityEditorState.previewRule = null;
            CityEditorState.previewInfo = "";
            CityEditorState.previewChunkType = null;
            status = "Preview OFF.";
        }
        updateControls();
    }

    private void refreshPreviewIfActive() {
        if (previewActive) refreshPreview();
    }

    private void refreshPreview() {
        if (!previewActive) return;
        PlacementRule rule = buildLooseRule();
        if (rule == null) {
            CityEditorState.previewRule = null;
            CityEditorState.previewInfo = "ERROR: no structures available";
            return;
        }
        CityEditorState.previewRule = rule;
        CityEditorState.previewChunkType = chunkType;
        CityEditorState.contextChunkX = chunkX;
        CityEditorState.contextChunkZ = chunkZ;
        CityEditorState.contextLocalX = localX;
        CityEditorState.contextLocalZ = localZ;
        CityEditorState.contextY = clickedY;
        CityEditorState.previewInfo = "updating...";
    }

    private PlacementRule buildLooseRule() {
        if (structures.isEmpty()) return null;
        String id = selectedRuleId != null ? selectedRuleId
                : (formRuleId == null || formRuleId.trim().isEmpty() ? uniqueDefaultRuleId() : formRuleId.trim());
        int u = parseInt(formU, toU(), 0, 15);
        int v = parseInt(formV, toV(), 0, 15);
        int y = parseInt(formY, 0, -512, 512);
        StructureDef def = structures.get(Math.max(0, Math.min(structureIndex, structures.size() - 1)));
        return new PlacementRule(id, chunkType, def.id(), u, v, heightRef, y, facing, ruleEnabled);
    }

    private PlacementRule buildStrictRule() {
        if (structures.isEmpty()) {
            status = "Cannot save: no structures are registered.";
            return null;
        }
        String id = selectedRuleId != null ? selectedRuleId : (formRuleId == null ? "" : formRuleId.trim());
        if (id.isEmpty()) {
            status = "Rule ID cannot be empty.";
            return null;
        }
        if (id.length() > 80) {
            status = "Rule ID is too long (max 80 characters).";
            return null;
        }
        Integer u = parseStrict(formU);
        Integer v = parseStrict(formV);
        Integer y = parseStrict(formY);
        if (u == null || u < 0 || u > 15) {
            status = "u must be a whole number between 0 and 15.";
            return null;
        }
        if (v == null || v < 0 || v > 15) {
            status = "v must be a whole number between 0 and 15.";
            return null;
        }
        if (y == null || y < -512 || y > 512) {
            status = "Y offset must be a whole number between -512 and 512.";
            return null;
        }
        StructureDef def = structures.get(Math.max(0, Math.min(structureIndex, structures.size() - 1)));
        return new PlacementRule(id, chunkType, def.id(), u, v, heightRef, y, facing, enabledForSave());
    }

    private boolean enabledForSave() {
        return ruleEnabled;
    }

    private void save() {
        deleteArmed = false;
        PlacementRule rule = buildStrictRule();
        if (rule == null) {
            updateControls();
            return;
        }
        if (selectedRuleId == null && findRule(rule.id()) != null) {
            status = "Rule ID '" + rule.id() + "' already exists. Choose another ID or edit that rule.";
            updateControls();
            return;
        }
        ClientPlayNetworking.send(new SaveRulePayload(CityPayloads.ruleToJson(rule)));
        pendingSaveId = rule.id();
        pendingSaveCreated = selectedRuleId == null;
        pendingDeleteId = null;
        deleteArmed = false;
        status = (pendingSaveCreated ? "Creating rule " : "Saving rule ") + rule.id() + "...";
        updateControls();
    }

    private void delete() {
        if (selectedRuleId == null) {
            deleteArmed = false;
            status = "Nothing to delete: this is a new rule draft.";
            updateControls();
            return;
        }
        if (!deleteArmed) {
            deleteArmed = true;
            status = "Click Confirm to delete existing rule '" + selectedRuleId + "'. Any other action cancels.";
            updateControls();
            return;
        }
        String id = selectedRuleId;
        deleteArmed = false;
        pendingDeleteId = id;
        pendingSaveId = null;
        ClientPlayNetworking.send(new DeleteRulePayload(id));
        status = "Deleting rule " + id + "...";
        updateControls();
    }

    /** Keeps the open editor in sync with server-side config changes. */
    public void applyConfig(CityEditorConfig config) {
        String previousStructureId = structures.isEmpty() ? null : structures.get(Math.max(0, Math.min(structureIndex, structures.size() - 1))).id();
        int previousSelectedIndex = -1;
        if (selectedRuleId != null) {
            for (int i = 0; i < rules.size(); i++) {
                if (rules.get(i).id().equals(selectedRuleId)) {
                    previousSelectedIndex = i;
                    break;
                }
            }
        }

        structures.clear();
        structures.addAll(config.structures());
        rules.clear();
        for (PlacementRule r : config.rules()) {
            if (r.chunkType() == chunkType) rules.add(r);
        }

        int mappedStructure = previousStructureId == null ? -1 : structureIndexOf(previousStructureId);
        if (mappedStructure >= 0) structureIndex = mappedStructure;
        if (structureIndex >= structures.size() || structureIndex < 0) structureIndex = 0;

        if (pendingDeleteId != null) {
            String deletedId = pendingDeleteId;
            pendingDeleteId = null;
            if (findRule(deletedId) == null) {
                if (rules.isEmpty()) {
                    loadNewRuleDraft();
                    status = "Deleted rule " + deletedId + ". No rules left — create a new one.";
                } else {
                    int index = Math.min(Math.max(0, previousSelectedIndex), rules.size() - 1);
                    PlacementRule next = rules.get(index);
                    loadRuleIntoForm(next);
                    status = "Deleted rule " + deletedId + ". Now editing " + next.id() + ".";
                }
            } else {
                status = "Delete failed: server still has rule " + deletedId + ".";
            }
            refreshPreviewIfActive();
            updateControls();
            return;
        }

        if (pendingSaveId != null) {
            String savedId = pendingSaveId;
            boolean created = pendingSaveCreated;
            pendingSaveId = null;
            pendingSaveCreated = false;
            PlacementRule saved = findRule(savedId);
            if (saved != null) {
                loadRuleIntoForm(saved);
                status = (created ? "Created rule " : "Saved rule ") + saved.id() + ".";
            } else {
                status = "Server did not save rule " + savedId + ".";
            }
            refreshPreviewIfActive();
            updateControls();
            return;
        }

        // External config sync.
        if (selectedRuleId != null) {
            PlacementRule selected = findRule(selectedRuleId);
            if (selected == null) {
                if (rules.isEmpty()) {
                    loadNewRuleDraft();
                    status = "Config updated — no rules remain.";
                } else {
                    int index = Math.min(Math.max(0, previousSelectedIndex), rules.size() - 1);
                    PlacementRule next = rules.get(index);
                    loadRuleIntoForm(next);
                    status = "Config updated — selected rule removed; now editing " + next.id() + ".";
                }
            } else if (!dirty) {
                loadRuleIntoForm(selected);
                status = "Config synced.";
            }
        }
        refreshPreviewIfActive();
        updateControls();
    }

    private void updateControls() {
        if (ruleIdBox == null) return;
        Layout l = layout();
        ruleIdBox.setEditable(selectedRuleId == null);

        boolean ruleNav = !rules.isEmpty() && (rules.size() > 1 || selectedRuleId == null);
        prevRuleButton.active = ruleNav;
        nextRuleButton.active = ruleNav;
        boolean structNav = structures.size() > 1;
        prevStructButton.active = structNav;
        nextStructButton.active = structNav;

        heightRefButton.setMessage(fitFieldLabel(l.fieldW,
                "Height: " + heightRef.name(), "H: " + heightRef.name(), "H:" + shortHeight(heightRef)));
        facingButton.setMessage(fitFieldLabel(l.fieldW,
                "Facing: " + facing.name(), "F: " + facing.name(), "F:" + shortFacing(facing)));
        enabledButton.setMessage(fitFieldLabel(l.fieldW,
                "Enabled: " + (ruleEnabled ? "ON" : "OFF"),
                "On: " + (ruleEnabled ? "ON" : "OFF"),
                ruleEnabled ? "ON" : "OFF"));

        previewButton.setMessage(fitLabel(l.actionW, previewActive ? "Preview ON" : "Preview OFF", previewActive ? "Prev ON" : "Prev OFF", "Preview"));
        saveButton.setMessage(fitLabel(l.actionW, saveLabel(), selectedRuleId == null ? "Create" : "Save", "OK"));
        boolean idle = pendingSaveId == null && pendingDeleteId == null;
        saveButton.active = idle;
        newButton.active = idle;
        previewButton.active = idle;
        deleteButton.active = selectedRuleId != null && idle;
        deleteButton.setMessage(fitLabel(l.actionW, deleteArmed ? "Confirm Delete" : "Delete", deleteArmed ? "Confirm?" : "Delete", "Del"));
        newButton.setMessage(fitLabel(l.actionW, "New Rule", "New"));
        closeButton.setMessage(fitLabel(l.actionW, "Close", "X"));
    }

    private static String shortHeight(HeightReference ref) {
        return switch (ref) {
            case ABSOLUTE -> "ABS";
            case CHUNK_BASE -> "BASE";
            case GROUND -> "GND";
        };
    }

    private static String shortFacing(Facing f) {
        return switch (f) {
            case FORWARD -> "FWD";
            case BACKWARD -> "BWD";
            case LEFT -> "L";
            case RIGHT -> "R";
            case INWARDS -> "IN";
            case OUTWARDS -> "OUT";
        };
    }

    private Component fitFieldLabel(int maxWidth, String full, String shortForm, String tiny) {
        int available = Math.max(6, maxWidth - 4);
        if (this.font.width(full) <= available) return Component.literal(full);
        if (this.font.width(shortForm) <= available) return Component.literal(shortForm);
        return Component.literal(tiny);
    }

    private Component fitLabel(int maxWidth, String... options) {
        int available = Math.max(8, maxWidth - 4);
        for (int i = 0; i < options.length; i++) {
            boolean isLast = i == options.length - 1;
            if (isLast || this.font.width(options[i]) <= available) {
                return Component.literal(options[i]);
            }
        }
        return Component.literal(options[0]);
    }

    private static Integer parseStrict(String s) {
        if (s == null) return null;
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return null;
        }
    }

    private static int parseInt(String s, int def, int min, int max) {
        try {
            return Math.max(min, Math.min(max, Integer.parseInt(s.trim())));
        } catch (Exception e) {
            return def;
        }
    }

    private int resolvedY(CityLayout layout, int u, int v, int yOffset) {
        ChunkOrientation orientation = orientation();
        int lx = orientation.toLocalX(u, v);
        int lz = orientation.toLocalZ(u, v);
        int wx = (chunkX << 4) + lx;
        int wz = (chunkZ << 4) + lz;
        return switch (heightRef) {
            case ABSOLUTE -> yOffset;
            case CHUNK_BASE -> CityConfig.defaults().cityHeight() + yOffset;
            case GROUND -> layout.groundFreeY(wx, wz) + yOffset;
        };
    }

    private String typeLabel() {
        return chunkType.name().toLowerCase(Locale.ROOT);
    }

    private String clipText(String text, int maxWidth) {
        if (maxWidth <= 0) return "";
        if (this.font.width(text) <= maxWidth) return text;
        int ellipsisWidth = this.font.width("...");
        String cut = this.font.plainSubstrByWidth(text, Math.max(0, maxWidth - ellipsisWidth));
        return cut + "...";
    }

    private void drawClipped(GuiGraphicsExtractor graphics, String text, int x, int y, int color, int maxWidth) {
        if (maxWidth <= 0) return;
        graphics.text(this.font, clipText(text, maxWidth), x, y, color);
    }

    private boolean previewProblem() {
        String info = CityEditorState.previewInfo;
        return info != null && info.startsWith("ERROR:");
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // Draw the editor chrome FIRST so widgets (buttons/EditBoxes) render on top of it.
        Layout l = layout();
        CityConfig cityConfig = CityConfig.defaults();
        CityLayout cityLayout = new CityLayout(cityConfig);
        ChunkOrientation orientation = orientation();
        int worldX = (chunkX << 4) + localX;
        int worldZ = (chunkZ << 4) + localZ;
        int groundY = cityLayout.groundFreeY(worldX, worldZ);

        int u = parseInt(formU, toU(), 0, 15);
        int v = parseInt(formV, toV(), 0, 15);
        int yOffset = parseInt(formY, 0, -512, 512);
        int resolvedY = resolvedY(cityLayout, u, v, yOffset);
        int ruleWorldX = (chunkX << 4) + orientation.toLocalX(u, v);
        int ruleWorldZ = (chunkZ << 4) + orientation.toLocalZ(u, v);

        // Title.
        graphics.centeredText(this.font, this.title, this.width / 2, l.titleY, 0xFFFFFFFF);

        // Context bar.
        graphics.fill(l.left, l.contextY, l.left + l.panelW, l.contextY + l.contextH, PANEL_BG);
        graphics.outline(l.left, l.contextY, l.panelW, l.contextH, PANEL_BORDER);
        String context = "[" + typeLabel().toUpperCase(Locale.ROOT) + "] chunk [" + chunkX + ", " + chunkZ + "]"
                + " • local (" + localX + ", " + localZ + ")"
                + " • world (" + worldX + ", " + clickedY + ", " + worldZ + ")"
                + " • orient " + orientation.name()
                + " • groundY=" + groundY;
        drawClipped(graphics, context, l.left + 4, l.contextY + Math.max(0, (l.contextH - 8) / 2), VALUE_COLOR, l.panelW - 8);

        // Mode bar (new draft vs editing existing rule).
        int modeColor = selectedRuleId == null ? NEW_MODE_COLOR : EDIT_MODE_COLOR;
        int modeFill = selectedRuleId == null ? 0xD02A2410 : 0xD0102616;
        graphics.fill(l.left, l.modeY, l.left + l.panelW, l.modeY + l.modeH, modeFill);
        graphics.outline(l.left, l.modeY, l.panelW, l.modeH, modeColor);
        String modeText;
        if (selectedRuleId == null) {
            modeText = "NEW RULE DRAFT (not saved)";
        } else {
            int idx = -1;
            for (int i = 0; i < rules.size(); i++) {
                if (rules.get(i).id().equals(selectedRuleId)) {
                    idx = i;
                    break;
                }
            }
            modeText = "EDITING EXISTING RULE " + (idx >= 0 ? (idx + 1) + "/" + rules.size() : "?") + ": " + selectedRuleId
                    + (dirty ? " *" : "");
        }
        int modeTextX = l.left + (l.compact ? 17 : 19);
        int modeTextW = l.panelW - (l.compact ? 34 : 38);
        drawClipped(graphics, modeText, modeTextX, l.modeY + Math.max(0, (l.modeH - 8) / 2), modeColor, modeTextW);

        // Panels.
        graphics.fill(l.leftX, l.mainY, l.leftX + l.colW, l.mainY + l.mainH, PANEL_BG);
        graphics.outline(l.leftX, l.mainY, l.colW, l.mainH, PANEL_BORDER);
        graphics.fill(l.rightX, l.mainY, l.rightX + l.colW, l.mainY + l.mainH, PANEL_BG);
        graphics.outline(l.rightX, l.mainY, l.colW, l.mainH, PANEL_BORDER);

        int mainTitleTextY = l.mainTitleY;
        drawClipped(graphics, "STRUCTURE", l.leftX + 4, mainTitleTextY, HEADER_COLOR, l.colW - 8);
        drawClipped(graphics, "RULE SETTINGS", l.rightX + 4, mainTitleTextY, HEADER_COLOR, l.colW - 8);

        // Left panel: structure selector + details.
        int structBtnW = l.compact ? 15 : 17;
        int selectorTextY = l.rowY + Math.max(0, (l.rowH - 8) / 2);
        if (structures.isEmpty()) {
            graphics.centeredText(this.font, Component.literal("No structures"), l.leftX + l.colW / 2, selectorTextY, ERROR_COLOR);
        } else {
            StructureDef def = structures.get(Math.max(0, Math.min(structureIndex, structures.size() - 1)));
            String selector = def.id() + " (" + (structureIndex + 1) + "/" + structures.size() + ")";
            int selectorW = Math.max(10, l.colW - 8 - structBtnW * 2 - 4);
            String shown = clipText(selector, selectorW);
            graphics.centeredText(this.font, Component.literal(shown), l.leftX + l.colW / 2, selectorTextY, VALUE_COLOR);
        }

        StructureDef selectedStructure = structures.isEmpty() ? null
                : structures.get(Math.max(0, Math.min(structureIndex, structures.size() - 1)));
        int detailStartY = l.rowY + l.rowStep + 1;
        int detailStep = l.compact ? 8 : 9;
        int panelBottom = l.mainY + l.mainH - 2;
        int detailY = detailStartY;
        if (selectedStructure != null) {
            int refs = 0;
            for (PlacementRule r : rules) {
                if (r.structureId().equals(selectedStructure.id())) refs++;
            }
            String[] details = {
                    "Template: " + selectedStructure.templateId(),
                    "Anchor: " + selectedStructure.anchor().getX() + "," + selectedStructure.anchor().getY() + "," + selectedStructure.anchor().getZ(),
                    "Authored facing: " + selectedStructure.authoredFacing().name(),
                    "Structure enabled: " + (selectedStructure.enabled() ? "yes" : "no") + " • used by " + refs + " rule(s)"
            };
            for (String line : details) {
                if (detailY + 8 > panelBottom) break;
                drawClipped(graphics, line, l.leftX + 4, detailY, LABEL_COLOR, l.colW - 8);
                detailY += detailStep;
            }
        } else {
            drawClipped(graphics, "Register structures with /trapicheocity structure add", l.leftX + 4, detailY, MUTED_COLOR, l.colW - 8);
        }
        // Preview status line at the bottom of the structure panel.
        int previewInfoY = panelBottom - 8;
        if (previewActive) {
            String info = CityEditorState.previewInfo == null || CityEditorState.previewInfo.isEmpty() ? "waiting for result..." : CityEditorState.previewInfo;
            drawClipped(graphics, "Preview: " + info, l.leftX + 4, previewInfoY, previewProblem() ? ERROR_COLOR : STATUS_COLOR, l.colW - 8);
        } else if (detailY + 8 <= previewInfoY) {
            drawClipped(graphics, "Preview: OFF", l.leftX + 4, previewInfoY, MUTED_COLOR, l.colW - 8);
        }

        // Right panel labels (widgets draw themselves afterwards).
        int labelX = l.rightX + 4;
        int row0TextY = l.rowY + Math.max(0, (l.rowH - 8) / 2);
        int posRowY = l.rowY + l.rowStep;
        int posTextY = posRowY + Math.max(0, (l.rowH - 8) / 2);
        int heightRowY = l.rowY + l.rowStep * 2;
        int yRowY = l.rowY + l.rowStep * 3;
        int facingRowY = l.rowY + l.rowStep * 4;
        int enabledRowY = l.rowY + l.rowStep * 5;
        int resolvedRowY = l.rowY + l.rowStep * 6;

        drawClipped(graphics, selectedRuleId == null ? "ID" : "ID (locked)", labelX, row0TextY, LABEL_COLOR, l.labelW - 2);
        drawClipped(graphics, "Pos", labelX, posTextY, LABEL_COLOR, l.labelW - 2);
        graphics.text(this.font, "u", l.fieldX, posTextY, LABEL_COLOR);
        graphics.text(this.font, "v", l.vLabelX, posTextY, LABEL_COLOR);
        drawClipped(graphics, "Height", labelX, heightRowY + Math.max(0, (l.rowH - 8) / 2), LABEL_COLOR, l.labelW - 2);
        drawClipped(graphics, "Y off", labelX, yRowY + Math.max(0, (l.rowH - 8) / 2), LABEL_COLOR, l.labelW - 2);
        drawClipped(graphics, "Facing", labelX, facingRowY + Math.max(0, (l.rowH - 8) / 2), LABEL_COLOR, l.labelW - 2);
        drawClipped(graphics, "Active", labelX, enabledRowY + Math.max(0, (l.rowH - 8) / 2), LABEL_COLOR, l.labelW - 2);

        String resolved = "Result: Y=" + resolvedY + " @ world (" + ruleWorldX + ", " + ruleWorldZ + ") groundY=" + groundY;
        drawClipped(graphics, resolved, l.rightX + 4, resolvedRowY + Math.max(0, (l.rowH - 8) / 2), VALUE_COLOR, l.colW - 8);

        // Status bar.
        String statusText = status == null ? "" : status;
        if (previewActive && previewProblem()) {
            statusText = CityEditorState.previewInfo;
        } else if (statusText.isEmpty()) {
            if (selectedRuleId == null) {
                statusText = "New rule draft — fill the form and click Create Rule.";
            } else {
                statusText = dirty ? "Unsaved changes — click Save Changes." : "Editing " + selectedRuleId + ".";
            }
        }
        int statusColor = (previewActive && previewProblem()) || statusText.startsWith("Cannot") || statusText.contains("must ")
                || statusText.contains("already exists") || statusText.startsWith("Delete failed") ? ERROR_COLOR : STATUS_COLOR;
        drawClipped(graphics, statusText, l.left + 4, l.statusY, statusColor, l.panelW - 8);

        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        super.removed();
        // Keep the preview target in CityEditorState so ghost blocks stay visible until toggled OFF.
        if (CityEditorState.screen == this) CityEditorState.screen = null;
    }

    private static final class Layout {
        boolean compact;
        int panelW;
        int left;
        int top;
        int titleY;
        int contextY;
        int contextH;
        int modeY;
        int modeH;
        int mainY;
        int mainH;
        int mainTitleY;
        int rowY;
        int rowH;
        int rowGap;
        int rowStep;
        int colGap;
        int colW;
        int leftX;
        int rightX;
        int actionY;
        int actionH;
        int actionGap;
        int actionW;
        int statusY;
        int labelW;
        int fieldX;
        int fieldW;
        int posBoxW;
        int uBoxX;
        int vLabelX;
        int vBoxX;
    }
}
