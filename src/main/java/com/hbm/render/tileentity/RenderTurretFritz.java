package com.hbm.render.tileentity;

import java.awt.Color;

import org.lwjgl.opengl.GL11;

import com.hbm.forgefluid.ModForgeFluids;
import com.hbm.main.ResourceManager;
import com.hbm.tileentity.turret.TileEntityTurretFritz;

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fluids.FluidStack;

public class RenderTurretFritz extends RenderTurretBase<TileEntityTurretFritz> {

	private static final double WINDOW_X0 = -1.9375D;
	private static final double WINDOW_X1 = -1.0625D;
	private static final double WINDOW_Y0 = 1.3125D;
	private static final double WINDOW_Y1 = 1.5625D;
	private static final double WINDOW_Z = 0.251D;
	private static final double WINDOW_FRAME = 0.015625D;

	@Override
	public void render(TileEntityTurretFritz turret, double x, double y, double z, float partialTicks, int destroyStage, float alpha){
		Vec3d pos = turret.getHorizontalOffset();

		GL11.glPushMatrix();
		GL11.glTranslated(x + pos.x, y, z + pos.z);
		GlStateManager.enableLighting();
		GlStateManager.enableCull();
		GlStateManager.shadeModel(GL11.GL_SMOOTH);
		
		this.renderConnectors(turret, true, true, turret.tank.getFluid() == null ? null : turret.tank.getFluid().getFluid());

		bindTexture(ResourceManager.turret_base_tex);
		ResourceManager.turret_chekhov.renderPart("Base");
		double yaw = -Math.toDegrees(turret.lastRotationYaw + (turret.rotationYaw - turret.lastRotationYaw) * partialTicks) - 90D;
		double pitch = Math.toDegrees(turret.lastRotationPitch + (turret.rotationPitch - turret.lastRotationPitch) * partialTicks);
		
		GL11.glRotated(yaw, 0, 1, 0);
		bindTexture(ResourceManager.turret_carriage_tex);
		ResourceManager.turret_chekhov.renderPart("Carriage");
		
		GL11.glTranslated(0, 1.5, 0);
		GL11.glRotated(pitch, 0, 0, 1);
		GL11.glTranslated(0, -1.5, 0);
		bindTexture(ResourceManager.turret_fritz_tex);
		ResourceManager.turret_fritz.renderPart("Gun");

		renderTankWindow(turret);
		GlStateManager.shadeModel(GL11.GL_FLAT);
		GL11.glPopMatrix();
	}

	private static void renderTankWindow(TileEntityTurretFritz turret) {
		FluidStack fluidStack = turret.tank.getFluid();
		float fill = 0F;
		float r = 1F, g = 1F, b = 1F;

		if(fluidStack != null) {
			fill = MathHelper.clamp((float)fluidStack.amount / (float)turret.tank.getCapacity(), 0F, 1F);
			int color = ModForgeFluids.getFluidColor(fluidStack.getFluid());
			if(color == 0) color = 0xFFFFFF;
			Color fluidColor = new Color(color);
			r = fluidColor.getRed() / 255F;
			g = fluidColor.getGreen() / 255F;
			b = fluidColor.getBlue() / 255F;
		}

		renderTankWindow(fill, r, g, b);
	}

	public static void renderTankWindow(float fill, float r, float g, float b) {
		GlStateManager.disableTexture2D();
		GlStateManager.disableLighting();
		GlStateManager.disableCull();
		GlStateManager.enableBlend();
		GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
		GlStateManager.alphaFunc(GL11.GL_GREATER, 0.0F);
		GlStateManager.depthMask(false);

		Tessellator tessellator = Tessellator.getInstance();
		BufferBuilder buf = tessellator.getBuffer();
		buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);

		renderWindowSide(buf, 1D, fill, r, g, b);
		renderWindowSide(buf, -1D, fill, r, g, b);

		tessellator.draw();

		GlStateManager.depthMask(true);
		GlStateManager.color(1F, 1F, 1F, 1F);
		GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1F);
		GlStateManager.disableBlend();
		GlStateManager.enableCull();
		GlStateManager.enableLighting();
		GlStateManager.enableTexture2D();
	}

	private static void renderWindowSide(BufferBuilder buf, double side, float fill, float r, float g, float b) {
		double x0 = WINDOW_X0;
		double x1 = WINDOW_X1;
		double y0 = WINDOW_Y0;
		double y1 = WINDOW_Y1;
		double ix0 = x0 + WINDOW_FRAME;
		double ix1 = x1 - WINDOW_FRAME;
		double iy0 = y0 + WINDOW_FRAME;
		double iy1 = y1 - WINDOW_FRAME;
		double z = WINDOW_Z * side;

		// steel frame
		addQuad(buf, x0, y0, x1, y1, z, 0.16F, 0.18F, 0.21F, 1F);
		// dark empty interior
		addQuad(buf, ix0, iy0, ix1, iy1, z + 0.0002D * side, 0.03F, 0.05F, 0.07F, 1F);

		fill = MathHelper.clamp(fill, 0F, 1F);
		if(fill > 0F) {
			double fluidTop = iy0 + (iy1 - iy0) * fill;
			addQuad(buf, ix0, iy0, ix1, fluidTop, z + 0.0004D * side, r, g, b, 1F);
			double lineHeight = 0.0125D;
			double lineY = Math.min(iy1, fluidTop + lineHeight);
			addQuad(buf, ix0, fluidTop, ix1, lineY, z + 0.0005D * side,
					Math.min(1F, r * 1.25F + 0.05F), Math.min(1F, g * 1.25F + 0.05F), Math.min(1F, b * 1.25F + 0.05F), 1F);
		}

		// vanilla-style glass tint and highlight
		addQuad(buf, ix0, iy0, ix1, iy1, z + 0.0007D * side, 0.75F, 1F, 1F, 0.15F);
		addQuad(buf, ix0 + 0.025D, iy0 + 0.0125D, ix0 + 0.042D, iy1 - 0.0125D, z + 0.0008D * side, 1F, 1F, 1F, 0.10F);
	}

	private static void addQuad(BufferBuilder buf, double x0, double y0, double x1, double y1, double z, float r, float g, float b, float a) {
		buf.pos(x0, y0, z).color(r, g, b, a).endVertex();
		buf.pos(x1, y0, z).color(r, g, b, a).endVertex();
		buf.pos(x1, y1, z).color(r, g, b, a).endVertex();
		buf.pos(x0, y1, z).color(r, g, b, a).endVertex();
	}
}
