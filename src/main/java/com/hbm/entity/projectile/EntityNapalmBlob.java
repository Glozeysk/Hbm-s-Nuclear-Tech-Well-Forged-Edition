package com.hbm.entity.projectile;

import com.hbm.config.CompatibilityConfig;
import com.hbm.potion.HbmPotion;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.World;

/**
 * Burning napalm glob scattered by an incendiary bomblet or explosion. It arcs out, leaves a flame trail,
 * coats a living target directly, or splashes into a lingering napalm puddle when it lands.
 */
public class EntityNapalmBlob extends EntityThrowable {

	private static final int MAX_AGE = 100;
	private float puddleRadius = 4.5F;
	private int puddleLifetime = 12 * 20;

	public EntityNapalmBlob(World world) {
		super(world);
		this.setSize(0.25F, 0.25F);
		this.isImmuneToFire = true;
	}

	/** Spawns a radial fan of burning napalm globs around the given point. */
	public static void scatter(World world, double x, double y, double z, int count, double minSpeed, double maxSpeed,
			double minLift, double maxLift, float puddleRadius, int puddleLifetime) {
		if(world == null || world.isRemote || !CompatibilityConfig.isWarDim(world) || count <= 0)
			return;

		for(int i = 0; i < count; i++) {
			double angle = world.rand.nextDouble() * Math.PI * 2.0D;
			double speed = minSpeed + world.rand.nextDouble() * Math.max(0.0D, maxSpeed - minSpeed);
			EntityNapalmBlob blob = new EntityNapalmBlob(world);
			blob.setPosition(x, y, z);
			blob.motionX = Math.cos(angle) * speed;
			blob.motionZ = Math.sin(angle) * speed;
			blob.motionY = minLift + world.rand.nextDouble() * Math.max(0.0D, maxLift - minLift);
			blob.puddleRadius = puddleRadius;
			blob.puddleLifetime = puddleLifetime;
			world.spawnEntity(blob);
		}
	}

	@Override
	public void onUpdate() {
		if(!world.isRemote && ticksExisted > MAX_AGE) {
			this.setDead();
			return;
		}

		super.onUpdate();

		if(world.isRemote && !this.isDead) {
			world.spawnParticle(EnumParticleTypes.FLAME,
					posX + (rand.nextDouble() - 0.5D) * 0.15D, posY + 0.05D, posZ + (rand.nextDouble() - 0.5D) * 0.15D,
					0.0D, 0.015D, 0.0D);
			if(world.rand.nextInt(4) == 0) {
				world.spawnParticle(EnumParticleTypes.SMOKE_NORMAL, posX, posY + 0.05D, posZ, 0.0D, 0.01D, 0.0D);
			}
		}
	}

	@Override
	protected void onImpact(RayTraceResult result) {
		if(!world.isRemote && CompatibilityConfig.isWarDim(world)) {
			if(result.typeOfHit == RayTraceResult.Type.ENTITY && result.entityHit instanceof EntityLivingBase) {
				HbmPotion.applyNapalm((EntityLivingBase) result.entityHit);
			} else if(result.typeOfHit == RayTraceResult.Type.BLOCK && result.hitVec != null) {
				EnumFacing face = result.sideHit != null ? result.sideHit : EnumFacing.UP;
				Vec3i normal = face.getDirectionVec();
				double x = result.hitVec.x;
				double y = result.hitVec.y;
				double z = result.hitVec.z;

				EntityNapalmFire.spawnOrMerge(world, x + normal.getX() * 0.05D, y + normal.getY() * 0.05D, z + normal.getZ() * 0.05D,
						puddleLifetime, puddleRadius, face.getIndex());

				if(face == EnumFacing.UP) {
					Double ground = EntityNapalmFire.findGround(world, x, y + 0.5D, z);
					if(ground != null) {
						int fireAttempts = Math.max(1, Math.round(puddleRadius * 0.7F));
						EntityNapalmFire.spawnLandingFire(world, x, ground + 0.05D, z, fireAttempts, puddleRadius * 0.67D);
					}
				}
			}
		}

		this.setDead();
	}

	@Override
	public void writeEntityToNBT(NBTTagCompound compound) {
		super.writeEntityToNBT(compound);
		compound.setFloat("puddleRadius", puddleRadius);
		compound.setInteger("puddleLifetime", puddleLifetime);
	}

	@Override
	public void readEntityFromNBT(NBTTagCompound compound) {
		super.readEntityFromNBT(compound);
		if(compound.hasKey("puddleRadius"))
			puddleRadius = compound.getFloat("puddleRadius");
		if(compound.hasKey("puddleLifetime"))
			puddleLifetime = compound.getInteger("puddleLifetime");
	}
}
