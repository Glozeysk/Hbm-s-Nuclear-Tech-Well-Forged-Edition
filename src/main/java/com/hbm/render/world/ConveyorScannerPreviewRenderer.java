package com.hbm.render.world;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.network.conveyor.block.BlockConveyor;
import com.hbm.blocks.network.conveyor.block.BlockConveyorChute;
import com.hbm.blocks.network.conveyor.block.BlockConveyorScanner;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class ConveyorScannerPreviewRenderer {

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.player;
        World world = mc.world;
        if(player == null || world == null || mc.currentScreen != null || mc.gameSettings.hideGUI) return;

        ItemStack held = getHeldScanner(player);
        if(held.isEmpty()) return;

        RayTraceResult mop = mc.objectMouseOver;
        if(mop == null || mop.typeOfHit != RayTraceResult.Type.BLOCK || mop.getBlockPos() == null) return;

        BlockPos conveyorPos = mop.getBlockPos();
        if(!world.isBlockLoaded(conveyorPos)) return;

        IBlockState conveyorState = world.getBlockState(conveyorPos);
        Block conveyorBlock = conveyorState.getBlock();
        if(!(conveyorBlock instanceof BlockConveyor) || conveyorBlock instanceof BlockConveyorChute) return;

        BlockConveyor conveyor = (BlockConveyor) conveyorBlock;
        EnumFacing moveDir = conveyor.getLaneFacing(world, conveyorPos);
        Vec3d hitVec = mop.hitVec != null ? mop.hitVec : new Vec3d(conveyorPos.getX() + 0.5D, conveyorPos.getY() + 0.25D, conveyorPos.getZ() + 0.5D);
        int slot = BlockConveyorScanner.getSlotForHit(world, conveyor, conveyorPos, hitVec);

        BlockPos scannerPos = conveyorPos.up();
        IBlockState scannerExisting = world.getBlockState(scannerPos);
        boolean hasSpace = scannerExisting.getBlock().isReplaceable(world, scannerPos);
        boolean canEdit = player.canPlayerEdit(scannerPos, mop.sideHit, held);
        boolean valid = hasSpace && canEdit && ModBlocks.conveyor_scanner.canPlaceBlockAt(world, scannerPos);

        IBlockState scannerState = ModBlocks.conveyor_scanner.getDefaultState()
                .withProperty(BlockConveyorScanner.FACING, conveyorState.getValue(BlockConveyor.FACING))
                .withProperty(BlockConveyorScanner.POSITION, slot);

        Entity view = mc.getRenderViewEntity();
        double viewX = view.lastTickPosX + (view.posX - view.lastTickPosX) * (double) event.getPartialTicks();
        double viewY = view.lastTickPosY + (view.posY - view.lastTickPosY) * (double) event.getPartialTicks();
        double viewZ = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * (double) event.getPartialTicks();

        renderMarkers(world, conveyor, conveyorPos, moveDir, slot, event.getPartialTicks(), viewX, viewY, viewZ);
        if(hasSpace) {
            renderGhost(world, scannerState, scannerPos, valid, event.getPartialTicks(), viewX, viewY, viewZ);
        }
    }

    private static ItemStack getHeldScanner(EntityPlayer player) {
        ItemStack main = player.getHeldItem(EnumHand.MAIN_HAND);
        if(isScannerItem(main)) return main;
        ItemStack off = player.getHeldItem(EnumHand.OFF_HAND);
        if(isScannerItem(off)) return off;
        return ItemStack.EMPTY;
    }

    private static boolean isScannerItem(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof ItemBlock
                && ((ItemBlock) stack.getItem()).getBlock() == ModBlocks.conveyor_scanner;
    }

    private static void renderMarkers(World world, BlockConveyor conveyor, BlockPos conveyorPos,
            EnumFacing moveDir, int selected, float partialTicks,
            double viewX, double viewY, double viewZ) {
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buffer = tess.getBuffer();

        GlStateManager.pushMatrix();
        try {
            GlStateManager.translate(-viewX, -viewY, -viewZ);
            GlStateManager.disableTexture2D();
            GlStateManager.disableLighting();
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                    GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                    GlStateManager.DestFactor.ZERO);
            GlStateManager.depthMask(false);

            buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
            for(int i = 0; i < 4; i++) {
                Vec3d point = conveyor.getWorldPosition(conveyorPos, moveDir, 0.0D, (i + 0.5D) * 0.25D);
                boolean current = i == selected;
                double half = current ? 0.075D : 0.045D;
                double y = point.y + 0.03D;
                int r = 255;
                int g = current ? 225 : 70;
                int b = current ? 60 : 30;
                int a = current ? 255 : 145;

                buffer.pos(point.x - half, y, point.z - half).color(r, g, b, a).endVertex();
                buffer.pos(point.x - half, y, point.z + half).color(r, g, b, a).endVertex();
                buffer.pos(point.x + half, y, point.z + half).color(r, g, b, a).endVertex();
                buffer.pos(point.x + half, y, point.z - half).color(r, g, b, a).endVertex();
            }
            tess.draw();
        } finally {
            GlStateManager.depthMask(true);
            GlStateManager.disableBlend();
            GlStateManager.enableTexture2D();
            GlStateManager.enableLighting();
            GlStateManager.popMatrix();
        }
    }

    private static void renderGhost(World world, IBlockState state, BlockPos pos, boolean valid,
            float partialTicks, double viewX, double viewY, double viewZ) {
        Minecraft mc = Minecraft.getMinecraft();
        int previousProgram = ShaderCompatibility.beginFixedFunction();
        GlStateManager.pushMatrix();
        try {
            GlStateManager.translate(-viewX, -viewY, -viewZ);
            mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);

            float pulse = MultiblockPlacementBoundary.getPulse();
            float red = (valid ? 0.25F : 1.0F) * pulse;
            float green = (valid ? 1.0F : 0.15F) * pulse;
            float blue = (valid ? 0.25F : 0.15F) * pulse;

            GlStateManager.enableBlend();
            GlStateManager.enableAlpha();
            GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1F);
            GlStateManager.depthMask(true);
            GlStateManager.disableCull();
            GlStateManager.disableLighting();
            mc.entityRenderer.enableLightmap();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
            GL14.glBlendColor(red, green, blue, 1.0F);
            GlStateManager.tryBlendFuncSeparate(
                    GlStateManager.SourceFactor.CONSTANT_COLOR, GlStateManager.DestFactor.ONE_MINUS_CONSTANT_ALPHA,
                    GlStateManager.SourceFactor.CONSTANT_ALPHA, GlStateManager.DestFactor.ONE_MINUS_CONSTANT_ALPHA);
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

            IBakedModel model = mc.getBlockRendererDispatcher().getModelForState(state);
            BufferBuilder buffer = Tessellator.getInstance().getBuffer();
            buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.BLOCK);
            mc.getBlockRendererDispatcher().getBlockModelRenderer().renderModel(world, model, state, pos, buffer, false);
            Tessellator.getInstance().draw();
        } catch(Throwable ignored) {
        } finally {
            mc.entityRenderer.disableLightmap();
            GL14.glBlendColor(1.0F, 1.0F, 1.0F, 1.0F);
            GlStateManager.tryBlendFuncSeparate(
                    GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            GlStateManager.enableCull();
            GlStateManager.depthMask(true);
            GlStateManager.popMatrix();
            ShaderCompatibility.endFixedFunction(previousProgram);
        }
    }
}
