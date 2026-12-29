package com.hbm.particle;

import java.awt.Color;

import com.hbm.main.ModEventHandlerClient;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Soft, rotating flame puff used by the flamethrower stream.
 * Based on the flamethrower particle from HBM's Nuclear Tech CE.
 */
@SideOnly(Side.CLIENT)
public class ParticleFlamethrower extends Particle {

	public static final int META_FIRE = 0;
	public static final int META_BALEFIRE = 1;
	public static final int META_DIGAMMA = 2;

	public ParticleFlamethrower(World world, double x, double y, double z, int type) {
		super(world, x, y, z);
		this.particleTexture = ModEventHandlerClient.particle_base;
		this.particleMaxAge = 16 + rand.nextInt(8);
		this.particleScale = 0.38F;

		this.motionX = world.rand.nextGaussian() * 0.02D;
		this.motionZ = world.rand.nextGaussian() * 0.02D;

		float initialColor = 15F + rand.nextFloat() * 25F;
		if(type == META_BALEFIRE) initialColor = 65F + rand.nextFloat() * 35F;
		if(type == META_DIGAMMA) initialColor = -rand.nextFloat() * 15F;

		Color color = Color.getHSBColor(initialColor / 255F, 1F, 1F);
		this.particleRed = color.getRed() / 255F;
		this.particleGreen = color.getGreen() / 255F;
		this.particleBlue = color.getBlue() / 255F;
	}

	public void setScale(float scale) {
		this.particleScale = scale;
	}

	@Override
	public void onUpdate() {
		this.prevPosX = this.posX;
		this.prevPosY = this.posY;
		this.prevPosZ = this.posZ;

		this.particleAge++;

		if(this.particleAge >= this.particleMaxAge) {
			this.setExpired();
		}

		this.motionX *= 0.91D;
		this.motionY *= 0.91D;
		this.motionZ *= 0.91D;

		this.motionY += 0.01D;
		this.prevParticleAngle = this.particleAngle;
		this.particleAngle += 30F * ((System.identityHashCode(this) % 2) - 0.5F);

		this.move(this.motionX, this.motionY, this.motionZ);
	}

	@Override
	public void renderParticle(BufferBuilder buffer, Entity entityIn, float partialTicks, float rotationX, float rotationZ, float rotationYZ, float rotationXY, float rotationXZ) {
		double ageScaled = (double) this.particleAge / (double) this.particleMaxAge;

		this.particleAlpha = (float) Math.pow(1D - Math.min(ageScaled, 1D), 0.5D);
		float scale = (float) ((ageScaled * 1.25D + 0.25D) * this.particleScale);

		float pX = (float) (this.prevPosX + (this.posX - this.prevPosX) * partialTicks - interpPosX);
		float pY = (float) (this.prevPosY + (this.posY - this.prevPosY) * partialTicks - interpPosY);
		float pZ = (float) (this.prevPosZ + (this.posZ - this.prevPosZ) * partialTicks - interpPosZ);

		float rotation = this.prevParticleAngle + (this.particleAngle - this.prevParticleAngle) * partialTicks;

		float x1 = -rotationX * scale - rotationXY * scale;
		float y1 = -rotationZ * scale;
		float z1 = -rotationYZ * scale - rotationXZ * scale;
		float x2 = -rotationX * scale + rotationXY * scale;
		float y2 = rotationZ * scale;
		float z2 = -rotationYZ * scale + rotationXZ * scale;
		float x3 = rotationX * scale + rotationXY * scale;
		float y3 = rotationZ * scale;
		float z3 = rotationYZ * scale + rotationXZ * scale;
		float x4 = rotationX * scale - rotationXY * scale;
		float y4 = -rotationZ * scale;
		float z4 = rotationYZ * scale - rotationXZ * scale;

		float nX = (y2 - y1) * (z3 - z1) - (z2 - z1) * (y3 - y1);
		float nY = (z2 - z1) * (x3 - x1) - (x2 - x1) * (z3 - z1);
		float nZ = (x2 - x1) * (y3 - y1) - (y2 - y1) * (x3 - x1);
		Vec3d normal = new Vec3d(nX, nY, nZ).normalize();
		nX = (float) normal.x;
		nY = (float) normal.y;
		nZ = (float) normal.z;

		float cosTh = (float) Math.cos(rotation * Math.PI / 180D);
		float sinTh = (float) Math.sin(rotation * Math.PI / 180D);

		float x01 = x1 * cosTh + (nY * z1 - nZ * y1) * sinTh;
		float y01 = y1 * cosTh + (nZ * x1 - nX * z1) * sinTh;
		float z01 = z1 * cosTh + (nX * y1 - nY * x1) * sinTh;
		float x02 = x2 * cosTh + (nY * z2 - nZ * y2) * sinTh;
		float y02 = y2 * cosTh + (nZ * x2 - nX * z2) * sinTh;
		float z02 = z2 * cosTh + (nX * y2 - nY * x2) * sinTh;
		float x03 = x3 * cosTh + (nY * z3 - nZ * y3) * sinTh;
		float y03 = y3 * cosTh + (nZ * x3 - nX * z3) * sinTh;
		float z03 = z3 * cosTh + (nX * y3 - nY * x3) * sinTh;
		float x04 = x4 * cosTh + (nY * z4 - nZ * y4) * sinTh;
		float y04 = y4 * cosTh + (nZ * x4 - nX * z4) * sinTh;
		float z04 = z4 * cosTh + (nX * y4 - nY * x4) * sinTh;

		buffer.pos(pX + x01, pY + y01, pZ + z01).tex(particleTexture.getMaxU(), particleTexture.getMaxV()).color(particleRed, particleGreen, particleBlue, particleAlpha).lightmap(240, 240).endVertex();
		buffer.pos(pX + x02, pY + y02, pZ + z02).tex(particleTexture.getMaxU(), particleTexture.getMinV()).color(particleRed, particleGreen, particleBlue, particleAlpha).lightmap(240, 240).endVertex();
		buffer.pos(pX + x03, pY + y03, pZ + z03).tex(particleTexture.getMinU(), particleTexture.getMinV()).color(particleRed, particleGreen, particleBlue, particleAlpha).lightmap(240, 240).endVertex();
		buffer.pos(pX + x04, pY + y04, pZ + z04).tex(particleTexture.getMinU(), particleTexture.getMaxV()).color(particleRed, particleGreen, particleBlue, particleAlpha).lightmap(240, 240).endVertex();
	}

	@Override
	public int getBrightnessForRender(float partialTicks) {
		return 0xF000F0;
	}

	@Override
	public boolean shouldDisableDepth() {
		return true;
	}

	@Override
	public int getFXLayer() {
		return 1;
	}
}
