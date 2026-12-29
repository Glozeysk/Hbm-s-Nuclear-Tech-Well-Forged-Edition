package com.hbm.tileentity.machine;

import com.hbm.blocks.BlockDummyable;

import api.hbm.tile.IHeatSource;
import net.minecraft.block.Block;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

public class TileEntitySpacer extends TileEntity implements IHeatSource {
	
	AxisAlignedBB bb = null;

	@Override
	public int getHeatStored() {
		IHeatSource source = getHeatSourceBelow();
		return source != null ? source.getHeatStored() : 0;
	}

	@Override
	public void useUpHeat(int heat) {
		IHeatSource source = getHeatSourceBelow();
		if(source != null)
			source.useUpHeat(heat);
	}

	private IHeatSource getHeatSourceBelow() {
		if(world == null)
			return null;

		BlockPos below = pos.down();
		TileEntity te = world.getTileEntity(below);

		if(te instanceof IHeatSource)
			return (IHeatSource) te;

		if(te == null) {
			Block block = world.getBlockState(below).getBlock();
			if(block instanceof BlockDummyable) {
				int[] core = ((BlockDummyable) block).findCore(world, below.getX(), below.getY(), below.getZ());
				if(core != null) {
					TileEntity coreTe = world.getTileEntity(new BlockPos(core[0], core[1], core[2]));
					if(coreTe instanceof IHeatSource)
						return (IHeatSource) coreTe;
				}
			}
		}

		return null;
	}
	
	@Override
	public AxisAlignedBB getRenderBoundingBox() {
		
		if(bb == null) {
			bb = new AxisAlignedBB(
					pos.getX() - 1,
					pos.getY(),
					pos.getZ() - 1,
					pos.getX() + 2,
					pos.getY() + 1,
					pos.getZ() + 2
					);
		}
		
		return bb;
	}
	
	@Override
	@SideOnly(Side.CLIENT)
	public double getMaxRenderDistanceSquared() {
		return 65536.0D;
	}
}