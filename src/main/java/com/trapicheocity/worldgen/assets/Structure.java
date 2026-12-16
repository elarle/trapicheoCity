package com.trapicheocity.worldgen.assets;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public abstract class Structure {
    private static Block[][][] structure = null;
    private Facing facing = Facing.NORTH;

    Structure(int width, int large, int height){
        structure = new Block[height][width][large];
    }

    public void setLayer(int y, Block[][] layer) {
        if(layer.length == structure[y].length)
            for(int i = 0; i < layer.length; i++)
                System.arraycopy(layer[i], 0, structure[y][i], 0, layer[i].length);
    }


}
