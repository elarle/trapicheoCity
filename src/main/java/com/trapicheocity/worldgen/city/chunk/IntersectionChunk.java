package com.trapicheocity.worldgen.city.chunk;

import com.trapicheocity.worldgen.city.CityConfig;
import com.trapicheocity.worldgen.city.asset.AssetScatter;
import com.trapicheocity.worldgen.city.base.AirGenerator;
import com.trapicheocity.worldgen.city.base.ChunkBaseGenerator;
import com.trapicheocity.worldgen.city.base.GenerationLayer;
import com.trapicheocity.worldgen.city.base.RoadLightGenerator;
import com.trapicheocity.worldgen.city.base.SolidGenerator;
import com.trapicheocity.worldgen.city.base.StreetGenerator;
import com.trapicheocity.worldgen.city.base.StairGenerator;
import net.minecraft.world.level.block.Blocks;

import java.util.List;

public final class IntersectionChunk extends CityChunkType {
    private IntersectionChunk(ChunkBaseGenerator base, List<AssetScatter> scatters) {
        super(base, scatters);
    }

    public static IntersectionChunk create(CityConfig config) {
        return create(config, List.of());
    }

    public static IntersectionChunk create(CityConfig config, List<AssetScatter> scatters) {
        int h = config.cityHeight();
        ChunkBaseGenerator base = new ChunkBaseGenerator(List.of(
                new GenerationLayer(ctx -> ctx.chunk().getMinY(), ctx -> h + 1,
                        new SolidGenerator(Blocks.STONE.defaultBlockState())),
                GenerationLayer.fixed(h + 1, h + 2, new StreetGenerator()),
                new GenerationLayer(ctx -> h + 2, ctx -> ctx.chunk().getMinY() + ctx.chunk().getHeight(),
                        new AirGenerator())
        ), List.of(new StairGenerator(), new RoadLightGenerator()));
        return new IntersectionChunk(base, scatters);
    }
}
