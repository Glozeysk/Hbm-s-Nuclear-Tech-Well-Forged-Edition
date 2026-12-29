package com.hbm.entity.grenade;

import com.hbm.entity.projectile.EntityNapalmFire;
import com.hbm.explosion.ExplosionChaos;
import com.hbm.explosion.ExplosionLarge;
import com.hbm.explosion.ExplosionThermo;
import com.hbm.items.ModItems;
import com.hbm.items.weapon.ItemGrenade;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public class EntityGrenadeIFIncendiary extends EntityGrenadeBouncyBase {

    public EntityGrenadeIFIncendiary(World p_i1773_1_)
    {
        super(p_i1773_1_);
    }

    public EntityGrenadeIFIncendiary(World p_i1774_1_, EntityLivingBase p_i1774_2_, EnumHand hand)
    {
        super(p_i1774_1_, p_i1774_2_, hand);
    }

    public EntityGrenadeIFIncendiary(World p_i1775_1_, double p_i1775_2_, double p_i1775_4_, double p_i1775_6_)
    {
        super(p_i1775_1_, p_i1775_2_, p_i1775_4_, p_i1775_6_);
    }

    @Override
    public void explode() {
    	
        if (!this.world.isRemote)
        {
            this.setDead();
    		
    		ExplosionLarge.jolt(world, posX, posY, posZ, 5, 200, 0.25);
    		ExplosionLarge.explode(world, posX, posY, posZ, 5, true, true, true);
    		ExplosionThermo.setEntitiesOnFire(world, (int)posX, (int)posY, (int)posZ, 8);
    		ExplosionChaos.flameDeath(world, new BlockPos((int)posX, (int)posY, (int)posZ), 10);
    		ExplosionChaos.burn(world, new BlockPos((int)posX, (int)posY, (int)posZ), 6);
    		EntityNapalmFire.spawnImpact(world, posX, posY + 0.5D, posZ, 6.5F, 13 * 20, 8, 0.12D, 0.40D, 0.30D, 0.65D);
        }
    }

	@Override
	protected int getMaxTimer() {
		return ItemGrenade.getFuseTicks(ModItems.grenade_if_incendiary);
	}

	@Override
	protected double getBounceMod() {
		return 0.25D;
	}
}
