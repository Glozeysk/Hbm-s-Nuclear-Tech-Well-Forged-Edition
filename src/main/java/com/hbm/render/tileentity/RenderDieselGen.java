package com.hbm.render.tileentity;

import org.lwjgl.opengl.GL11;

import com.hbm.main.ResourceManager;
import com.hbm.tileentity.machine.TileEntityMachineDiesel;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;

public class RenderDieselGen extends TileEntitySpecialRenderer<TileEntityMachineDiesel> {

	@Override
	public void render(TileEntityMachineDiesel tile, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
		GlStateManager.pushMatrix();
		GlStateManager.translate(x + 0.5D, y, z + 0.5D);
		GlStateManager.enableLighting();
		GlStateManager.enableCull();

		switch(tile.getBlockMetadata()) {
		case 3: GlStateManager.rotate(270, 0F, 1F, 0F); break;
		case 5: GlStateManager.rotate(0, 0F, 1F, 0F); break;
		case 2: GlStateManager.rotate(90, 0F, 1F, 0F); break;
		case 4: GlStateManager.rotate(180, 0F, 1F, 0F); break;
		default: GlStateManager.rotate(90, 0F, 1F, 0F); break;
		}

		GlStateManager.shadeModel(GL11.GL_SMOOTH);
		bindTexture(ResourceManager.dieselgen_tex);
		ResourceManager.dieselgen.renderPart("Generator");

		if(tile.hasAcceptableFuel() && tile.tank.getFluidAmount() > 0) {
			double swingSide = Math.sin(System.currentTimeMillis() / 50D) * 0.005;
			double swingFront = Math.sin(System.currentTimeMillis() / 25D) * 0.005;
			GlStateManager.translate(swingFront, 0, swingSide);
		}

		ResourceManager.dieselgen.renderPart("Engine");
		GlStateManager.shadeModel(GL11.GL_FLAT);

		GlStateManager.popMatrix();
	}
}
