package com.hbm.blocks.gas;

import net.minecraft.world.World;

public class BlockGasExplosive extends BlockGasFlammable {
	
	public BlockGasExplosive(String s){
		super(s);
	}

	@Override
	protected void combust(World world, int x, int y, int z) {
		super.combust(world, x, y, z);
		GasCombustion.explode(world, x + 0.5, y + 0.5, z + 0.5);
	}
}
