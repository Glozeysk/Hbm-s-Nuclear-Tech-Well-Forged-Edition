package com.hbm.blocks.gas;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

/**
 * Throttles explosive gas ignition so a large gas pocket does not run hundreds of
 * vanilla explosions in a single tick.
 */
final class GasCombustion {

	private static final int CELL_SIZE_SHIFT = 3; // 8x8x8 block cells
	private static final long CELL_COOLDOWN = 40L;
	private static final int MAX_EXPLOSIONS_PER_TICK = 2;
	private static final Map<World, State> STATES = new WeakHashMap<>();

	private GasCombustion() {
	}

	static void explode(World world, double x, double y, double z) {
		if(world == null || world.isRemote)
			return;

		long now = world.getTotalWorldTime();
		State state = STATES.get(world);
		if(state == null) {
			state = new State();
			STATES.put(world, state);
		}

		if(state.lastTick != now) {
			state.lastTick = now;
			state.explosionsThisTick = 0;
		}

		int bx = MathHelper.floor(x) >> CELL_SIZE_SHIFT;
		int by = MathHelper.floor(y) >> CELL_SIZE_SHIFT;
		int bz = MathHelper.floor(z) >> CELL_SIZE_SHIFT;
		long cell = ((long)bx * 73856093L) ^ ((long)by * 19349663L) ^ ((long)bz * 83492791L);

		Long lastExplosion = state.cells.get(cell);
		if(lastExplosion != null && now - lastExplosion < CELL_COOLDOWN)
			return;

		if(state.explosionsThisTick >= MAX_EXPLOSIONS_PER_TICK)
			return;

		state.cells.put(cell, now);
		state.explosionsThisTick++;

		if(now - state.lastCleanup > 200L) {
			state.cells.entrySet().removeIf(entry -> now - entry.getValue() >= CELL_COOLDOWN);
			state.lastCleanup = now;
		}

		world.newExplosion(null, x, y, z, 3F, true, false);
	}

	private static final class State {
		long lastTick = -1L;
		long lastCleanup = 0L;
		int explosionsThisTick;
		final Map<Long, Long> cells = new HashMap<>();
	}
}
