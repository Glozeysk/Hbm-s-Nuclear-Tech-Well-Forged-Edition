package com.hbm.render.tileentity;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.network.conveyor.BeltLane;
import com.hbm.blocks.network.conveyor.block.BlockConveyor;
import com.hbm.blocks.network.conveyor.block.BlockConveyorScanner;
import com.hbm.tileentity.network.TileEntityConveyorScanner;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

public class RenderConveyorScanner extends TileEntitySpecialRenderer<TileEntityConveyorScanner> {

    private static final ResourceLocation LAMP_OFF = new ResourceLocation("hbm", "textures/blocks/conveyor_scanner_lamp_off.png");
    private static final ResourceLocation LAMP_ON = new ResourceLocation("hbm", "textures/blocks/conveyor_scanner_lamp_on.png");

    @Override
    public void render(TileEntityConveyorScanner te, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
        if(te == null || te.getWorld() == null) return;
        BlockPos scannerPos = te.getPos();
        BlockPos conveyorPos = scannerPos.down();
        IBlockState below = te.getWorld().getBlockState(conveyorPos);
        if(!(below.getBlock() instanceof BlockConveyor)) return;
        IBlockState scannerState = te.getWorld().getBlockState(scannerPos);
        if(!(scannerState.getBlock() instanceof BlockConveyorScanner)) return;

        BlockConveyor conveyor = (BlockConveyor) below.getBlock();
        EnumFacing moveDir = conveyor.getLaneFacing(te.getWorld(), conveyorPos);
        int slot = scannerState.getValue(BlockConveyorScanner.POSITION) & 3;
        boolean powered = te.isPowered();

        double progress = (slot + 0.5D) * BeltLane.ITEM_LENGTH;
        Vec3d scanWorld = conveyor.getWorldPosition(conveyorPos, moveDir, 0.0D, progress);
        double cx = scanWorld.x - scannerPos.getX();
        double cz = scanWorld.z - scannerPos.getZ();
        double mx = moveDir.getXOffset();
        double mz = moveDir.getZOffset();
        EnumFacing right = moveDir.rotateY();
        double rx = right.getXOffset();
        double rz = right.getZOffset();

        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();

        GlStateManager.pushMatrix();
        try {
            GlStateManager.translate(x, y, z);
            GlStateManager.disableLighting();
            GlStateManager.enableBlend();
            GlStateManager.depthMask(false);
            GlStateManager.disableCull();
            GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                    GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                    GlStateManager.DestFactor.ZERO);

            // Red translucent laser curtain between the two posts (hidden while blinking after a pass).
            if(!powered) {
                GlStateManager.disableTexture2D();
                buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
                drawLaserWall(buf, te, partialTicks, cx, cz, mx, mz, rx, rz);
                tess.draw();
            }

            // Observer lamp on the outer side of both posts.
            GlStateManager.enableTexture2D();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            Minecraft.getMinecraft().getTextureManager().bindTexture(powered ? LAMP_ON : LAMP_OFF);
            buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
            drawLamp(buf, cx, cz, mx, mz, rx, rz, 0.5D);
            drawLamp(buf, cx, cz, mx, mz, rx, rz, -0.5D);
            tess.draw();
        } finally {
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            GlStateManager.enableCull();
            GlStateManager.depthMask(true);
            GlStateManager.disableBlend();
            GlStateManager.enableTexture2D();
            GlStateManager.enableLighting();
            GlStateManager.popMatrix();
        }
    }

    private static void drawLaserWall(BufferBuilder buf, TileEntityConveyorScanner te, float partialTicks,
            double cx, double cz, double mx, double mz, double rx, double rz) {
        double bottom = -0.6875D;
        double top = -0.0625D;
        double halfWidth = 0.25D;

        double lx = cx - rx * halfWidth;
        double lz = cz - rz * halfWidth;
        double ux = cx + rx * halfWidth;
        double uz = cz + rz * halfWidth;

        // main translucent red gradient (observer lamp red palette)
        buf.pos(lx, bottom, lz).color(255, 0, 3, 115).endVertex();
        buf.pos(ux, bottom, uz).color(255, 0, 3, 115).endVertex();
        buf.pos(ux, top, uz).color(212, 1, 2, 55).endVertex();
        buf.pos(lx, top, lz).color(212, 1, 2, 55).endVertex();

        // soft vertical glow bands
        double glowWidth = 0.035D;
        double gx = rx * glowWidth;
        double gz = rz * glowWidth;
        buf.pos(lx, bottom, lz).color(255, 0, 3, 150).endVertex();
        buf.pos(lx + gx, bottom, lz + gz).color(212, 1, 2, 60).endVertex();
        buf.pos(lx + gx, top, lz + gz).color(212, 1, 2, 30).endVertex();
        buf.pos(lx, top, lz).color(255, 0, 3, 150).endVertex();

        buf.pos(ux - gx, bottom, uz - gz).color(212, 1, 2, 60).endVertex();
        buf.pos(ux, bottom, uz).color(255, 0, 3, 150).endVertex();
        buf.pos(ux, top, uz).color(255, 0, 3, 150).endVertex();
        buf.pos(ux - gx, top, uz - gz).color(212, 1, 2, 30).endVertex();

        // moving brighter scan line
        double t = (te.getWorld().getTotalWorldTime() & 0xFFFF) + partialTicks;
        double phase = Math.sin(t * 0.16D) * 0.5D + 0.5D;
        double bandY = bottom + (top - bottom) * phase;
        double bandHalf = 0.022D;
        double by1 = Math.max(bottom, bandY - bandHalf);
        double by2 = Math.min(top, bandY + bandHalf);
        buf.pos(lx, by1, lz).color(255, 0, 3, 220).endVertex();
        buf.pos(ux, by1, uz).color(255, 0, 3, 220).endVertex();
        buf.pos(ux, by2, uz).color(255, 0, 3, 220).endVertex();
        buf.pos(lx, by2, lz).color(255, 0, 3, 220).endVertex();

        // thin top/bottom edges
        double edge = 0.008D;
        addEdge(buf, lx, lz, ux, uz, bottom, edge, 255, 0, 3, 220);
        addEdge(buf, lx, lz, ux, uz, top, edge, 212, 1, 2, 150);
    }

    private static void addEdge(BufferBuilder buf, double x1, double z1, double x2, double z2,
            double y, double thickness, int r, int g, int b, int a) {
        double y1 = y - thickness * 0.5D;
        double y2 = y + thickness * 0.5D;
        buf.pos(x1, y1, z1).color(r, g, b, a).endVertex();
        buf.pos(x2, y1, z2).color(r, g, b, a).endVertex();
        buf.pos(x2, y2, z2).color(r, g, b, a).endVertex();
        buf.pos(x1, y2, z1).color(r, g, b, a).endVertex();
    }

    private static void drawLamp(BufferBuilder buf, double cx, double cz, double mx, double mz,
            double rx, double rz, double lateral) {
        double outward = lateral > 0.0D ? 0.006D : -0.006D;
        double x0 = cx + rx * (lateral + outward);
        double z0 = cz + rz * (lateral + outward);
        double halfDepth = 0.0625D;
        double x1 = x0 - mx * halfDepth;
        double z1 = z0 - mz * halfDepth;
        double x2 = x0 + mx * halfDepth;
        double z2 = z0 + mz * halfDepth;
        double y1 = -0.4375D;
        double y2 = -0.3125D;
        // observer_back.png lamp core: pixels 7..8, 7..8 (2x2 px)
        float u1 = 7.0F / 16.0F;
        float u2 = 9.0F / 16.0F;
        float v1 = 7.0F / 16.0F;
        float v2 = 9.0F / 16.0F;

        buf.pos(x1, y1, z1).tex(u1, v2).color(255, 255, 255, 255).endVertex();
        buf.pos(x2, y1, z2).tex(u2, v2).color(255, 255, 255, 255).endVertex();
        buf.pos(x2, y2, z2).tex(u2, v1).color(255, 255, 255, 255).endVertex();
        buf.pos(x1, y2, z1).tex(u1, v1).color(255, 255, 255, 255).endVertex();
    }
}
