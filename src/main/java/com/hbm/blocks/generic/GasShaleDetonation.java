package com.hbm.blocks.generic;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import com.hbm.blocks.ModBlocks;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Handles chain detonation of connected gas shale veins.
 * The whole connected network (across chunk borders, as long as chunks are loaded)
 * is consumed without drops, then explosions destroy the surrounding terrain in waves.
 */
public final class GasShaleDetonation {

	private static final int MAX_BLOCKS = 8192;
	private static final int CELL_SHIFT = 2; // 4x4x4 block cells
	private static final int EXPLOSIONS_PER_TICK = 2;
	private static final float EXPLOSION_STRENGTH = 4.0F;

	private static final Map<World, State> STATES = new WeakHashMap<World, State>();

	private GasShaleDetonation() {
	}

	public static void detonate(World world, BlockPos start) {
		if(world == null || world.isRemote) return;
		if(world.getBlockState(start).getBlock() != ModBlocks.ore_gneiss_gas) return;

		// Collect the entire connected vein, including neighbouring chunks if loaded.
		Set<BlockPos> vein = new HashSet<BlockPos>();
		ArrayDeque<BlockPos> stack = new ArrayDeque<BlockPos>();
		stack.push(start.toImmutable());

		while(!stack.isEmpty() && vein.size() < MAX_BLOCKS) {
			BlockPos pos = stack.pop();
			if(!world.isBlockLoaded(pos) || !vein.add(pos)) continue;
			if(world.getBlockState(pos).getBlock() != ModBlocks.ore_gneiss_gas) {
				vein.remove(pos);
				continue;
			}
			for(EnumFacing dir : EnumFacing.VALUES) {
				BlockPos next = pos.offset(dir);
				if(!vein.contains(next)) stack.push(next);
			}
		}

		if(vein.isEmpty()) return;

		// Group the vein into small cells so a full chunk does not spawn thousands of explosions.
		Map<BlockPos, double[]> cells = new HashMap<BlockPos, double[]>();

		for(BlockPos pos : vein) {
			IBlockState state = world.getBlockState(pos);
			if(state.getBlock() == ModBlocks.ore_gneiss_gas) {
				// Remove without drops: the vein is lost completely.
				world.setBlockState(pos, Blocks.AIR.getDefaultState(), 2);
			}

			BlockPos cell = new BlockPos(pos.getX() >> CELL_SHIFT, pos.getY() >> CELL_SHIFT, pos.getZ() >> CELL_SHIFT);
			double[] acc = cells.get(cell);
			if(acc == null) {
				acc = new double[4];
				cells.put(cell, acc);
			}
			acc[0] += pos.getX() + 0.5D;
			acc[1] += pos.getY() + 0.5D;
			acc[2] += pos.getZ() + 0.5D;
			acc[3] += 1.0D;
		}

		State state = STATES.get(world);
		if(state == null) {
			state = new State();
			STATES.put(world, state);
		}

		// Spread the blast wave along the vein.
		for(double[] acc : cells.values()) {
			double count = Math.max(1.0D, acc[3]);
			state.points.add(new ExplosionPoint(acc[0] / count, acc[1] / count, acc[2] / count));
		}
	}

	public static void tick(World world) {
		if(world == null || world.isRemote) return;
		State state = STATES.get(world);
		if(state == null || state.points.isEmpty()) return;

		int count = 0;
		while(count < EXPLOSIONS_PER_TICK && !state.points.isEmpty()) {
			ExplosionPoint point = state.points.poll();
			world.newExplosion(null, point.x, point.y, point.z, EXPLOSION_STRENGTH, true, true);
			count++;
		}

		if(state.points.isEmpty()) {
			STATES.remove(world);
		}
	}

	private static final class State {
		final ArrayDeque<ExplosionPoint> points = new ArrayDeque<ExplosionPoint>();
	}

	private static final class ExplosionPoint {
		final double x;
		final double y;
		final double z;

		ExplosionPoint(double x, double y, double z) {
			this.x = x;
			this.y = y;
			this.z = z;
		}
	}
}
