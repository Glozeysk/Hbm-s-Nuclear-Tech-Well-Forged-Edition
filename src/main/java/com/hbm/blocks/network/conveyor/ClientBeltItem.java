package com.hbm.blocks.network.conveyor;

import com.hbm.config.GeneralConfig;
import net.minecraft.item.ItemStack;

import java.util.Random;

public class ClientBeltItem {

    /** Experimental: each item keeps a small deterministic random yaw offset relative to the belt. */
    private static final float SPAWN_YAW_RANGE = 60.0F;

    public final long uid;
    public ItemStack stack;
    public int lane;

    public double serverProgress;
    public double renderProgress;
    public double prevRenderProgress;
    public boolean stopped;
    public int routeType;

    public double serverLateral;
    public double renderLateral;
    public double prevRenderLateral;

    public float renderYaw;
    public float prevRenderYaw;
    public float targetYaw;
    public float yawOffset;
    public boolean yawInitialized;

    private static final double CORRECTION = 0.2D;
    private static final double LATERAL_CORRECTION = 0.15D;
    private static final float YAW_CORRECTION = 0.25F;

    public ClientBeltItem(long uid, ItemStack stack, int lane, double progress, boolean stopped, int routeType, double lateralOffset) {
        this.uid = uid;
        this.stack = stack.copy();
        this.lane = lane;
        this.serverProgress = progress;
        this.stopped = stopped;
        this.routeType = routeType;
        this.serverLateral = lateralOffset;
        // Sequential UIDs produce almost identical first Random floats, so mix the seed first.
        long seed = uid * 0x9E3779B97F4A7C15L;
        this.yawOffset = GeneralConfig.conveyorRandomSpawnYaw
                ? (new Random(seed).nextFloat() * 2.0F - 1.0F) * SPAWN_YAW_RANGE
                : 0.0F;

        if (routeType != BeltItemData.ROUTE_FORWARD) {
            this.renderProgress = Math.floor(progress) + BeltLane.ITEM_LENGTH * 0.5D;
        } else {
            this.renderProgress = progress;
        }
        this.prevRenderProgress = this.renderProgress;

        this.renderLateral = lateralOffset;
        this.prevRenderLateral = lateralOffset;
    }

    public void updateFromServer(double progress, boolean stopped, ItemStack stack, int lane, int routeType, double lateralOffset) {
        this.stack = stack.copy();
        this.lane = lane;
        this.stopped = stopped;
        this.serverProgress = progress;
        this.routeType = routeType;
        this.serverLateral = lateralOffset;
    }

    public void tick(double speed, double limit) {
        this.prevRenderProgress = this.renderProgress;
        this.prevRenderLateral = this.renderLateral;
        this.prevRenderYaw = this.renderYaw;

        if (yawInitialized) {
            float diff = wrapDegrees(targetYaw - renderYaw);
            if (Math.abs(diff) < 0.5F) {
                renderYaw = targetYaw;
            } else {
                renderYaw = wrapDegrees(renderYaw + diff * YAW_CORRECTION);
            }
        }

        if (stopped) return;

        this.renderProgress += speed;
        this.serverProgress += speed;

        double err = serverProgress - renderProgress;
        if (Math.abs(err) > 0.001D) {
            renderProgress += err * CORRECTION;
        }

        double lateralErr = serverLateral - renderLateral;
        if (Math.abs(lateralErr) > 0.001D) {
            renderLateral += lateralErr * LATERAL_CORRECTION;
        }

        if (renderProgress > limit) {
            renderProgress = limit;
        }
    }

    /** Called by the renderer with the yaw implied by the current belt/route. */
    public void setTargetYaw(float yaw) {
        float offset = GeneralConfig.conveyorRandomSpawnYaw ? yawOffset : 0.0F;
        this.targetYaw = wrapDegrees(yaw + offset);
        if (!yawInitialized) {
            this.renderYaw = this.targetYaw;
            this.prevRenderYaw = this.targetYaw;
            this.yawInitialized = true;
        }
    }

    public double getInterpolatedProgress(float partialTicks) {
        return prevRenderProgress + (renderProgress - prevRenderProgress) * partialTicks;
    }

    public double getInterpolatedLateral(float partialTicks) {
        return prevRenderLateral + (renderLateral - prevRenderLateral) * partialTicks;
    }

    public float getInterpolatedYaw(float partialTicks) {
        if (!yawInitialized) return targetYaw;
        return wrapDegrees(prevRenderYaw + wrapDegrees(renderYaw - prevRenderYaw) * partialTicks);
    }

    private static float wrapDegrees(float value) {
        while (value <= -180.0F) value += 360.0F;
        while (value > 180.0F) value -= 360.0F;
        return value;
    }
}