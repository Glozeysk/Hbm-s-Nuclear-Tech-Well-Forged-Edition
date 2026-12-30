package com.hbm.entity.projectile;

import java.util.ArrayList;
import java.util.List;

import com.hbm.config.CompatibilityConfig;
import com.hbm.potion.HbmPotion;

import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.Blocks;
import net.minecraft.init.MobEffects;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.EnumFacing;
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

	public static final int MAX_NEARBY_PUDDLES = 10;
	private static final double MERGE_RADIUS_SQ = 2.25D;
	private static final int MAX_CLIENT_PARTICLES_PER_TICK = 20;
	private static long clientParticleTick = -1L;
	private static int clientParticlesThisTick = 0;
	public static final DataParameter<Float> RADIUS = EntityDataManager.createKey(EntityNapalmFire.class, DataSerializers.FLOAT);
	public static final DataParameter<Integer> LIFETIME = EntityDataManager.createKey(EntityNapalmFire.class, DataSerializers.VARINT);
	public static final DataParameter<Integer> SURFACE = EntityDataManager.createKey(EntityNapalmFire.class, DataSerializers.VARINT);

	public int maxAge = 120;
	public float radius = 1.25F;
	/** Entity that left this patch as a trail; -1 means a normal puddle that affects everyone. */
	public int ownerId = -1;

	public EntityNapalmFire(World world) {
		super(world);
		this.setSize(0.5F, 0.25F);
		this.isImmuneToFire = true;
		this.noClip = true;
	}

	public EntityNapalmFire(World world, double x, double y, double z, int maxAge) {
		this(world, x, y, z, maxAge, EnumFacing.UP.getIndex());
	}

	public EntityNapalmFire(World world, double x, double y, double z, int maxAge, int surface) {
		this(world);
		this.setPosition(x, y, z);
		this.prevPosX = x;
		this.prevPosY = y;
		this.prevPosZ = z;
		this.maxAge = Math.max(20, maxAge);
		this.getDataManager().set(LIFETIME, this.maxAge);
		this.getDataManager().set(SURFACE, surface);
	}

	public int getSurfaceSide() {
		int side = this.getDataManager().get(SURFACE);
		return side < 0 || side >= 6 ? EnumFacing.UP.getIndex() : side;
	}

	@Override
	protected void entityInit() {
		this.getDataManager().register(RADIUS, 1.25F);
		this.getDataManager().register(LIFETIME, 120);
		this.getDataManager().register(SURFACE, EnumFacing.UP.getIndex());
	}

	@Override
	public void onUpdate() {
		super.onUpdate();

		if(world.isRemote) {
			long totalTick = world.getTotalWorldTime();
			if(totalTick != clientParticleTick) {
				clientParticleTick = totalTick;
				clientParticlesThisTick = 0;
			}
			int budget = MAX_CLIENT_PARTICLES_PER_TICK - clientParticlesThisTick;
			if(budget > 0 && world.rand.nextInt(3) == 0) {
				float renderRadius = this.getDataManager().get(RADIUS);
				int count = Math.min(budget, renderRadius >= 3.0F ? 3 : (renderRadius >= 1.5F ? 2 : 1));
				for(int i = 0; i < count; i++) {
					double ox = (world.rand.nextDouble() - 0.5D) * renderRadius * 1.8D;
					double oz = (world.rand.nextDouble() - 0.5D) * renderRadius * 1.8D;
					world.spawnParticle(EnumParticleTypes.FLAME, posX + ox, posY + 0.08D + world.rand.nextDouble() * 0.25D, posZ + oz, 0.0D, 0.015D, 0.0D);
					if(world.rand.nextInt(6) == 0) {
						world.spawnParticle(EnumParticleTypes.SMOKE_NORMAL, posX + ox, posY + 0.15D, posZ + oz, 0.0D, 0.02D, 0.0D);
					}
				}
				clientParticlesThisTick += count;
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
		AxisAlignedBB contactBox;
		if(this.getSurfaceSide() == EnumFacing.UP.getIndex()) {
			contactBox = new AxisAlignedBB(posX - radius, posY - 0.5D, posZ - radius, posX + radius, posY + 1.5D, posZ + radius);
		} else {
			contactBox = new AxisAlignedBB(posX - radius, posY - radius, posZ - radius, posX + radius, posY + radius, posZ + radius);
		}
		List<EntityLivingBase> targets = world.getEntitiesWithinAABB(EntityLivingBase.class, contactBox);

		for(EntityLivingBase target : targets) {
			if(!target.isEntityAlive())
				continue;
			if(ownerId >= 0 && target.getEntityId() == ownerId)
				continue;

			HbmPotion.applyNapalm(target);
			if(target.onGround)
				HbmPotion.applyNapalmSlow(target);
		}
	}

	@Override
	protected void readEntityFromNBT(NBTTagCompound nbt) {
		this.maxAge = Math.max(20, nbt.getInteger("maxAge"));
		this.radius = nbt.getFloat("radius");
		this.getDataManager().set(RADIUS, this.radius);
		this.getDataManager().set(LIFETIME, this.maxAge);
		this.getDataManager().set(SURFACE, nbt.hasKey("surface") ? nbt.getInteger("surface") : EnumFacing.UP.getIndex());
		this.ownerId = nbt.hasKey("ownerId") ? nbt.getInteger("ownerId") : -1;
	}

	@Override
	protected void writeEntityToNBT(NBTTagCompound nbt) {
		nbt.setInteger("maxAge", this.maxAge);
		nbt.setFloat("radius", this.radius);
		nbt.setInteger("surface", this.getSurfaceSide());
		nbt.setInteger("ownerId", this.ownerId);
	}

	@Override
	public boolean canBeCollidedWith() {
		return false;
	}

	private static EntityNapalmFire findMerge(List<EntityNapalmFire> candidates, double x, double y, double z, int ownerId, int surface) {
		for(EntityNapalmFire fire : candidates) {
			if(fire.getDistanceSq(x, y, z) > MERGE_RADIUS_SQ)
				continue;
			if(fire.getSurfaceSide() != surface)
				continue;
			//Different owners keep separate trail patches so neither owner refreshes on their own trail.
			if(ownerId >= 0 && fire.ownerId >= 0 && fire.ownerId != ownerId)
				continue;
			return fire;
		}
		return null;
	}

	private static EntityNapalmFire trySpawn(World world, List<EntityNapalmFire> nearby, double x, double y, double z, int lifetime, float radius, int ownerId, int surface) {
		EntityNapalmFire merge = findMerge(nearby, x, y, z, ownerId, surface);
		if(merge != null) {
			merge.maxAge = Math.max(merge.maxAge, merge.ticksExisted + lifetime);
			merge.getDataManager().set(LIFETIME, merge.maxAge);
			merge.radius = Math.max(merge.radius, radius);
			merge.getDataManager().set(RADIUS, merge.radius);
			//A real puddle landing on a trail turns it into a normal puddle.
			if(ownerId < 0)
				merge.ownerId = -1;
			return merge;
		}
		if(nearby.size() >= MAX_NEARBY_PUDDLES)
			return null;

		EntityNapalmFire fire = new EntityNapalmFire(world, x, y, z, lifetime, surface);
		fire.radius = radius;
		fire.getDataManager().set(RADIUS, radius);
		fire.ownerId = ownerId;
		world.spawnEntity(fire);
		nearby.add(fire);
		return fire;
	}

	public static EntityNapalmFire spawnOrMerge(World world, double x, double y, double z, int lifetime) {
		return spawnOrMerge(world, x, y, z, lifetime, 1.25F);
	}

	public static EntityNapalmFire spawnOrMerge(World world, double x, double y, double z, int lifetime, float radius) {
		return spawnOrMerge(world, x, y, z, lifetime, radius, EnumFacing.UP.getIndex());
	}

	public static EntityNapalmFire spawnOrMerge(World world, double x, double y, double z, int lifetime, float radius, int surface) {
		if(world == null || world.isRemote || !CompatibilityConfig.isWarDim(world))
			return null;

		if(surface < 0 || surface >= 6)
			surface = EnumFacing.UP.getIndex();
		List<EntityNapalmFire> nearby = world.getEntitiesWithinAABB(EntityNapalmFire.class, new AxisAlignedBB(x - 5.0D, y - 3.0D, z - 5.0D, x + 5.0D, y + 4.0D, z + 5.0D));
		return trySpawn(world, new ArrayList<>(nearby), x, y, z, lifetime, radius, -1, surface);
	}

	/** Sets a few vanilla fire blocks around a newly landed napalm puddle. */
	public static void spawnLandingFire(World world, double x, double y, double z, int attempts, double spread) {
		if(world == null || world.isRemote || !CompatibilityConfig.isWarDim(world) || attempts <= 0)
			return;

		for(int i = 0; i < attempts; i++) {
			double angle = world.rand.nextDouble() * Math.PI * 2.0D;
			double dist = world.rand.nextDouble() * spread;
			double px = x + Math.cos(angle) * dist;
			double pz = z + Math.sin(angle) * dist;
			Double ground = findGround(world, px, y + 0.5D, pz);

			if(ground == null)
				continue;

			BlockPos firePos = new BlockPos(MathHelper.floor(px), MathHelper.floor(ground), MathHelper.floor(pz));
			if(world.isAirBlock(firePos) && world.getBlockState(firePos.down()).getMaterial().isSolid()) {
				world.setBlockState(firePos, Blocks.FIRE.getDefaultState());
			}
		}
	}

	/**
	 * Shared napalm explosion effect: a central puddle with landing fire plus a radial fan of napalm blobs.
	 * Blob puddles automatically scale down to 75% of the central radius and 80% of its lifetime.
	 */
	public static void spawnImpact(World world, double x, double y, double z, float radius, int lifetime, int blobs,
			double minSpeed, double maxSpeed, double minLift, double maxLift) {
		if(world == null || world.isRemote || !CompatibilityConfig.isWarDim(world))
			return;

		Double ground = findGround(world, x, y + 0.5D, z);
		double groundY = ground != null ? ground : y;

		if(ground != null) {
			spawnOrMerge(world, x, groundY + 0.05D, z, lifetime, radius);
			spawnLandingFire(world, x, groundY + 0.05D, z, Math.max(2, Math.round(radius * 1.3F)), radius * 0.9D);
		}

		if(blobs > 0) {
			float blobRadius = Math.max(0.75F, radius * 0.75F);
			int blobLifetime = Math.max(60, Math.round(lifetime * 0.8F));
			EntityNapalmBlob.scatter(world, x, groundY + 0.75D, z, blobs, minSpeed, maxSpeed, minLift, maxLift, blobRadius, blobLifetime);
		}
	}

	public static EntityNapalmFire spawnTrail(World world, EntityLivingBase owner, double x, double y, double z, int lifetime) {
		if(world == null || world.isRemote || !CompatibilityConfig.isWarDim(world) || owner == null)
			return null;

		List<EntityNapalmFire> nearby = world.getEntitiesWithinAABB(EntityNapalmFire.class, new AxisAlignedBB(x - 5.0D, y - 3.0D, z - 5.0D, x + 5.0D, y + 4.0D, z + 5.0D));
		return trySpawn(world, new ArrayList<>(nearby), x, y, z, lifetime, 0.75F, owner.getEntityId(), EnumFacing.UP.getIndex());
	}

	/** Spawns a central patch plus several smaller patches scattered around the impact. */
	public static void spawnBurst(World world, double x, double y, double z, int lifetime) {
		if(world == null || world.isRemote || !CompatibilityConfig.isWarDim(world))
			return;

		List<EntityNapalmFire> nearby = new ArrayList<>(world.getEntitiesWithinAABB(EntityNapalmFire.class,
				new AxisAlignedBB(x - 5.0D, y - 3.0D, z - 5.0D, x + 5.0D, y + 4.0D, z + 5.0D)));
		if(nearby.size() >= MAX_NEARBY_PUDDLES)
			return;

		trySpawn(world, nearby, x, y, z, lifetime, 1.25F, -1, EnumFacing.UP.getIndex());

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
			trySpawn(world, nearby, px, ground + 0.05D, pz, patchLife, 1.0F, -1, EnumFacing.UP.getIndex());
		}
	}

	public static Double findGround(World world, double x, double startY, double z) {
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
