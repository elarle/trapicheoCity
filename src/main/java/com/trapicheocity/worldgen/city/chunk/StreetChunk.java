package com.trapicheocity.worldgen.city.chunk;

import com.trapicheocity.worldgen.city.CityConfig;
import com.trapicheocity.worldgen.city.asset.AssetScatter;
import com.trapicheocity.worldgen.city.asset.Facing;
import com.trapicheocity.worldgen.city.asset.FixedScatter;
import com.trapicheocity.worldgen.city.asset.HeightReference;
import com.trapicheocity.worldgen.city.base.AirGenerator;
import com.trapicheocity.worldgen.city.base.ChunkBaseGenerator;
import com.trapicheocity.worldgen.city.base.GenerationLayer;
import com.trapicheocity.worldgen.city.base.RoadLightGenerator;
import com.trapicheocity.worldgen.city.base.SolidGenerator;
import com.trapicheocity.worldgen.city.base.StreetGenerator;
import com.trapicheocity.worldgen.city.base.StairGenerator;
import net.minecraft.world.level.block.Blocks;

import java.util.List;

public final class StreetChunk extends CityChunkType {
    private StreetChunk(ChunkBaseGenerator base, List<AssetScatter> scatters) {
        super(base, scatters);
    }

    public static StreetChunk create(CityConfig config) {
        return create(config, List.of(createLamps(), createBenches(), createBins(), createStatues()));
    }

    public static StreetChunk create(CityConfig config, List<AssetScatter> scatters) {
        int h = config.cityHeight();
        return new StreetChunk(new ChunkBaseGenerator(List.of(
                new GenerationLayer(ctx -> ctx.chunk().getMinY(), ctx -> h + 1,
                        new SolidGenerator(Blocks.STONE.defaultBlockState())),
                GenerationLayer.fixed(h + 1, h + 2, new StreetGenerator()),
                new GenerationLayer(ctx -> h + 2, ctx -> ctx.chunk().getMinY() + ctx.chunk().getHeight(),
                        new AirGenerator())
        ), List.of(new StairGenerator(), new RoadLightGenerator())), scatters);
    }

    /**
     * Farolas de un poste en el bordillo (dejan libre el resto de la acera), una cada 16 por lado y alternadas entre las dos
     * aceras. Van en la columna 0 y en la 8 para no tocar los bancos, la papelera ni la estatua.
     */
    private static FixedScatter createLamps() {
        return FixedScatter.builder("street_lamps")
                .add("streetlamp", 8, 2, HeightReference.GROUND, 0, Facing.INWARDS)
                .add("streetlamp", 0, 13, HeightReference.GROUND, 0, Facing.INWARDS)
                .build();
    }

    private static FixedScatter createBenches() {
        return FixedScatter.builder("street_benches")
                .add("bench", 4, 1, HeightReference.GROUND, 0, Facing.INWARDS)
                .add("bench", 12, 14, HeightReference.GROUND, 0, Facing.INWARDS)
                .build();
    }

    private static FixedScatter createBins() {
        return FixedScatter.builder("street_bins")
                .add("bin", 2, 2, HeightReference.GROUND, 0, Facing.INWARDS)
                .build();
    }

    private static FixedScatter createStatues() {
        return FixedScatter.builder("street_statues")
                .add("statue", 3, 13, HeightReference.GROUND, 0, Facing.INWARDS)
                .build();
    }
}
