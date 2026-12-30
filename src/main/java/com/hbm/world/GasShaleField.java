package com.hbm.world;

import java.util.Random;

import com.hbm.blocks.ModBlocks;
import com.hbm.config.CompatibilityConfig;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

/**
 * Gas shale deposits inside the graphitic schist stratum.
 * Selected schist chunks receive one full-chunk (16x16 XZ) deposit with a ragged vertical profile.
 */
public class GasShaleField {

	public static void spawn(World world, int chunkX, int chunkZ) {
		int dimId = world.provider.getDimension();
		Object rawRate = CompatibilityConfig.gassshaleSpawn.get(dimId);
		if(!(rawRate instanceof Number)) return;
		if(((Number) rawRate).intValue() <= 0) return;

		Chunk chunk = world.getChunkProvider().getLoadedChunk(chunkX, chunkZ);
		if(chunk == null) return;

		if(chunkHasOil(chunk) || !chunkHasGneiss(chunk)) return;

		Random chunkRand = new Random(world.getSeed()
				^ (chunkX * 987654321L)
				^ (chunkZ * 123456789L)
				^ 0xBB67AE8584CAA73BL);
		// Only about one in five schist chunks carries a deposit, so a field is a readable cluster.
		if(chunkRand.nextInt(5) != 0) return;

		int baseX = chunkX << 4;
		int baseZ = chunkZ << 4;
		int shellAbove = 1 + chunkRand.nextInt(2); // 1..2 gneiss layers above
		int shellBelow = 1 + chunkRand.nextInt(2); // 1..2 gneiss layers below
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

		for(int lx = 0; lx < 16; lx++) {
			for(int lz = 0; lz < 16; lz++) {
				int down = 1 + chunkRand.nextInt(4);
				int up = 1 + chunkRand.nextInt(4);
				int bottom = 30 - down;
				int top = 30 + up;

				// Gas body, full chunk in XZ with ragged top/bottom.
				for(int wy = bottom; wy <= top; wy++) {
					pos.setPos(baseX + lx, wy, baseZ + lz);
					Block block = world.getBlockState(pos).getBlock();
					if(block == Blocks.STONE || block == ModBlocks.stone_gneiss) {
						world.setBlockState(pos, ModBlocks.ore_gneiss_gas.getDefaultState());
					}
				}

				// Always frame the vein with 1-2 gneiss layers so it stays embedded in graphitic schist.
				for(int wy = top + 1; wy <= top + shellAbove; wy++) {
					pos.setPos(baseX + lx, wy, baseZ + lz);
					IBlockState state = world.getBlockState(pos);
					if(state.getBlock() == Blocks.STONE) {
						world.setBlockState(pos, ModBlocks.stone_gneiss.getDefaultState());
					}
				}
				for(int wy = bottom - 1; wy >= bottom - shellBelow; wy--) {
					pos.setPos(baseX + lx, wy, baseZ + lz);
					IBlockState state = world.getBlockState(pos);
					if(state.getBlock() == Blocks.STONE) {
						world.setBlockState(pos, ModBlocks.stone_gneiss.getDefaultState());
					}
				}
			}
		}
	}

	private static boolean chunkHasOil(Chunk chunk) {
		ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
		for(int sy = 0; sy < sections.length; sy++) {
			ExtendedBlockStorage section = sections[sy];
			if(section == null || section.isEmpty()) continue;
			for(int y = 0; y < 16; y++) {
				for(int z = 0; z < 16; z++) {
					for(int x = 0; x < 16; x++) {
						Block block = section.get(x, y, z).getBlock();
						if(block == ModBlocks.ore_oil || block == ModBlocks.ore_oil_sand || block == ModBlocks.ore_bedrock_oil) {
							return true;
						}
					}
				}
			}
		}
		return false;
	}

	private static boolean chunkHasGneiss(Chunk chunk) {
		ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
		for(int sy = 0; sy < sections.length; sy++) {
			ExtendedBlockStorage section = sections[sy];
			if(section == null || section.isEmpty()) continue;
			for(int y = 0; y < 16; y++) {
				for(int z = 0; z < 16; z++) {
					for(int x = 0; x < 16; x++) {
						if(section.get(x, y, z).getBlock() == ModBlocks.stone_gneiss) {
							return true;
						}
					}
				}
			}
		}
		return false;
	}

	public static boolean areaHasGas(World world, int minX, int maxX, int minZ, int maxZ) {
		int minCX = minX >> 4;
		int maxCX = maxX >> 4;
		int minCZ = minZ >> 4;
		int maxCZ = maxZ >> 4;

		for(int cx = minCX; cx <= maxCX; cx++) {
			for(int cz = minCZ; cz <= maxCZ; cz++) {
				Chunk chunk = world.getChunkProvider().getLoadedChunk(cx, cz);
				if(chunk != null && chunkHasGas(chunk)) {
					return true;
				}
			}
		}
		return false;
	}

	public static boolean chunkHasGas(Chunk chunk) {
		ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
		// Gas shale only exists in the graphitic schist band around y=18..42.
		for(int sy = 1; sy <= 2 && sy < sections.length; sy++) {
			ExtendedBlockStorage section = sections[sy];
			if(section == null || section.isEmpty()) continue;
			for(int y = 0; y < 16; y++) {
				for(int z = 0; z < 16; z++) {
					for(int x = 0; x < 16; x++) {
						if(section.get(x, y, z).getBlock() == ModBlocks.ore_gneiss_gas) {
							return true;
						}
					}
				}
			}
		}
		return false;
	}
}
