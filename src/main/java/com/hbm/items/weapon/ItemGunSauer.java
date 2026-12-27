package com.hbm.items.weapon;

import com.hbm.entity.projectile.EntityBulletBase;
import com.hbm.handler.BulletConfiguration;
import com.hbm.handler.GunConfiguration;
import com.hbm.main.MainRegistry;
import com.hbm.particle.ParticleBatchRenderer;
import com.hbm.particle.bullet_hit.ParticleSmokeAnim;
import com.hbm.render.LightRenderer;
import com.hbm.render.anim.HbmAnimations.AnimType;
import com.hbm.util.BobMathUtil;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

public class ItemGunSauer extends ItemGunBase {

    public ItemGunSauer(GunConfiguration config, String s) {
        super(config, s);
    }

    @Override
    protected EntityBulletBase getBulletEntity(World world, EntityPlayer player, ItemStack stack, int config, EnumHand hand) {
        EntityBulletBase bullet = super.getBulletEntity(world, player, stack, config, hand);
        // Match the Occult shotgun's short tracer pellet visual.
        bullet.overrideMaxAge = 4 + world.rand.nextInt(3);
        bullet.overrideStyle(BulletConfiguration.STYLE_TRACER);
        return bullet;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void startAnim(EntityPlayer player, ItemStack stack, int slot, AnimType type) {
        super.startAnim(player, stack, slot, type);
        if(type == AnimType.CYCLE) {
            if(Minecraft.getMinecraft().gameSettings.thirdPersonView == 0) {
                MainRegistry.proxy.setRecoil(9F);
            }

            float partialTicks = MainRegistry.proxy.partialTicks();
            Vec3d start = new Vec3d(0.18, -0.12, 1.7)
                    .rotatePitch(-(float) Math.toRadians(player.rotationPitch))
                    .rotateYaw(-(float) Math.toRadians(player.rotationYaw))
                    .add(player.getPositionEyes(partialTicks));
            Vec3d look = player.getLook(partialTicks);
            for(int i = 0; i < 4; i++) {
                Vec3d motion = BobMathUtil.randVecInCone(look, 18).scale(0.10F + player.world.rand.nextFloat() * 0.08F);
                double jitterX = (player.world.rand.nextDouble() - 0.5D) * 0.08D;
                double jitterY = (player.world.rand.nextDouble() - 0.5D) * 0.08D;
                double jitterZ = (player.world.rand.nextDouble() - 0.5D) * 0.08D;
                ParticleBatchRenderer.addParticle(new ParticleSmokeAnim(player.world,
                        start.x + jitterX, start.y + jitterY, start.z + jitterZ,
                        0.05F, 3.5F + i * 0.8F, 0.16F, 5 + i)
                        .gravity(-0.01F)
                        .motion((float) motion.x, (float) motion.y, (float) motion.z)
                        .color(1.0F, 1.0F, 1.0F, 0.45F));
            }
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void playerWorldRender(EntityPlayer player, RenderWorldLastEvent e, EnumHand hand) {
        if(hand == EnumHand.MAIN_HAND && e.getPartialTicks() < 0.9F
                && getDelay(player.getHeldItemMainhand()) == mainConfig.rateOfFire) {
            Vec3d start = new Vec3d(0.18, -0.12, 1.7)
                    .rotatePitch(-(float) Math.toRadians(player.rotationPitch))
                    .rotateYaw(-(float) Math.toRadians(player.rotationYaw))
                    .add(player.getPositionEyes(e.getPartialTicks()));
            LightRenderer.addPointLight(start, new Vec3d(1.0D, 0.72D, 0.46D), 15);
        }
    }
}
