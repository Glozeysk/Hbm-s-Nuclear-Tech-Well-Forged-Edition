package com.hbm.saveddata;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.hbm.blocks.ModBlocks;
import com.hbm.packet.GpsScreenPacket;
import com.hbm.packet.PacketDispatcher;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraft.world.storage.WorldSavedData;

/**
 * Persistent, lazily discovered underground reservoirs for the handheld detector.
 * Clusters are stored per scanned chunk so depleted chunks can be rescanned and removed from the map.
 */
public class OilReservoirData extends WorldSavedData {

	public static final int KIND_OIL = 0;
	public static final int KIND_OIL_SAND = 1;
	public static final int KIND_BEDROCK = 2;
	public static final int KIND_SHALE_GAS = 3;

	private static final String DATA_NAME = "hbm_oil_reservoirs";
	private static final int SCAN_VERSION = 7;
	private static final int SCAN_CHUNK_RADIUS_X = 5;
	private static final int SCAN_CHUNK_RADIUS_Z = 7;
	private static final double SEND_RANGE_X = 96.0D;
	private static final double SEND_RANGE_Z = 128.0D;
	private static final double MERGE_MARGIN = 64.0D;
	private static final long SCAN_BUDGET_NANOS = 1_500_000L;
	private static final double[] MERGE_DISTANCE_SQ = new double[] {
			24.0D * 24.0D, // oil bubble
			64.0D * 64.0D, // oil sand bubble
			24.0D * 24.0D, // bedrock oil patch
			5.0D * 5.0D    // separate gas shale pockets
	};
	private static final int[][] SCAN_OFFSETS = createScanOffsets();

	/** Remaining volume fraction below which a deposit is considered depleted and hidden from the map. */
	public static final double DEPLETED_FRACTION = 0.10D;

	public static class Reservoir {
		public float x;
		public float z;
		public int kind;
		public int weight;
		public int maxWeight;

		public Reservoir(float x, float z, int kind, int weight) {
			this(x, z, kind, weight, weight);
		}

		public Reservoir(float x, float z, int kind, int weight, int maxWeight) {
			this.x = x;
			this.z = z;
			this.kind = kind;
			this.weight = weight;
			this.maxWeight = Math.max(weight, maxWeight);
		}
	}

	/** Present key means the chunk has been scanned; value holds the clusters found in that chunk. */
	private final Map<Long, List<Reservoir>> chunkClusters = new HashMap<Long, List<Reservoir>>();
	private final Set<Long> dirtyChunks = new HashSet<Long>();
	private final Map<UUID, Long> lastRefreshTick = new HashMap<UUID, Long>();

	public OilReservoirData() {
		super(DATA_NAME);
	}

	public OilReservoirData(String name) {
		super(name);
	}

	public static OilReservoirData get(World world) {
		OilReservoirData data = (OilReservoirData) world.getPerWorldStorage().getOrLoadData(OilReservoirData.class, DATA_NAME);
		if(data == null) {
			data = new OilReservoirData();
			world.getPerWorldStorage().setData(DATA_NAME, data);
		}
		return data;
	}

	/** Marks a chunk for a rescan while keeping its previous baseline volume. */
	public static void invalidateChunk(World world, int chunkX, int chunkZ) {
		if(world == null || world.isRemote) return;
		OilReservoirData data = get(world);
		long key = ChunkPos.asLong(chunkX, chunkZ);
		if(data.chunkClusters.containsKey(key) && data.dirtyChunks.add(key)) {
			data.markDirty();
		}
	}

	private static int[][] createScanOffsets() {
		List<int[]> offsets = new ArrayList<int[]>();
		for(int dx = -SCAN_CHUNK_RADIUS_X; dx <= SCAN_CHUNK_RADIUS_X; dx++) {
			for(int dz = -SCAN_CHUNK_RADIUS_Z; dz <= SCAN_CHUNK_RADIUS_Z; dz++) {
				offsets.add(new int[] { dx, dz });
			}
		}
		offsets.sort((a, b) -> Integer.compare(a[0] * a[0] + a[1] * a[1], b[0] * b[0] + b[1] * b[1]));
		return offsets.toArray(new int[offsets.size()][]);
	}

	/**
	 * Called while the detector is held. Scans a small number of nearby loaded chunks within a time budget.
	 * @return true if at least one chunk was scanned this tick
	 */
	public boolean tickScan(EntityPlayerMP player, long budgetNanos) {
		World world = player.world;
		int chunkX = ((int) Math.floor(player.posX)) >> 4;
		int chunkZ = ((int) Math.floor(player.posZ)) >> 4;
		long start = System.nanoTime();
		boolean scannedAny = false;

		for(int[] offset : SCAN_OFFSETS) {
			int cx = chunkX + offset[0];
			int cz = chunkZ + offset[1];
			long key = ChunkPos.asLong(cx, cz);
			if(chunkClusters.containsKey(key) && !dirtyChunks.contains(key)) continue;

			Chunk chunk = world.getChunkProvider().getLoadedChunk(cx, cz);
			if(chunk == null) continue;

			scanChunk(chunk, cx, cz);
			scannedAny = true;
			if(System.nanoTime() - start >= budgetNanos) break;
		}

		return scannedAny;
	}

	public void tickScan(EntityPlayerMP player) {
		tickScan(player, SCAN_BUDGET_NANOS);
	}

	public boolean tryStartRefresh(EntityPlayerMP player, long cooldownTicks) {
		long now = player.world.getTotalWorldTime();
		Long last = lastRefreshTick.get(player.getUniqueID());
		if(last != null && now >= last && now - last < cooldownTicks) {
			return false;
		}
		lastRefreshTick.put(player.getUniqueID(), now);
		return true;
	}

	/** Refresh on right click: also force-rescan loaded chunks that currently contain cached resources. */
	public void refresh(EntityPlayerMP player, long budgetNanos) {
		tickScan(player, budgetNanos);

		World world = player.world;
		int chunkX = ((int) Math.floor(player.posX)) >> 4;
		int chunkZ = ((int) Math.floor(player.posZ)) >> 4;
		long start = System.nanoTime();

		for(int[] offset : SCAN_OFFSETS) {
			int cx = chunkX + offset[0];
			int cz = chunkZ + offset[1];
			long key = ChunkPos.asLong(cx, cz);
			List<Reservoir> clusters = chunkClusters.get(key);
			if(clusters == null || clusters.isEmpty()) continue;

			Chunk chunk = world.getChunkProvider().getLoadedChunk(cx, cz);
			if(chunk == null) continue;

			scanChunk(chunk, cx, cz, true);
			if(System.nanoTime() - start >= budgetNanos) break;
		}
	}

	private void scanChunk(Chunk chunk, int cx, int cz) {
		scanChunk(chunk, cx, cz, false);
	}

	private void scanChunk(Chunk chunk, int cx, int cz, boolean force) {
		long key = ChunkPos.asLong(cx, cz);
		if(!force && chunkClusters.containsKey(key) && !dirtyChunks.contains(key)) return;
		List<Reservoir> oldClusters = chunkClusters.get(key);

		double oilX = 0, oilZ = 0;
		double sandX = 0, sandZ = 0;
		double bedrockX = 0, bedrockZ = 0;
		int oilCount = 0, sandCount = 0, bedrockCount = 0;
		int gasCount = 0;
		int baseX = cx << 4;
		int baseZ = cz << 4;

		ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
		for(int sy = 0; sy < sections.length; sy++) {
			ExtendedBlockStorage section = sections[sy];
			if(section == null || section.isEmpty()) continue;

			for(int y = 0; y < 16; y++) {
				for(int z = 0; z < 16; z++) {
					for(int x = 0; x < 16; x++) {
						IBlockState state = section.get(x, y, z);
						Block block = state.getBlock();
						if(block == ModBlocks.ore_oil) {
							oilX += baseX + x + 0.5D;
							oilZ += baseZ + z + 0.5D;
							oilCount++;
						} else if(block == ModBlocks.ore_oil_sand) {
							sandX += baseX + x + 0.5D;
							sandZ += baseZ + z + 0.5D;
							sandCount++;
						} else if(block == ModBlocks.ore_bedrock_oil) {
							bedrockX += baseX + x + 0.5D;
							bedrockZ += baseZ + z + 0.5D;
							bedrockCount++;
						} else if(block == ModBlocks.ore_gneiss_gas) {
							gasCount++;
						}
					}
				}
			}
		}

		List<Reservoir> clusters = new ArrayList<Reservoir>();
		if(oilCount > 0) addOrMerge(clusters, oldClusters, (float)(oilX / oilCount), (float)(oilZ / oilCount), KIND_OIL, oilCount, oilCount);
		if(sandCount > 0) addOrMerge(clusters, oldClusters, (float)(sandX / sandCount), (float)(sandZ / sandCount), KIND_OIL_SAND, sandCount, sandCount);
		if(bedrockCount > 0) addOrMerge(clusters, oldClusters, (float)(bedrockX / bedrockCount), (float)(bedrockZ / bedrockCount), KIND_BEDROCK, bedrockCount, bedrockCount);
		if(gasCount > 0) {
			// One gas deposit per chunk, always centered on that chunk.
			int oldGasMaxWeight = 0;
			if(oldClusters != null) {
				for(Reservoir old : oldClusters) {
					if(old.kind == KIND_SHALE_GAS) oldGasMaxWeight += old.maxWeight;
				}
			}
			int maxWeight = Math.max(gasCount, oldGasMaxWeight);
			clusters.add(new Reservoir(baseX + 8.0F, baseZ + 8.0F, KIND_SHALE_GAS, gasCount, maxWeight));
		}

		chunkClusters.put(key, clusters);
		dirtyChunks.remove(key);
		markDirty();
	}

	private static void addOrMerge(List<Reservoir> list, List<Reservoir> oldClusters, float x, float z, int kind, int weight, int maxWeight) {
		double mergeDistSq = MERGE_DISTANCE_SQ[Math.min(kind, MERGE_DISTANCE_SQ.length - 1)];
		Reservoir nearest = null;
		double nearestDistSq = mergeDistSq;

		for(Reservoir reservoir : list) {
			if(reservoir.kind != kind) continue;
			double dx = reservoir.x - x;
			double dz = reservoir.z - z;
			double distSq = dx * dx + dz * dz;
			if(distSq < nearestDistSq) {
				nearestDistSq = distSq;
				nearest = reservoir;
			}
		}

		if(nearest != null) {
			int totalWeight = nearest.weight + weight;
			nearest.x = (nearest.x * nearest.weight + x * weight) / totalWeight;
			nearest.z = (nearest.z * nearest.weight + z * weight) / totalWeight;
			nearest.weight = totalWeight;
			nearest.maxWeight += maxWeight;
		} else {
			int inheritedMax = inheritMaxWeight(oldClusters, x, z, kind, maxWeight);
			list.add(new Reservoir(x, z, kind, weight, inheritedMax));
		}
	}

	private static int inheritMaxWeight(List<Reservoir> oldClusters, float x, float z, int kind, int maxWeight) {
		if(oldClusters == null || oldClusters.isEmpty()) return maxWeight;
		Reservoir nearest = null;
		double nearestDistSq = Double.MAX_VALUE;
		for(Reservoir old : oldClusters) {
			if(old.kind != kind) continue;
			double dx = old.x - x;
			double dz = old.z - z;
			double distSq = dx * dx + dz * dz;
			if(distSq < nearestDistSq) {
				nearestDistSq = distSq;
				nearest = old;
			}
		}
		if(nearest != null && nearestDistSq <= 32.0D * 32.0D) {
			return Math.max(maxWeight, nearest.maxWeight);
		}
		return maxWeight;
	}

	public void sendMarkers(EntityPlayerMP player, int filter) {
		double px = player.posX;
		double pz = player.posZ;
		List<Reservoir> merged = new ArrayList<Reservoir>();

		int minCX = ((int) Math.floor(px - SEND_RANGE_X - MERGE_MARGIN)) >> 4;
		int maxCX = ((int) Math.floor(px + SEND_RANGE_X + MERGE_MARGIN)) >> 4;
		int minCZ = ((int) Math.floor(pz - SEND_RANGE_Z - MERGE_MARGIN)) >> 4;
		int maxCZ = ((int) Math.floor(pz + SEND_RANGE_Z + MERGE_MARGIN)) >> 4;

		for(int cx = minCX; cx <= maxCX; cx++) {
			for(int cz = minCZ; cz <= maxCZ; cz++) {
				List<Reservoir> clusters = chunkClusters.get(ChunkPos.asLong(cx, cz));
				if(clusters == null || clusters.isEmpty()) continue;
				for(Reservoir cluster : clusters) {
					addOrMerge(merged, null, cluster.x, cluster.z, cluster.kind, cluster.weight, cluster.maxWeight);
				}
			}
		}

		List<Reservoir> nearby = new ArrayList<Reservoir>();
		for(Reservoir reservoir : merged) {
			if(reservoir.weight <= 0) continue;
			if(reservoir.maxWeight > 0 && reservoir.weight < reservoir.maxWeight * DEPLETED_FRACTION) continue;
			if(Math.abs(reservoir.x - px) <= SEND_RANGE_X && Math.abs(reservoir.z - pz) <= SEND_RANGE_Z) {
				nearby.add(reservoir);
			}
		}

		int[] xs = new int[nearby.size()];
		int[] zs = new int[nearby.size()];
		byte[] types = new byte[nearby.size()];
		byte[] sizes = new byte[nearby.size()];
		for(int i = 0; i < nearby.size(); i++) {
			Reservoir reservoir = nearby.get(i);
			xs[i] = Math.round(reservoir.x);
			zs[i] = Math.round(reservoir.z);
			types[i] = (byte) reservoir.kind;
			sizes[i] = (byte) getMarkerSize(reservoir.kind, reservoir.weight);
		}

		PacketDispatcher.sendTo(new GpsScreenPacket(xs, zs, types, sizes, filter), player);
	}

	private static int getMarkerSize(int kind, int weight) {
		// At 2 px per block, a 20px gas icon equals 10x10 blocks and stays inside its 16x16 chunk even when rotated.
		if(kind == KIND_SHALE_GAS) return 20;
		if(weight < 200) return 16;
		if(weight < 500) return 18;
		if(weight < 1200) return 20;
		if(weight < 2500) return 22;
		if(weight < 5000) return 24;
		if(weight < 10000) return 26;
		return 28;
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		chunkClusters.clear();
		dirtyChunks.clear();

		if(nbt.getInteger("scanVersion") < SCAN_VERSION) {
			return;
		}

		NBTTagList chunkList = nbt.getTagList("chunks", 10);
		for(int i = 0; i < chunkList.tagCount(); i++) {
			NBTTagCompound chunkTag = chunkList.getCompoundTagAt(i);
			long key = ChunkPos.asLong(chunkTag.getInteger("cx"), chunkTag.getInteger("cz"));
			List<Reservoir> clusters = new ArrayList<Reservoir>();
			NBTTagList clusterList = chunkTag.getTagList("clusters", 10);
			for(int j = 0; j < clusterList.tagCount(); j++) {
				NBTTagCompound clusterTag = clusterList.getCompoundTagAt(j);
				int weight = Math.max(1, clusterTag.getInteger("weight"));
				int maxWeight = clusterTag.hasKey("maxWeight", 3) ? clusterTag.getInteger("maxWeight") : weight;
				clusters.add(new Reservoir(clusterTag.getFloat("x"), clusterTag.getFloat("z"),
						clusterTag.getInteger("kind"), weight, Math.max(weight, maxWeight)));
			}
			chunkClusters.put(key, clusters);
		}

		int[] dirty = nbt.getIntArray("dirtyChunks");
		for(int i = 0; i + 1 < dirty.length; i += 2) {
			dirtyChunks.add(ChunkPos.asLong(dirty[i], dirty[i + 1]));
		}
	}

	@Override
	public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
		nbt.setInteger("scanVersion", SCAN_VERSION);
		NBTTagList chunkList = new NBTTagList();
		for(Map.Entry<Long, List<Reservoir>> entry : chunkClusters.entrySet()) {
			NBTTagCompound chunkTag = new NBTTagCompound();
			long key = entry.getKey();
			chunkTag.setInteger("cx", (int) key);
			chunkTag.setInteger("cz", (int) (key >> 32));

			NBTTagList clusterList = new NBTTagList();
			for(Reservoir cluster : entry.getValue()) {
				NBTTagCompound clusterTag = new NBTTagCompound();
				clusterTag.setFloat("x", cluster.x);
				clusterTag.setFloat("z", cluster.z);
				clusterTag.setInteger("kind", cluster.kind);
				clusterTag.setInteger("weight", cluster.weight);
				clusterTag.setInteger("maxWeight", cluster.maxWeight);
				clusterList.appendTag(clusterTag);
			}
			chunkTag.setTag("clusters", clusterList);
			chunkList.appendTag(chunkTag);
		}
		nbt.setTag("chunks", chunkList);

		int[] dirty = new int[dirtyChunks.size() * 2];
		int di = 0;
		for(long key : dirtyChunks) {
			dirty[di++] = (int) key;
			dirty[di++] = (int) (key >> 32);
		}
		nbt.setIntArray("dirtyChunks", dirty);
		return nbt;
	}
}
