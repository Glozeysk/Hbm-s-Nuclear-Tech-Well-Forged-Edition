package com.hbm.render.tileentity;

import org.lwjgl.opengl.GL11;

import com.hbm.lib.RefStrings;
import com.hbm.tileentity.network.TileEntityCraneRouter;

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;

/**
 * Overlays a coloured frame on every side of the router that is configured as
 * an output, and the crane output-side texture on every side configured as an
 * input. The output frames are transparent in the middle, so the block's default
 * per-side textures stay visible. Disabled sides get no overlay at all.
 */
public class RenderCraneRouter extends TileEntitySpecialRenderer<TileEntityCraneRouter> {

    private static final EnumFacing[] SIDE_DIRS = {
            EnumFacing.NORTH, EnumFacing.UP, EnumFacing.EAST,
            EnumFacing.SOUTH, EnumFacing.DOWN, EnumFacing.WEST
    };

    /** Opaque side texture used to mark manually/auto-detected input faces. */
    private static final ResourceLocation INPUT_TEXTURE = tex("crane_side_out");

    /** One transparent frame overlay per world direction, matching the router's colour palette. */
    private static final ResourceLocation[] OUTPUT_TEXTURES = {
            tex("crane_router_out_north"),
            tex("crane_router_out_up"),
            tex("crane_router_out_east"),
            tex("crane_router_out_south"),
            tex("crane_router_out_down"),
            tex("crane_router_out_west")
    };

    /** Small outward offset so the overlay never z-fights with the block model. */
    private static final float OFFSET = 0.002F;
    /** Keep the overlay readable even when the router itself is in a fully unlit spot. */
    private static final int MIN_LIGHT = 120;

    private static ResourceLocation tex(String name) {
        return new ResourceLocation(RefStrings.MODID + ":textures/blocks/" + name + ".png");
    }

    @Override
    public void render(TileEntityCraneRouter te, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
        if(te.modes == null) return;

        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        // The frame is an overlay; transparent pixels must not write depth.
        GlStateManager.depthMask(false);

        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();

        // Use the world light at the router for every overlay, and apply the
        // same per-face shade as a normal block model. This keeps the input
        // texture and output frames integrated with the surrounding block.
        int packedLight = te.getWorld().getCombinedLight(te.getPos(), 0);
        int blockLight = Math.max(MIN_LIGHT, packedLight & 0xFFFF);
        int skyLight = Math.max(MIN_LIGHT, packedLight >> 16);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, blockLight, skyLight);

        bindTexture(INPUT_TEXTURE);
        for(int i = 0; i < 6; i++) {
            if(te.modes[i] != TileEntityCraneRouter.MODE_INPUT) continue;

            float shade = faceShade(SIDE_DIRS[i]);
            GlStateManager.color(shade, shade, shade, 1.0F);
            buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
            addFace(buffer, SIDE_DIRS[i]);
            tessellator.draw();
        }

        for(int i = 0; i < 6; i++) {
            if(te.modes[i] != TileEntityCraneRouter.MODE_OUTPUT) continue;

            float shade = faceShade(SIDE_DIRS[i]);
            GlStateManager.color(shade, shade, shade, 1.0F);
            bindTexture(OUTPUT_TEXTURES[i]);
            buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
            addFace(buffer, SIDE_DIRS[i]);
            tessellator.draw();
        }

        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

        GlStateManager.enableCull();
        GlStateManager.enableLighting();
        GlStateManager.disableBlend();
        GlStateManager.depthMask(true);
        GlStateManager.popMatrix();
    }

    /** Vanilla block-model face brightness values. */
    private static float faceShade(EnumFacing side) {
        switch(side) {
        case DOWN: return 0.5F;
        case UP: return 1.0F;
        case NORTH:
        case SOUTH: return 0.8F;
        case WEST:
        case EAST: return 0.6F;
        default: return 1.0F;
        }
    }

    /** Adds a full 1x1 quad for the given world facing, using standard block UVs. */
    private void addFace(BufferBuilder buffer, EnumFacing side) {
        float o = OFFSET;
        float min = 0.0F - o;
        float max = 1.0F + o;

        switch(side) {
        case NORTH:
            vertex(buffer, 0, 0, min, 0, 1);
            vertex(buffer, 0, 1, min, 0, 0);
            vertex(buffer, 1, 1, min, 1, 0);
            vertex(buffer, 1, 0, min, 1, 1);
            break;
        case SOUTH:
            vertex(buffer, 0, 0, max, 1, 1);
            vertex(buffer, 0, 1, max, 1, 0);
            vertex(buffer, 1, 1, max, 0, 0);
            vertex(buffer, 1, 0, max, 0, 1);
            break;
        case WEST:
            vertex(buffer, min, 0, 0, 1, 1);
            vertex(buffer, min, 0, 1, 0, 1);
            vertex(buffer, min, 1, 1, 0, 0);
            vertex(buffer, min, 1, 0, 1, 0);
            break;
        case EAST:
            vertex(buffer, max, 0, 0, 0, 1);
            vertex(buffer, max, 0, 1, 1, 1);
            vertex(buffer, max, 1, 1, 1, 0);
            vertex(buffer, max, 1, 0, 0, 0);
            break;
        case UP:
            vertex(buffer, 0, max, 0, 0, 1);
            vertex(buffer, 1, max, 0, 0, 0);
            vertex(buffer, 1, max, 1, 1, 0);
            vertex(buffer, 0, max, 1, 1, 1);
            break;
        case DOWN:
            vertex(buffer, 0, min, 0, 0, 0);
            vertex(buffer, 1, min, 0, 0, 1);
            vertex(buffer, 1, min, 1, 1, 1);
            vertex(buffer, 0, min, 1, 1, 0);
            break;
        }
    }

    private void vertex(BufferBuilder buffer, float x, float y, float z, float u, float v) {
        buffer.pos(x, y, z).tex(u, v).endVertex();
    }
}
