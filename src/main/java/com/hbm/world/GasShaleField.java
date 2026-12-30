package com.hbm.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.hbm.blocks.ModBlocks;
import com.hbm.config.CompatibilityConfig;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

/**
 * Gas shale pockets inside the graphitic schist stratum.
 * A gas-bearing region spans several chunks and contains a cluster of small, flat pockets.
 */
public class GasShaleField {

	private static final int REGION_SIZE = 4;
	private static final int MIN_Y = 18;
	private static final int MAX_Y = 42;
	private static final int CENTER_MARGIN = 3;

	public static void spawn(World world, int chunkX, int chunkZ) {
		int dimId = world.provider.getDimension();
		Object rawRate = CompatibilityConfig.gassshaleSpawn.get(dimId);
		if(!(rawRate instanceof Number)) return;
		int rate = ((Number) rawRate).intValue();
		if(rate <= 0) return;

		// Deterministic region decision so neighboring chunks form one coherent gas field.
		int regionX = Math.floorDiv(chunkX, REGION_SIZE);
		int regionZ = Math.floorDiv(chunkZ, REGION_SIZE);
		Random regionRand = new Random(world.getSeed()
				^ (regionX * 341873128712L)
				^ (regionZ * 132897987541L)
				^ 0x6A09E667F3BCC909L);
		int regionChance = Math.max(4, rate * 2);
		if(regionRand.nextInt(regionChance) != 0) return;

		// Not every chunk of a gas field has to contain pockets.
		Random chunkRand = new Random(world.getSeed()
				^ (chunkX * 987654321L)
				^ (chunkZ * 123456789L)
				^ 0xBB67AE8584CAA73BL);
		if(chunkRand.nextInt(3) == 0) return;

		Chunk chunk = world.getChunkProvider().getLoadedChunk(chunkX, chunkZ);
		if(chunk == null) return;

		List<int[]> gneissCenters = new ArrayList<int[]>();
		ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
		for(int sy = 0; sy < sections.length; sy++) {
			ExtendedBlockStorage section = sections[sy];
			if(section == null || section.isEmpty()) continue;
			int baseY = sy << 4;
			for(int y = 0; y < 16; y++) {
				int wy = baseY + y;
				for(int z = 0; z < 16; z++) {
					for(int x = 0; x < 16; x++) {
						Block block = section.get(x, y, z).getBlock();
						if(block == ModBlocks.ore_oil || block == ModBlocks.ore_oil_sand || block == ModBlocks.ore_bedrock_oil) {
							// Oil and gas never share a chunk.
							return;
						}
						if(block == ModBlocks.stone_gneiss && wy >= MIN_Y && wy <= MAX_Y
								&& x >= CENTER_MARGIN && x <= 15 - CENTER_MARGIN
								&& z >= CENTER_MARGIN && z <= 15 - CENTER_MARGIN) {
							gneissCenters.add(new int[] { x, wy, z });
						}
					}
				}
			}
		}

		if(gneissCenters.isEmpty()) return;

		int pocketCount = 2 + chunkRand.nextInt(3); // 2..4
		List<int[]> placedCenters = new ArrayList<int[]>();
		int baseX = chunkX << 4;
		int baseZ = chunkZ << 4;

		for(int p = 0; p < pocketCount; p++) {
			int[] center = null;
			for(int attempt = 0; attempt < 24; attempt++) {
				int[] candidate = gneissCenters.get(chunkRand.nextInt(gneissCenters.size()));
				if(isFarEnough(candidate, placedCenters)) {
					center = candidate;
					break;
				}
			}
			if(center == null) continue;

			int radius = 4 + chunkRand.nextInt(2); // horizontal radius 4..5
			int verticalRadius = 2 + chunkRand.nextInt(2); // vertical radius 2..3
			placePocket(world, baseX, baseZ, center[0], center[1], center[2], radius, verticalRadius, chunkRand);
			placedCenters.add(center);
		}
	}

	private static boolean isFarEnough(int[] candidate, List<int[]> placed) {
		for(int[] other : placed) {
			int dx = candidate[0] - other[0];
			int dz = candidate[2] - other[2];
			int dy = candidate[1] - other[1];
			if(dx * dx + dz * dz < 36 && Math.abs(dy) < 5) {
				return false;
			}
		}
		return true;
	}

	private static void placePocket(World world, int baseX, int baseZ, int centerX, int centerY, int centerZ,
			int radius, int verticalRadius, Random rand) {
		double radiusSq = radius * radius;
		double verticalSq = verticalRadius * verticalRadius;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

		for(int dy = -verticalRadius; dy <= verticalRadius; dy++) {
			int wy = centerY + dy;
			for(int dx = -radius; dx <= radius; dx++) {
				int lx = centerX + dx;
				if(lx < 0 || lx > 15) continue;
				for(int dz = -radius; dz <= radius; dz++) {
					int lz = centerZ + dz;
					if(lz < 0 || lz > 15) continue;

					double shape = (dx * dx + dz * dz) / radiusSq + (dy * dy) / verticalSq;
					if(shape > 1.0D) continue;
					if(shape > 0.72D && rand.nextFloat() < 0.35F) continue;

					pos.setPos(baseX + lx, wy, baseZ + lz);
					IBlockState state = world.getBlockState(pos);
					if(state.getBlock() == ModBlocks.stone_gneiss) {
						world.setBlockState(pos, ModBlocks.ore_gneiss_gas.getDefaultState());
					}
				}
			}
		}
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
