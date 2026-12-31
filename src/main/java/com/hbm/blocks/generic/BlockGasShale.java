package com.hbm.blocks.generic;

import java.util.Random;

import com.hbm.blocks.ModBlocks;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

public class BlockGasShale extends BlockNTMOre {

	public BlockGasShale(String name, int harvestLvl) {
		super(name, harvestLvl);
		this.setTickRandomly(true);
	}

	private static boolean isIgnitionSource(IBlockState state) {
		Block block = state.getBlock();
		return state.getMaterial() == Material.FIRE
				|| state.getMaterial() == Material.LAVA
				|| block == Blocks.TORCH
				|| block == Blocks.FIRE
				|| block == Blocks.LAVA
				|| block == Blocks.FLOWING_LAVA;
	}

	private static boolean hasIgnitionNeighbor(World world, BlockPos pos) {
		for(EnumFacing dir : EnumFacing.VALUES) {
			if(isIgnitionSource(world.getBlockState(pos.offset(dir)))) {
				return true;
			}
		}
		return false;
	}

	private static void scheduleIgnitionCheck(World world, BlockPos pos) {
		if(!world.isRemote) {
			world.scheduleUpdate(pos, ModBlocks.ore_gneiss_gas, 2);
		}
	}

	@Override
	public void onBlockAdded(World world, BlockPos pos, IBlockState state) {
		super.onBlockAdded(world, pos, state);
		if(hasIgnitionNeighbor(world, pos)) {
			scheduleIgnitionCheck(world, pos);
		}
	}

	@Override
	public void neighborChanged(IBlockState state, World world, BlockPos pos, Block blockIn, BlockPos fromPos) {
		if(hasIgnitionNeighbor(world, pos)) {
			scheduleIgnitionCheck(world, pos);
		}
	}

	@Override
	public void updateTick(World world, BlockPos pos, IBlockState state, Random rand) {
		if(world.isRemote) return;
		if(world.getBlockState(pos).getBlock() != ModBlocks.ore_gneiss_gas) return;
		if(hasIgnitionNeighbor(world, pos)) {
			GasShaleDetonation.detonate(world, pos);
		}
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void randomDisplayTick(IBlockState state, World world, BlockPos pos, Random rand) {
		// A few slow white gas wisps drifting out from all sides of the shale block.
		if(rand.nextInt(4) != 0) return;

		int count = rand.nextInt(4) == 0 ? 2 : 1;
		for(int i = 0; i < count; i++) {
			double dx = rand.nextDouble() * 2.0D - 1.0D;
			double dy = rand.nextDouble() * 2.0D - 1.0D;
			double dz = rand.nextDouble() * 2.0D - 1.0D;
			double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
			if(len < 0.001D) {
				dx = 1.0D;
				dy = 0.5D;
				dz = 0.0D;
				len = Math.sqrt(dx * dx + dy * dy + dz * dz);
			}
			dx /= len;
			dy /= len;
			dz /= len;

			double radius = 0.55D + rand.nextDouble() * 0.25D;
			double x = pos.getX() + 0.5D + dx * radius;
			double y = pos.getY() + 0.5D + dy * radius;
			double z = pos.getZ() + 0.5D + dz * radius;

			double speed = 0.012D + rand.nextDouble() * 0.012D;
			double vx = dx * speed;
			double vy = dy * speed * 0.6D + 0.008D + rand.nextDouble() * 0.01D;
			double vz = dz * speed;

			world.spawnParticle(EnumParticleTypes.CLOUD, x, y, z, vx, vy, vz);
		}
	}
}
