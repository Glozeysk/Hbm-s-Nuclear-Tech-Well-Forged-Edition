package com.hbm.blocks.network.conveyor.block;

import net.minecraft.block.material.Material;

public class BlockConveyorLiftExpress extends BlockConveyorLift {

    public BlockConveyorLiftExpress(Material materialIn, String s) {
        super(materialIn, s);
    }

    @Override
    public double getConveyorSpeed() {
        return 0.0625D * 3.0D;
    }
}
