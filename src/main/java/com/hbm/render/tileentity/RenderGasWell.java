package com.hbm.render.tileentity;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.machine.MachineGasWell;
import com.hbm.forgefluid.FFUtils;
import com.hbm.forgefluid.ModForgeFluids;
import com.hbm.main.ResourceManager;
import com.hbm.tileentity.machine.TileEntityMachineGasWell;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.MathHelper;

public class RenderGasWell extends TileEntitySpecialRenderer<TileEntityMachineGasWell> {

	private static final float WHEEL_CENTER_X = 0.15075F;
	private static final float WHEEL_CENTER_Y = 0.5F;

	@Override
	public void render(TileEntityMachineGasWell te, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
		EnumFacing facing = EnumFacing.EAST;
		if(te.getWorld() != null) {
			IBlockState state = te.getWorld().getBlockState(te.getPos());
			if(state.getBlock() instanceof MachineGasWell) {
				facing = state.getValue(MachineGasWell.FACING);
			}
		}
		float rotation = facing == EnumFacing.EAST ? 0.0F
				: facing == EnumFacing.SOUTH ? -90.0F
				: facing == EnumFacing.WEST ? 180.0F : 90.0F;

		GlStateManager.pushMatrix();
		try {
			GlStateManager.translate(x + 0.5D, y, z + 0.5D);
			GlStateManager.rotate(rotation, 0.0F, 1.0F, 0.0F);
			GlStateManager.enableLighting();
			GlStateManager.disableCull();

			// concrete foundation + concrete plinth + valve body
			GlStateManager.shadeModel(GL11.GL_FLAT);
			bindTexture(ResourceManager.gas_well_tex);
			ResourceManager.gas_well.renderPart("gas_well");

			// Handwheel: during extraction it slowly rocks left/right to maintain pressure.
			float worldTime = te.getWorld() != null ? te.getWorld().getTotalWorldTime() + partialTicks : partialTicks;
			float wheelAngle = te.isWorking ? MathHelper.sin(worldTime * 0.14F) * 45.0F : 0.0F;
			GlStateManager.pushMatrix();
			try {
				GlStateManager.translate(WHEEL_CENTER_X, WHEEL_CENTER_Y, 0.0F);
				GlStateManager.rotate(wheelAngle, 0.0F, 0.0F, 1.0F);
				GlStateManager.translate(-WHEEL_CENTER_X, -WHEEL_CENTER_Y, 0.0F);
				ResourceManager.gas_well.renderPart("wheel");
			} finally {
				GlStateManager.popMatrix();
			}

			// exact fluid-duct elbow from pipe_neo, centered on the block grid:
			// +X arm exits the facing block side at y=0.5, nY arm goes down into the pad.
			GlStateManager.pushMatrix();
			try {
				GlStateManager.translate(0.0D, 0.5D, 0.0D);
				GlStateManager.shadeModel(GL11.GL_SMOOTH);
				GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
				bindTexture(ResourceManager.pipe_neo_tex);
				renderPipeElbow();

				if(te.isWorking) {
					// Same tinted overlay as a fluid duct set to natural gas with an identifier.
					GlStateManager.enableBlend();
					GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
					FFUtils.setRGBFromHex(ModForgeFluids.getFluidColor(ModForgeFluids.gas));
					renderPipeElbow();
					GlStateManager.disableBlend();
				}
			} finally {
				GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
				GlStateManager.popMatrix();
			}

			GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
			GlStateManager.shadeModel(GL11.GL_FLAT);
			GlStateManager.enableCull();
		} finally {
			GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
			GlStateManager.popMatrix();
		}
	}

	/** Matches RenderFluidDuctMk2 for the connection mask pX + nY. */
	private static void renderPipeElbow() {
		ResourceManager.pipe_neo.renderPart("pX");
		ResourceManager.pipe_neo.renderPart("nY");
		ResourceManager.pipe_neo.renderPart("npn");
		ResourceManager.pipe_neo.renderPart("npp");
	}
}
