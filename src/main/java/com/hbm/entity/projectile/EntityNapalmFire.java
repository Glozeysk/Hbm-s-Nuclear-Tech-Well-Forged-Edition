package com.hbm.entity.projectile;

import java.util.ArrayList;
import java.util.List;

import com.hbm.config.CompatibilityConfig;

import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

/**
 * Small lingering napalm patch left on the ground by sticky projectiles.
 * Server side only coats and ignites entities; client side renders flame/smoke particles locally.
 */
public class EntityNapalmFire extends Entity {

	public static final String STICKY_TAG = "hbmNapalmTicks";
	public static final int MAX_STICKY_TICKS = 300;
	public static final int MAX_NEARBY_PUDDLES = 10;
	private static final double MERGE_RADIUS_SQ = 2.25D;

	public int maxAge = 120;
	public float radius = 1.25F;

	public EntityNapalmFire(World world) {
		super(world);
		this.setSize(0.5F, 0.25F);
		this.isImmuneToFire = true;
		this.noClip = true;
	}

	public EntityNapalmFire(World world, double x, double y, double z, int maxAge) {
		this(world);
		this.setPosition(x, y, z);
		this.prevPosX = x;
		this.prevPosY = y;
		this.prevPosZ = z;
		this.maxAge = Math.max(20, maxAge);
	}

	@Override
	protected void entityInit() {
	}

	@Override
	public void onUpdate() {
		super.onUpdate();

		if(world.isRemote) {
			if(world.rand.nextInt(3) == 0) {
				double ox = (world.rand.nextDouble() - 0.5D) * radius * 1.6D;
				double oz = (world.rand.nextDouble() - 0.5D) * radius * 1.6D;
				world.spawnParticle(EnumParticleTypes.FLAME, posX + ox, posY + 0.08D + world.rand.nextDouble() * 0.25D, posZ + oz, 0.0D, 0.015D, 0.0D);
				if(world.rand.nextInt(6) == 0) {
					world.spawnParticle(EnumParticleTypes.SMOKE_NORMAL, posX + ox, posY + 0.15D, posZ + oz, 0.0D, 0.02D, 0.0D);
				}
			}
			return;
		}

		if(!CompatibilityConfig.isWarDim(world)) {
			this.setDead();
			return;
		}

		if(ticksExisted >= maxAge) {
			this.setDead();
			return;
		}

		//Stepping into napalm ignites and coats immediately, every tick while inside.
		AxisAlignedBB contactBox = new AxisAlignedBB(posX - radius, posY - 0.5D, posZ - radius, posX + radius, posY + 1.5D, posZ + radius);
		List<EntityLivingBase> targets = world.getEntitiesWithinAABB(EntityLivingBase.class, contactBox);

		for(EntityLivingBase target : targets) {
			if(!target.isEntityAlive())
				continue;

			target.setFire(3);
			applySticky(target, 120);
		}
	}

	@Override
	protected void readEntityFromNBT(NBTTagCompound nbt) {
		this.maxAge = nbt.getInteger("maxAge");
		this.radius = nbt.getFloat("radius");
	}

	@Override
	protected void writeEntityToNBT(NBTTagCompound nbt) {
		nbt.setInteger("maxAge", this.maxAge);
		nbt.setFloat("radius", this.radius);
	}

	@Override
	public boolean canBeCollidedWith() {
		return false;
	}

	public static void applySticky(EntityLivingBase entity, int ticks) {
		if(entity == null || entity.world == null || entity.world.isRemote || ticks <= 0)
			return;

		NBTTagCompound data = entity.getEntityData();
		int current = data.getInteger(STICKY_TAG);
		data.setInteger(STICKY_TAG, Math.min(MAX_STICKY_TICKS, Math.max(current, ticks)));
		entity.setFire(Math.max(2, Math.min(20, (ticks + 19) / 20)));
	}

	private static EntityNapalmFire findMerge(List<EntityNapalmFire> candidates, double x, double y, double z) {
		for(EntityNapalmFire fire : candidates) {
			if(fire.getDistanceSq(x, y, z) <= MERGE_RADIUS_SQ)
				return fire;
		}
		return null;
	}

	private static EntityNapalmFire trySpawn(World world, List<EntityNapalmFire> nearby, double x, double y, double z, int lifetime) {
		EntityNapalmFire merge = findMerge(nearby, x, y, z);
		if(merge != null) {
			merge.maxAge = Math.max(merge.maxAge, merge.ticksExisted + lifetime);
			return merge;
		}
		if(nearby.size() >= MAX_NEARBY_PUDDLES)
			return null;

		EntityNapalmFire fire = new EntityNapalmFire(world, x, y, z, lifetime);
		world.spawnEntity(fire);
		nearby.add(fire);
		return fire;
	}

	public static EntityNapalmFire spawnOrMerge(World world, double x, double y, double z, int lifetime) {
		if(world == null || world.isRemote || !CompatibilityConfig.isWarDim(world))
			return null;

		List<EntityNapalmFire> nearby = world.getEntitiesWithinAABB(EntityNapalmFire.class, new AxisAlignedBB(x - 5.0D, y - 3.0D, z - 5.0D, x + 5.0D, y + 4.0D, z + 5.0D));
		return trySpawn(world, new ArrayList<>(nearby), x, y, z, lifetime);
	}

	/** Spawns a central patch plus several smaller patches scattered around the impact. */
	public static void spawnBurst(World world, double x, double y, double z, int lifetime) {
		if(world == null || world.isRemote || !CompatibilityConfig.isWarDim(world))
			return;

		List<EntityNapalmFire> nearby = new ArrayList<>(world.getEntitiesWithinAABB(EntityNapalmFire.class,
				new AxisAlignedBB(x - 5.0D, y - 3.0D, z - 5.0D, x + 5.0D, y + 4.0D, z + 5.0D)));
		if(nearby.size() >= MAX_NEARBY_PUDDLES)
			return;

		trySpawn(world, nearby, x, y, z, lifetime);

		int extra = 2 + world.rand.nextInt(2); // 2-3 smaller puddles
		for(int i = 0; i < extra; i++) {
			double angle = world.rand.nextDouble() * Math.PI * 2.0D;
			double dist = 1.6D + world.rand.nextDouble() * 1.4D;
			double px = x + Math.cos(angle) * dist;
			double pz = z + Math.sin(angle) * dist;
			Double ground = findGround(world, px, y + 0.5D, pz);

			if(ground == null)
				continue;

			int patchLife = Math.max(60, lifetime - 40 - world.rand.nextInt(40));
			trySpawn(world, nearby, px, ground + 0.05D, pz, patchLife);
		}
	}

	private static Double findGround(World world, double x, double startY, double z) {
		BlockPos start = new BlockPos(MathHelper.floor(x), MathHelper.floor(startY), MathHelper.floor(z));

		for(int dy = 0; dy <= 5; dy++) {
			BlockPos pos = start.down(dy);
			Material mat = world.getBlockState(pos).getMaterial();
			if(mat.isSolid() && !mat.isLiquid()) {
				return pos.getY() + 1.0D;
			}
		}
		return null;
	}
}
