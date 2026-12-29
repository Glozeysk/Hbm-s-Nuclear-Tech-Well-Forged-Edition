package com.hbm.particle.helper;

import com.hbm.main.MainRegistry;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

/** Shared metadata and client-side spawning helpers for flamethrower flame particles. */
public class FlameCreator {

	public static final int META_FIRE = 0;
	public static final int META_BALEFIRE = 1;
	public static final int META_DIGAMMA = 2;

	public static NBTTagCompound makeEffectData(int meta, int count, double spread, float scale) {
		NBTTagCompound data = new NBTTagCompound();
		data.setString("type", "flamethrower");
		data.setInteger("meta", meta);
		data.setInteger("count", Math.max(1, count));
		data.setDouble("spread", spread);
		data.setFloat("scale", scale);
		return data;
	}

	public static void composeEffectClient(World world, double x, double y, double z, int meta) {
		if(world == null || !world.isRemote) return;
		NBTTagCompound data = makeEffectData(meta, 1, 0D, 0.5F);
		data.setDouble("posX", x);
		data.setDouble("posY", y);
		data.setDouble("posZ", z);
		MainRegistry.proxy.effectNT(data);
	}
}
