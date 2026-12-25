package com.hbm.render.tileentity.conveyor;

import com.hbm.blocks.network.conveyor.block.BlockConveyor;
import com.hbm.blocks.network.conveyor.block.BlockConveyorChute;
import com.hbm.blocks.network.conveyor.BeltItemData;
import com.hbm.blocks.network.conveyor.ClientBeltItem;
import com.hbm.blocks.network.conveyor.ClientBeltManager;
import com.hbm.blocks.network.conveyor.ClientBeltSegment;
import com.hbm.blocks.network.conveyor.ConveyorRoute;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;

import java.util.List;

@Mod.EventBusSubscriber(Side.CLIENT)
public class ConveyorVisualRenderer {

    @SubscribeEvent
    @SideOnly(Side.CLIENT)
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null || mc.isGamePaused()) return;
        ClientBeltManager.get().tick();
    }

    @SubscribeEvent
    @SideOnly(Side.CLIENT)
    public static void onRenderWorld(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.player;
        World world = mc.world;
        if (world == null || player == null) return;

        List<ClientBeltSegment> segments = ClientBeltManager.get().getAllSegments();
        if (segments.isEmpty()) return;

        float pt = event.getPartialTicks();
        double camX = player.lastTickPosX + (player.posX - player.lastTickPosX) * pt;
        double camY = player.lastTickPosY + (player.posY - player.lastTickPosY) * pt;
        double camZ = player.lastTickPosZ + (player.posZ - player.lastTickPosZ) * pt;

        GlStateManager.pushMatrix();
        GlStateManager.translate(-camX, -camY, -camZ);

        // Ghost items must follow the world light, not the bright "inventory" light.
        // They are lit by the world lightmap.
        GlStateManager.disableLighting();

        GlStateManager.enableRescaleNormal();
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);
        GlStateManager.disableBlend();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableAlpha();
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1F);

        mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);

        // RenderWorldLastEvent runs after the world pass, where the lightmap is
        // normally disabled. Re-enable it so each item is lit by the world.
        mc.entityRenderer.enableLightmap();

        for (ClientBeltSegment segment : segments) {
            List<ClientBeltItem> items = segment.getAllItems();
            if (items.isEmpty()) continue;

            List<BlockPos> blocks = segment.blocks;
            EnumFacing facing = segment.direction;
            boolean isDouble = segment.laneCount > 1;

            for (ClientBeltItem item : items) {
                if (item.stack.isEmpty()) continue;

                double interpProgress = item.getInterpolatedProgress(pt);

                int blockIndex = (int) Math.floor(interpProgress);
                if (blockIndex < 0) blockIndex = 0;
                if (blockIndex >= blocks.size()) blockIndex = blocks.size() - 1;

                double localProgress = interpProgress - blockIndex;
                BlockPos blockPos = blocks.get(blockIndex);

                if (!world.isBlockLoaded(blockPos)) continue;

                Block block = world.getBlockState(blockPos).getBlock();
                Vec3d wp;
                float targetYaw;

                if (segment.isVertical) {
                    if (!(block instanceof BlockConveyorChute)) continue;
                    double itemY;
                    if (blockIndex >= blocks.size() - 1) {
                        itemY = blockPos.getY() + 0.25D;
                    } else {
                        itemY = segment.isUpward
                                ? blockPos.getY() + localProgress
                                : blockPos.getY() + 1.0D - localProgress;
                    }
                    BlockConveyor conveyor = (BlockConveyor) block;
                    double interpLateral = item.getInterpolatedLateral(pt);
                    Vec3d base = conveyor.getWorldPosition(blockPos, conveyor.getLaneFacing(world, blockPos), interpLateral, 0.5D);
                    wp = new Vec3d(base.x, itemY, base.z);
                    targetYaw = item.yawInitialized ? item.targetYaw : 0.0F;
                } else {
                    if (!(block instanceof BlockConveyor) || block instanceof BlockConveyorChute) continue;

                    BlockConveyor conveyor = (BlockConveyor) block;
                    double[] offsets = conveyor.getLaneOffsets();
                    int lane = item.lane;
                    if (lane < 0 || lane >= offsets.length) lane = 0;

                    double interpLateral = item.getInterpolatedLateral(pt);
                    wp = conveyor.getWorldPosition(blockPos, facing, interpLateral, localProgress);
                    float forwardYaw = yawFromFacing(facing);
                    targetYaw = forwardYaw;

                    if (item.routeType != BeltItemData.ROUTE_FORWARD) {
                        if (isDouble) {
                            boolean isTurning = false;
                            if (blockIndex == 0) {
                                BlockPos behindPos = blockPos.offset(facing.getOpposite());
                                Block behindBlock = world.getBlockState(behindPos).getBlock();
                                if (behindBlock instanceof BlockConveyor) {
                                    BlockConveyor behindConveyor = (BlockConveyor) behindBlock;
                                    EnumFacing behindFacing = behindConveyor.getLaneFacing(world, behindPos);
                                    isTurning = behindFacing != facing;
                                } else {
                                    isTurning = true;
                                }
                            }

                            if (isTurning && localProgress < 0.625D) {
                                ConveyorRoute route = ConveyorRoute.getByType(item.routeType);
                                if (route != null) {
                                    wp = route.samplePosition(blockPos, facing, localProgress);
                                    targetYaw = route.sampleYaw(blockPos, facing, localProgress, forwardYaw);
                                }
                            }
                        } else {
                            ConveyorRoute route = ConveyorRoute.getByType(item.routeType);
                            if (route != null && localProgress < route.getMergeProgress()) {
                                wp = route.samplePosition(blockPos, facing, localProgress);
                                targetYaw = route.sampleYaw(blockPos, facing, localProgress, forwardYaw);
                            }
                        }
                    }
                }

                // Vertical segments keep the yaw the item had on the belt;
                // only brand-new vertical items start at zero.
                if(!segment.isVertical || !item.yawInitialized) {
                    item.setTargetYaw(targetYaw);
                }
                ClientBeltManager.get().rememberYaw(item.uid, item.renderYaw);
                float yaw = item.getInterpolatedYaw(pt);

                // Use the world lightmap for the item so it darkens at night and
                // brightens near lamps instead of always rendering at full brightness.
                BlockPos lightPos = new BlockPos(wp.x, wp.y, wp.z);
                int combinedLight = world.getCombinedLight(lightPos, 0);
                int lightMapX = combinedLight % 65536;
                int lightMapY = combinedLight / 65536;
                int tint = -1;

                boolean isBlock = item.stack.getItem() instanceof ItemBlock;

                GlStateManager.pushMatrix();
                GlStateManager.translate(wp.x, wp.y, wp.z);
                // Minecraft yaw grows clockwise; model rotation grows counter-clockwise.
                GlStateManager.rotate(-yaw, 0.0F, 1.0F, 0.0F);
                GlStateManager.scale(0.4F, 0.4F, 0.4F);

                if (isBlock) {
                    GlStateManager.translate(0.0F, 0.25F, 0.0F);
                } else {
                    GlStateManager.rotate(90.0F, 1.0F, 0.0F, 0.0F);
                    GlStateManager.translate(0.0F, 0.0F, -0.03F);
                }

                IBakedModel model = mc.getRenderItem().getItemModelWithOverrides(item.stack, world, null);
                model = ForgeHooksClient.handleCameraTransforms(model, TransformType.FIXED, false);

                if (model.isBuiltInRenderer()) {
                    OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lightMapX, lightMapY);
                    mc.getRenderItem().renderItem(item.stack, model);
                } else {
                    GlStateManager.pushMatrix();
                    GlStateManager.translate(-0.5F, -0.5F, -0.5F);

                    OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lightMapX, lightMapY);

                    // Render the baked model directly so Forge's emissive-item path
                    // cannot override the world lightmap with full brightness.
                    Tessellator tessellator = Tessellator.getInstance();
                    BufferBuilder buffer = tessellator.getBuffer();
                    buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.ITEM);
                    for (EnumFacing modelFacing : EnumFacing.values()) {
                        mc.getRenderItem().renderQuads(buffer, model.getQuads(null, modelFacing, 0L), tint, item.stack);
                    }
                    mc.getRenderItem().renderQuads(buffer, model.getQuads(null, null, 0L), tint, item.stack);
                    tessellator.draw();

                    GlStateManager.popMatrix();
                }

                GlStateManager.popMatrix();
            }
        }

        mc.entityRenderer.disableLightmap();
        GlStateManager.disableRescaleNormal();
        GlStateManager.enableLighting();
        GlStateManager.popMatrix();
    }

    /** Matches EntityMovingItem's yaw convention: south = 0, west = 90, north = 180, east = -90. */
    private static float yawFromFacing(EnumFacing facing) {
        switch (facing) {
            case SOUTH: return 0.0F;
            case WEST: return 90.0F;
            case NORTH: return 180.0F;
            case EAST: return -90.0F;
            default: return 0.0F;
        }
    }
}