package com.hbm.blocks.network.conveyor.block;

import api.hbm.block.IConveyorBelt;
import api.hbm.block.IEnterableBlock;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public class BlockConveyorLift extends BlockConveyorChute {

    public BlockConveyorLift(Material materialIn, String s) {
        super(materialIn, s);
    }

    protected BlockConveyorLift(Material materialIn, String s, double[] laneOffsets) {
        super(materialIn, s, laneOffsets);
    }

    @Override
    public int getUpdatedType(World world, BlockPos pos, EnumFacing side) {
        boolean hasChuteBelow = isSameVerticalColumnBlock(world.getBlockState(pos.down()).getBlock());
        boolean hasInputBelt = false;
        Block inputBlock = world.getBlockState(pos.offset(side.getOpposite(), 1)).getBlock();
        if (inputBlock instanceof IConveyorBelt || inputBlock instanceof IEnterableBlock) {
            hasInputBelt = true;
        }
        if (hasChuteBelow) {
            return hasInputBelt ? 2 : 1;
        }
        return 0;
    }
}
