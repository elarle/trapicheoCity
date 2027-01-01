package com.trapicheocity.client.editor;

import com.trapicheocity.worldgen.city.config.CityEditorConfig;
import com.trapicheocity.worldgen.city.config.ChunkTypeId;
import com.trapicheocity.worldgen.city.config.PlacementRule;

public final class CityEditorState {
    public static CityEditorConfig config = CityEditorConfig.defaults();
    public static CityEditorScreen screen;
    public static MesaBuilderScreen mesaBuilderScreen;
    public static boolean previewActive;
    public static PlacementRule previewRule;
    public static ChunkTypeId previewChunkType;
    public static String previewInfo = "";
    public static int contextChunkX;
    public static int contextChunkZ;
    public static int contextLocalX;
    public static int contextLocalZ;
    public static int contextY;
    public static long worldSeed;

    private CityEditorState() {}
}
