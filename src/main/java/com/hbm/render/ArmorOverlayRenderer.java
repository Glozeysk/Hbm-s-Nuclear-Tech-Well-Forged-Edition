package com.hbm.render;

import java.util.Locale;

import org.lwjgl.opengl.GL11;

import com.hbm.items.armor.ArmorFSBPowered;
import com.hbm.items.gear.ArmorFSB;
import com.hbm.lib.RefStrings;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Small edge-only helmet overlay. The texture is transparent in the centre and
 * only darkens the outer screen border, so it does not obstruct gameplay.
 */
@SideOnly(Side.CLIENT)
public final class ArmorOverlayRenderer {

	private static final ResourceLocation EDGE = new ResourceLocation(RefStrings.MODID, "textures/misc/overlay_armor_edge.png");

	private ArmorOverlayRenderer() {
	}

	public static void render(ItemStack stack, EntityPlayer player, ScaledResolution resolution, float partialTicks) {
		if(stack.isEmpty()) {
			return;
		}

		float[] color = getColor(stack);
		GlStateManager.disableDepth();
		GlStateManager.depthMask(false);
		GlStateManager.enableBlend();
		GlStateManager.tryBlendFuncSeparate(
				GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
				GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
		GlStateManager.disableAlpha();
		GlStateManager.color(color[0], color[1], color[2], 0.7F);
		Minecraft.getMinecraft().getTextureManager().bindTexture(EDGE);

		Tessellator tessellator = Tessellator.getInstance();
		tessellator.getBuffer().begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
		tessellator.getBuffer().pos(0.0D, resolution.getScaledHeight(), -90.0D).tex(0.0D, 1.0D).endVertex();
		tessellator.getBuffer().pos(resolution.getScaledWidth(), resolution.getScaledHeight(), -90.0D).tex(1.0D, 1.0D).endVertex();
		tessellator.getBuffer().pos(resolution.getScaledWidth(), 0.0D, -90.0D).tex(1.0D, 0.0D).endVertex();
		tessellator.getBuffer().pos(0.0D, 0.0D, -90.0D).tex(0.0D, 0.0D).endVertex();
		tessellator.draw();

		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
		GlStateManager.depthMask(true);
		GlStateManager.enableDepth();
		GlStateManager.enableAlpha();
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
	}

	/** Returns the RGB colour used for this armor's overlay, without alpha. */
	public static float[] getOverlayColor(ItemStack stack) {
		if(stack.isEmpty()) {
			return new float[] { 1.0F, 1.0F, 1.0F };
		}
		return getColor(stack);
	}

	private static float[] getColor(ItemStack stack) {		String name = stack.getItem().getRegistryName() == null ? "" : stack.getItem().getRegistryName().getPath().toLowerCase(Locale.ROOT);
		float[] base;

		if(name.startsWith("t45")) base = fromHex(0x303030);
		else if(name.startsWith("t51")) base = fromHex(0x040404);
		else if(name.startsWith("ajr")) base = fromHex(0x223131);
		else if(name.startsWith("hev")) base = fromHex(0x512E13);
		else if(name.startsWith("rpa")) base = fromHex(0xDD942F);
		else if(name.startsWith("fau")) base = fromHex(0x000000);
		else if(name.startsWith("dns") || name.contains("dnt")) base = fromHex(0x00FFFF);
		else if(stack.getItem() instanceof ArmorFSB && ((ArmorFSB) stack.getItem()).fireproof) base = new float[] { 1.0F, 0.55F, 0.15F };
		else if(name.contains("hazmat")) base = new float[] { 1.0F, 0.9F, 0.35F };
		else if(stack.getItem() instanceof ArmorFSB && (((ArmorFSB) stack.getItem()).isHardLanding()
				|| stack.getItem() instanceof ArmorFSBPowered)) base = new float[] { 0.6F, 0.78F, 1.0F };
		else {
			int hash = name.hashCode();
			float hue = ((hash >>> 8) & 0xFF) / 255.0F;
			base = hueToRgb(hue);
		}

		return desaturate(base, 0.75F);
	}

	private static float[] desaturate(float[] rgb, float keep) {
		float average = (rgb[0] + rgb[1] + rgb[2]) / 3.0F;
		return new float[] {
				average + (rgb[0] - average) * keep,
				average + (rgb[1] - average) * keep,
				average + (rgb[2] - average) * keep
		};
	}

	private static float[] fromHex(int color) {
		return new float[] {
				((color >> 16) & 0xFF) / 255.0F,
				((color >> 8) & 0xFF) / 255.0F,
				(color & 0xFF) / 255.0F
		};
	}

	private static float[] hueToRgb(float h) {
		float h6 = h * 6.0F;
		int i = (int) Math.floor(h6);
		float f = h6 - i;
		float q = 1.0F - f;
		float t = f;

		switch(i % 6) {
		case 0: return new float[] { 1.0F, t, 0.0F };
		case 1: return new float[] { q, 1.0F, 0.0F };
		case 2: return new float[] { 0.0F, 1.0F, t };
		case 3: return new float[] { 0.0F, q, 1.0F };
		case 4: return new float[] { t, 0.0F, 1.0F };
		default: return new float[] { 1.0F, 0.0F, q };
		}
	}
}
