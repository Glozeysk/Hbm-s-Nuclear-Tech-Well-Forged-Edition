package com.hbm.render.tileentity;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.lwjgl.opengl.GL11;

import com.hbm.lib.RefStrings;
import com.hbm.tileentity.network.TileEntityCraneRouter;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.block.model.ItemOverrideList;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;

/**
 * Draws the configured input side with the crane output-side texture and adds a
 * coloured frame to configured outputs. Input faces are rendered through
 * {@link net.minecraft.client.renderer.BlockModelRenderer} so they receive the
 * same world lighting and ambient occlusion as the block model itself.
 */
public class RenderCraneRouter extends TileEntitySpecialRenderer<TileEntityCraneRouter> {

    private static final EnumFacing[] SIDE_DIRS = {
            EnumFacing.NORTH, EnumFacing.UP, EnumFacing.EAST,
            EnumFacing.SOUTH, EnumFacing.DOWN, EnumFacing.WEST
    };

    /** One transparent frame overlay per world direction, matching the router's colour palette. */
    private static final ResourceLocation[] OUTPUT_TEXTURES = {
            tex("crane_router_out_north"),
            tex("crane_router_out_up"),
            tex("crane_router_out_east"),
            tex("crane_router_out_south"),
            tex("crane_router_out_down"),
            tex("crane_router_out_west")
    };

    private static final String INPUT_SPRITE = "hbm:blocks/crane_side_out";

    /** Small outward offset so the overlay never z-fights with the block model. */
    private static final float OFFSET = 0.002F;

    private static Map<EnumFacing, BakedQuad> inputQuads;
    private static TextureAtlasSprite cachedInputSprite;
    private static IBakedModel cachedBaseModel;

    private static ResourceLocation tex(String name) {
        return new ResourceLocation(RefStrings.MODID + ":textures/blocks/" + name + ".png");
    }

    @Override
    public void render(TileEntityCraneRouter te, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
        if(te.modes == null) return;

        renderInputFaces(te, x, y, z);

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
        // The output marker is meant to be a readable, bright indicator.
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);

        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();

        for(int i = 0; i < 6; i++) {
            if(te.modes[i] != TileEntityCraneRouter.MODE_OUTPUT) continue;

            bindTexture(OUTPUT_TEXTURES[i]);
            buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
            addFace(buffer, SIDE_DIRS[i]);
            tessellator.draw();
        }

        GlStateManager.enableCull();
        GlStateManager.enableLighting();
        GlStateManager.disableBlend();
        GlStateManager.depthMask(true);
        GlStateManager.popMatrix();
    }

    /**
     * Renders the input texture as a real block-model quad, so the normal world
     * lightmap, face shading and ambient occlusion are applied by BlockModelRenderer.
     */
    private void renderInputFaces(TileEntityCraneRouter te, double x, double y, double z) {
        boolean hasInput = false;
        for(int i = 0; i < 6; i++) {
            if(te.modes[i] == TileEntityCraneRouter.MODE_INPUT) {
                hasInput = true;
                break;
            }
        }
        if(!hasInput) return;

        IBlockState state = te.getWorld().getBlockState(te.getPos());
        Map<EnumFacing, BakedQuad> quads = getInputQuads(state);
        if(quads.isEmpty()) return;

        int[] modes = new int[6];
        for(int i = 0; i < 6; i++) {
            modes[indexForSide(SIDE_DIRS[i])] = te.modes[i];
        }

        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        GlStateManager.disableLighting();
        GlStateManager.disableBlend();
        GlStateManager.enableCull();
        GlStateManager.enableTexture2D();
        GlStateManager.depthMask(false);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

        Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);

        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.BLOCK);
        Minecraft.getMinecraft().getBlockRendererDispatcher().getBlockModelRenderer().renderModel(
                te.getWorld(), new InputOverlayModel(quads, modes, cachedBaseModel), state, te.getPos(), buffer, false);
        tessellator.draw();

        GlStateManager.depthMask(true);
        GlStateManager.enableLighting();
        GlStateManager.enableBlend();
        GlStateManager.popMatrix();
    }

    private static Map<EnumFacing, BakedQuad> getInputQuads(IBlockState state) {
        TextureAtlasSprite sprite = Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(INPUT_SPRITE);
        if(sprite == null) return Collections.emptyMap();

        IBakedModel base = Minecraft.getMinecraft().getBlockRendererDispatcher().getBlockModelShapes().getModelForState(state);
        if(base == null) return Collections.emptyMap();

        if(inputQuads != null && sprite == cachedInputSprite && base == cachedBaseModel) {
            return inputQuads;
        }

        Map<EnumFacing, BakedQuad> result = new EnumMap<>(EnumFacing.class);

        for(EnumFacing side : EnumFacing.values()) {
            BakedQuad quad = findQuad(base, state, side);
            if(quad != null) {
                result.put(side, remapQuad(quad, side, sprite));
            }
        }

        cachedInputSprite = sprite;
        cachedBaseModel = base;
        inputQuads = result;
        return result;
    }

    private static BakedQuad findQuad(IBakedModel model, IBlockState state, EnumFacing side) {
        List<BakedQuad> quads = model.getQuads(state, side, 0L);
        if(quads != null && !quads.isEmpty()) return quads.get(0);

        // Some models put their faces into the general quad list instead.
        quads = model.getQuads(state, null, 0L);
        if(quads != null) {
            for(BakedQuad quad : quads) {
                if(quad.getFace() == side) return quad;
            }
        }
        return null;
    }

    /**
     * Copies a model quad into the BLOCK vertex format used by BlockModelRenderer,
     * offsets it outwards and remaps its UVs to the input sprite.
     */
    private static BakedQuad remapQuad(BakedQuad quad, EnumFacing side, TextureAtlasSprite outSprite) {
        int[] source = quad.getVertexData();
        VertexFormat sourceFormat = quad.getFormat();
        int sourceVertexSize = sourceFormat.getIntegerSize();
        // getUvOffsetById/getColorOffset return byte offsets; vertex data is indexed in ints.
        int sourceUvOffset = sourceFormat.hasUvOffset(0) ? sourceFormat.getUvOffsetById(0) / 4 : 4;
        int sourceColorOffset = sourceFormat.hasColor() ? sourceFormat.getColorOffset() / 4 : -1;

        int targetVertexSize = DefaultVertexFormats.BLOCK.getIntegerSize();
        int[] data = new int[4 * targetVertexSize];

        TextureAtlasSprite inSprite = quad.getSprite();
        float inMinU = inSprite.getMinU();
        float inRangeU = inSprite.getMaxU() - inMinU;
        float inMinV = inSprite.getMinV();
        float inRangeV = inSprite.getMaxV() - inMinV;
        float outMinU = outSprite.getMinU();
        float outRangeU = outSprite.getMaxU() - outMinU;
        float outMinV = outSprite.getMinV();
        float outRangeV = outSprite.getMaxV() - outMinV;

        for(int vertex = 0; vertex < 4; vertex++) {
            int sourceBase = vertex * sourceVertexSize;
            int targetBase = vertex * targetVertexSize;

            float px = Float.intBitsToFloat(source[sourceBase]);
            float py = Float.intBitsToFloat(source[sourceBase + 1]);
            float pz = Float.intBitsToFloat(source[sourceBase + 2]);
            data[targetBase] = Float.floatToRawIntBits(px + side.getXOffset() * OFFSET);
            data[targetBase + 1] = Float.floatToRawIntBits(py + side.getYOffset() * OFFSET);
            data[targetBase + 2] = Float.floatToRawIntBits(pz + side.getZOffset() * OFFSET);

            data[targetBase + 3] = sourceColorOffset >= 0 ? source[sourceBase + sourceColorOffset] : 0xFFFFFFFF;

            float u = Float.intBitsToFloat(source[sourceBase + sourceUvOffset]);
            float v = Float.intBitsToFloat(source[sourceBase + sourceUvOffset + 1]);
            float newU = inRangeU > 0.0F ? outMinU + (u - inMinU) / inRangeU * outRangeU : outMinU;
            float newV = inRangeV > 0.0F ? outMinV + (v - inMinV) / inRangeV * outRangeV : outMinV;
            data[targetBase + 4] = Float.floatToRawIntBits(newU);
            data[targetBase + 5] = Float.floatToRawIntBits(newV);
            // BlockModelRenderer fills the lightmap (two shorts) itself.
            data[targetBase + 6] = 0;
        }

        return new BakedQuad(data, quad.getTintIndex(), side, outSprite,
                quad.shouldApplyDiffuseLighting(), DefaultVertexFormats.BLOCK);
    }

    private static int indexForSide(EnumFacing side) {
        for(int i = 0; i < SIDE_DIRS.length; i++) {
            if(SIDE_DIRS[i] == side) return i;
        }
        return 0;
    }

    private static class InputOverlayModel implements IBakedModel {
        private final Map<EnumFacing, BakedQuad> quads;
        private final int[] modes;
        private final IBakedModel base;

        private InputOverlayModel(Map<EnumFacing, BakedQuad> quads, int[] modes, IBakedModel base) {
            this.quads = quads;
            this.modes = modes;
            this.base = base;
        }

        @Override
        public List<BakedQuad> getQuads(IBlockState state, EnumFacing side, long rand) {
            if(side == null) return Collections.emptyList();

            int index = indexForSide(side);
            if(modes[index] != TileEntityCraneRouter.MODE_INPUT) return Collections.emptyList();

            BakedQuad quad = quads.get(side);
            return quad == null ? Collections.emptyList() : Collections.singletonList(quad);
        }

        @Override
        public boolean isAmbientOcclusion() {
            return true;
        }

        @Override
        public boolean isGui3d() {
            return false;
        }

        @Override
        public boolean isBuiltInRenderer() {
            return false;
        }

        @Override
        public TextureAtlasSprite getParticleTexture() {
            return base != null ? base.getParticleTexture() : Minecraft.getMinecraft().getTextureMapBlocks().getMissingSprite();
        }

        @Override
        public ItemCameraTransforms getItemCameraTransforms() {
            return base != null ? base.getItemCameraTransforms() : ItemCameraTransforms.DEFAULT;
        }

        @Override
        public ItemOverrideList getOverrides() {
            return base != null ? base.getOverrides() : ItemOverrideList.NONE;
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
