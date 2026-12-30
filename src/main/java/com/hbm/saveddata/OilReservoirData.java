package com.hbm.saveddata;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.hbm.blocks.ModBlocks;
import com.hbm.packet.GpsScreenPacket;
import com.hbm.packet.PacketDispatcher;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraft.world.storage.WorldSavedData;

/**
 * Persistent, lazily discovered oil reservoirs for the handheld GPS.
 * Chunks are scanned only once; nearby reservoir cells are merged into approximate deposit centers.
 */
public class OilReservoirData extends WorldSavedData {

	public static final int KIND_OIL = 0;
	public static final int KIND_OIL_SAND = 1;
	public static final int KIND_BEDROCK = 2;
	public static final int KIND_SHALE_GAS = 3;

	private static final String DATA_NAME = "hbm_oil_reservoirs";
	private static final int SCAN_VERSION = 3;
	private static final int SCAN_CHUNK_RADIUS_X = 5;
	private static final int SCAN_CHUNK_RADIUS_Z = 7;
	private static final double SEND_RANGE_X = 96.0D;
	private static final double SEND_RANGE_Z = 128.0D;
	private static final long SCAN_BUDGET_NANOS = 1_500_000L;
	private static final double[] MERGE_DISTANCE_SQ = new double[] {
			24.0D * 24.0D, // oil bubble
			64.0D * 64.0D, // oil sand bubble
			24.0D * 24.0D, // bedrock oil patch
			5.0D * 5.0D    // separate gas shale pockets
	};
	private static final int[][] SCAN_OFFSETS = createScanOffsets();

	public static class Reservoir {
		public float x;
		public float z;
		public int kind;
		public int weight;

		public Reservoir(float x, float z, int kind, int weight) {
			this.x = x;
			this.z = z;
			this.kind = kind;
			this.weight = weight;
		}
	}

	private final List<Reservoir> reservoirs = new ArrayList<Reservoir>();
	private final Set<Long> scannedChunks = new HashSet<Long>();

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
	 * Called while the GPS is held. Scans a small number of nearby loaded chunks within a time budget.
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
			if(scannedChunks.contains(key)) continue;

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

	private void scanChunk(Chunk chunk, int cx, int cz) {
		long key = ChunkPos.asLong(cx, cz);
		if(scannedChunks.contains(key)) return;

		double oilX = 0, oilZ = 0;
		double sandX = 0, sandZ = 0;
		double bedrockX = 0, bedrockZ = 0;
		int oilCount = 0, sandCount = 0, bedrockCount = 0;
		List<Integer> gasBlocks = new ArrayList<Integer>();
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
							int wy = (sy << 4) + y;
							gasBlocks.add((x & 15) | ((z & 15) << 4) | ((wy & 255) << 8));
						}
					}
				}
			}
		}

		if(oilCount > 0) addOrMerge((float)(oilX / oilCount), (float)(oilZ / oilCount), KIND_OIL, oilCount);
		if(sandCount > 0) addOrMerge((float)(sandX / sandCount), (float)(sandZ / sandCount), KIND_OIL_SAND, sandCount);
		if(bedrockCount > 0) addOrMerge((float)(bedrockX / bedrockCount), (float)(bedrockZ / bedrockCount), KIND_BEDROCK, bedrockCount);
		if(!gasBlocks.isEmpty()) clusterGasBlocks(baseX, baseZ, gasBlocks);

		scannedChunks.add(key);
		markDirty();
	}

	private void clusterGasBlocks(int baseX, int baseZ, List<Integer> gasBlocks) {
		Set<Integer> remaining = new HashSet<Integer>(gasBlocks);
		ArrayDeque<Integer> queue = new ArrayDeque<Integer>();

		while(!remaining.isEmpty()) {
			int seed = remaining.iterator().next();
			remaining.remove(seed);
			queue.add(seed);
			double sumX = 0, sumZ = 0;
			int count = 0;

			while(!queue.isEmpty()) {
				int key = queue.poll();
				int x = key & 15;
				int z = (key >> 4) & 15;
				int y = (key >> 8) & 255;
				sumX += baseX + x + 0.5D;
				sumZ += baseZ + z + 0.5D;
				count++;

				if(x > 0 && remaining.remove((x - 1) | (z << 4) | (y << 8))) queue.add((x - 1) | (z << 4) | (y << 8));
				if(x < 15 && remaining.remove((x + 1) | (z << 4) | (y << 8))) queue.add((x + 1) | (z << 4) | (y << 8));
				if(z > 0 && remaining.remove(x | ((z - 1) << 4) | (y << 8))) queue.add(x | ((z - 1) << 4) | (y << 8));
				if(z < 15 && remaining.remove(x | ((z + 1) << 4) | (y << 8))) queue.add(x | ((z + 1) << 4) | (y << 8));
				if(y > 0 && remaining.remove(x | (z << 4) | ((y - 1) << 8))) queue.add(x | (z << 4) | ((y - 1) << 8));
				if(y < 255 && remaining.remove(x | (z << 4) | ((y + 1) << 8))) queue.add(x | (z << 4) | ((y + 1) << 8));
			}

			if(count > 0) {
				addOrMerge((float)(sumX / count), (float)(sumZ / count), KIND_SHALE_GAS, count);
			}
		}
	}

	private void addOrMerge(float x, float z, int kind, int weight) {
		double mergeDistSq = MERGE_DISTANCE_SQ[Math.min(kind, MERGE_DISTANCE_SQ.length - 1)];
		Reservoir nearest = null;
		double nearestDistSq = mergeDistSq;

		for(Reservoir reservoir : reservoirs) {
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
		} else {
			reservoirs.add(new Reservoir(x, z, kind, weight));
		}
		markDirty();
	}

	public void sendMarkers(EntityPlayerMP player, int filter) {
		double px = player.posX;
		double pz = player.posZ;
		List<Reservoir> nearby = new ArrayList<Reservoir>();

		for(Reservoir reservoir : reservoirs) {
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
			sizes[i] = (byte) getMarkerSize(reservoir.weight);
		}

		PacketDispatcher.sendTo(new GpsScreenPacket(xs, zs, types, sizes, filter), player);
	}

	private static int getMarkerSize(int weight) {
		if(weight < 200) return 16;
		if(weight < 500) return 18;
		if(weight < 1200) return 20;
		if(weight < 2500) return 22;
		if(weight < 5000) return 24;
		if(weight < 10000) return 28;
		return 32;
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		reservoirs.clear();
		scannedChunks.clear();

		// Older saves did not scan for gas shale; rescan with the expanded scanner.
		if(nbt.getInteger("scanVersion") < SCAN_VERSION) {
			return;
		}

		NBTTagList list = nbt.getTagList("reservoirs", 10);
		for(int i = 0; i < list.tagCount(); i++) {
			NBTTagCompound tag = list.getCompoundTagAt(i);
			reservoirs.add(new Reservoir(tag.getFloat("x"), tag.getFloat("z"), tag.getInteger("kind"), Math.max(1, tag.getInteger("weight"))));
		}

		int[] chunks = nbt.getIntArray("scannedChunks");
		for(int i = 0; i + 1 < chunks.length; i += 2) {
			scannedChunks.add(ChunkPos.asLong(chunks[i], chunks[i + 1]));
		}
	}

	@Override
	public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
		nbt.setInteger("scanVersion", SCAN_VERSION);
		NBTTagList list = new NBTTagList();
		for(Reservoir reservoir : reservoirs) {
			NBTTagCompound tag = new NBTTagCompound();
			tag.setFloat("x", reservoir.x);
			tag.setFloat("z", reservoir.z);
			tag.setInteger("kind", reservoir.kind);
			tag.setInteger("weight", reservoir.weight);
			list.appendTag(tag);
		}
		nbt.setTag("reservoirs", list);

		int[] chunks = new int[scannedChunks.size() * 2];
		int i = 0;
		for(long key : scannedChunks) {
			chunks[i++] = (int) key;
			chunks[i++] = (int) (key >> 32);
		}
		nbt.setIntArray("scannedChunks", chunks);
		return nbt;
	}
}
