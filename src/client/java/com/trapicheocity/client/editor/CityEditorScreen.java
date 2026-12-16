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
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class CityEditorScreen extends Screen {
    private final int chunkX;
    private final int chunkZ;
    private final int localX;
    private final int localZ;
    private final int clickedY;
    private final ChunkTypeId chunkType;

    private final List<StructureDef> structures;
    private final List<PlacementRule> rules;
    private int structureIndex = 0;
    private int ruleIndex = -1;

    private EditBox ruleId;
    private EditBox uBox;
    private EditBox vBox;
    private EditBox yBox;
    private EditBox heightRefBox;
    private EditBox facingBox;
    private String status = "";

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
        for (PlacementRule r : config.rules()) if (r.chunkType() == chunkType) this.rules.add(r);
    }

    @Override
    protected void init() {
        int x = this.width / 2 - 155;
        int y = 40;
        this.ruleId = new EditBox(this.font, x, y, 150, 20, Component.literal("rule id"));
        this.ruleId.setValue(defaultRuleId());
        this.addRenderableWidget(ruleId);

        this.uBox = new EditBox(this.font, x + 160, y, 40, 20, Component.literal("u"));
        this.uBox.setValue(String.valueOf(toU()));
        this.addRenderableWidget(uBox);
        this.vBox = new EditBox(this.font, x + 205, y, 40, 20, Component.literal("v"));
        this.vBox.setValue(String.valueOf(toV()));
        this.addRenderableWidget(vBox);
        this.yBox = new EditBox(this.font, x + 250, y, 60, 20, Component.literal("y"));
        this.yBox.setValue("0");
        this.addRenderableWidget(yBox);

        this.heightRefBox = new EditBox(this.font, x, y + 28, 150, 20, Component.literal("height ref"));
        this.heightRefBox.setValue("ground");
        this.addRenderableWidget(heightRefBox);
        this.facingBox = new EditBox(this.font, x + 160, y + 28, 150, 20, Component.literal("facing"));
        this.facingBox.setValue("inwards");
        this.addRenderableWidget(facingBox);

        this.addRenderableWidget(Button.builder(Component.literal("< Structure"), b -> cycleStructure(-1)).bounds(x, y + 60, 100, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Structure >"), b -> cycleStructure(1)).bounds(x + 105, y + 60, 100, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("< Rule"), b -> cycleRule(-1)).bounds(x + 210, y + 60, 50, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Rule >"), b -> cycleRule(1)).bounds(x + 265, y + 60, 50, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Preview"), b -> preview()).bounds(x, y + 90, 100, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Save rule"), b -> save()).bounds(x + 105, y + 90, 100, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Delete rule"), b -> delete()).bounds(x + 210, y + 90, 100, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Close"), b -> onClose()).bounds(x + 105, y + 120, 100, 20).build());
    }

    private String defaultRuleId() {
        return (chunkType.name().toLowerCase(Locale.ROOT) + "_" + chunkX + "_" + chunkZ + "_" + localX + "_" + localZ).replace('-', 'm');
    }

    private ChunkOrientation orientation() {
        CityLayout layout = new CityLayout(CityConfig.defaults());
        if (layout.chunkEsCalleX(chunkX, chunkZ)) return ChunkOrientation.EAST;
        if (layout.chunkEsCalleZ(chunkX, chunkZ)) return ChunkOrientation.SOUTH;
        return ChunkOrientation.EAST;
    }

    private int toU() { return orientation().toU(localX, localZ); }
    private int toV() { return orientation().toV(localX, localZ); }

    private void cycleStructure(int delta) {
        if (structures.isEmpty()) return;
        structureIndex = Math.floorMod(structureIndex + delta, structures.size());
        status = "structure: " + structures.get(structureIndex).id();
    }

    private void cycleRule(int delta) {
        if (rules.isEmpty()) { status = "no rules for " + chunkType; return; }
        if (ruleIndex < 0) ruleIndex = 0; else ruleIndex = Math.floorMod(ruleIndex + delta, rules.size());
        PlacementRule r = rules.get(ruleIndex);
        ruleId.setValue(r.id());
        uBox.setValue(String.valueOf(r.u()));
        vBox.setValue(String.valueOf(r.v()));
        yBox.setValue(String.valueOf(r.yOffset()));
        heightRefBox.setValue(r.heightReference().name().toLowerCase(Locale.ROOT));
        facingBox.setValue(r.facing().name().toLowerCase(Locale.ROOT));
        for (int i = 0; i < structures.size(); i++) if (structures.get(i).id().equals(r.structureId())) structureIndex = i;
        status = "loaded rule: " + r.id();
    }

    private PlacementRule readRule() {
        String structure = structures.isEmpty() ? "lamp" : structures.get(structureIndex).id();
        return new PlacementRule(
                ruleId.getValue().trim().isEmpty() ? defaultRuleId() : ruleId.getValue().trim(),
                chunkType,
                structure,
                parseInt(uBox.getValue(), toU(), 0, 15),
                parseInt(vBox.getValue(), toV(), 0, 15),
                parseEnum(heightRefBox.getValue(), HeightReference.GROUND),
                parseInt(yBox.getValue(), 0, -512, 512),
                parseEnumFacing(facingBox.getValue(), Facing.INWARDS),
                true
        );
    }

    private void preview() {
        PlacementRule rule = readRule();
        CityEditorState.previewRule = rule;
        CityEditorState.previewChunkType = rule.chunkType();
        CityEditorState.contextChunkX = chunkX;
        CityEditorState.contextChunkZ = chunkZ;
        CityEditorState.contextLocalX = localX;
        CityEditorState.contextLocalZ = localZ;
        CityEditorState.contextY = clickedY;
        status = "previewing " + rule.structureId() + " on all " + rule.chunkType() + " chunks";
    }

    private void save() {
        PlacementRule rule = readRule();
        ClientPlayNetworking.send(new SaveRulePayload(CityPayloads.ruleToJson(rule)));
        preview();
        status = "saved rule " + rule.id();
    }

    private void delete() {
        String id = ruleId.getValue().trim();
        if (id.isEmpty()) { status = "rule id required"; return; }
        ClientPlayNetworking.send(new DeleteRulePayload(id));
        status = "deleted rule " + id;
    }

    private static int parseInt(String s, int def, int min, int max) {
        try { return Math.max(min, Math.min(max, Integer.parseInt(s.trim()))); } catch (Exception e) { return def; }
    }
    private static HeightReference parseEnum(String s, HeightReference def) {
        try { return HeightReference.valueOf(s.trim().toUpperCase(Locale.ROOT)); } catch (Exception e) { return def; }
    }
    private static Facing parseEnumFacing(String s, Facing def) {
        try { return Facing.valueOf(s.trim().toUpperCase(Locale.ROOT)); } catch (Exception e) { return def; }
    }

    @Override
    public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(this.font, this.title, this.width / 2, 12, 0xFFFFFF);
        graphics.centeredText(this.font, Component.literal("chunk " + chunkType.name().toLowerCase(Locale.ROOT) + " [" + chunkX + "," + chunkZ + "] local " + localX + "," + localZ + " y=" + clickedY), this.width / 2, 24, 0xCCCCCC);
        String structure = structures.isEmpty() ? "(no structures)" : structures.get(structureIndex).id() + " [" + (structureIndex + 1) + "/" + structures.size() + "]";
        graphics.centeredText(this.font, Component.literal("Structure: " + structure + "  Rule: " + (ruleIndex < 0 ? "new" : (ruleIndex + 1) + "/" + rules.size())), this.width / 2, 180, 0xA0FFA0);
        graphics.centeredText(this.font, Component.literal("u/v are canonical coords; preview applies to all " + chunkType.name().toLowerCase(Locale.ROOT) + " chunks"), this.width / 2, 194, 0xAAAAAA);
        graphics.centeredText(this.font, Component.literal(status), this.width / 2, 208, 0xFFFF88);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
