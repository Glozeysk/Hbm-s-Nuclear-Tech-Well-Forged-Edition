package com.hbm.particle;

import net.minecraft.client.particle.Particle;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Small glowing napalm droplet dripping from an entity under the napalm effect. */
@SideOnly(Side.CLIENT)
public class ParticleNapalmDrip extends Particle {

	public ParticleNapalmDrip(World worldIn, double xCoordIn, double yCoordIn, double zCoordIn,
			double xSpeedIn, double ySpeedIn, double zSpeedIn) {
		super(worldIn, xCoordIn, yCoordIn, zCoordIn, xSpeedIn, ySpeedIn, zSpeedIn);
		this.particleRed = 1.0F;
		this.particleGreen = 0.50F + this.rand.nextFloat() * 0.25F;
		this.particleBlue = 0.08F + this.rand.nextFloat() * 0.10F;
		this.particleScale *= 0.35F;
		this.particleMaxAge = 35 + this.rand.nextInt(25);
		this.particleGravity = 0.045F;
		this.setParticleTextureIndex(112);
	}

	@Override
	public void onUpdate() {
		this.prevPosX = this.posX;
		this.prevPosY = this.posY;
		this.prevPosZ = this.posZ;

		if(this.particleAge++ >= this.particleMaxAge) {
			this.setExpired();
			return;
		}

		this.motionY -= 0.045D;
		this.move(this.motionX, this.motionY, this.motionZ);

		if(this.onGround) {
			this.world.spawnParticle(EnumParticleTypes.FLAME, this.posX, this.posY + 0.05D, this.posZ, 0.0D, 0.02D, 0.0D);
			if(this.world.rand.nextInt(3) == 0) {
				this.world.spawnParticle(EnumParticleTypes.SMOKE_NORMAL, this.posX, this.posY + 0.08D, this.posZ, 0.0D, 0.01D, 0.0D);
			}
			this.setExpired();
			return;
		}

		this.motionX *= 0.98D;
		this.motionY *= 0.98D;
		this.motionZ *= 0.98D;
	}

	@Override
	public int getBrightnessForRender(float partialTick) {
		return 0xF000F0;
	}
}
