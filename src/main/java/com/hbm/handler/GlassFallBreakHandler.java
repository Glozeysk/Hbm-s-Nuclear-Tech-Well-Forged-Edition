package com.hbm.handler;

import java.util.Map;
import java.util.WeakHashMap;

import com.hbm.items.gear.ArmorFSB;
import com.hbm.main.MainRegistry;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.player.PlayerFlyableFallEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Breaks glass under a player that performs a hard landing from a large height.
 *
 * The actual block destruction has to happen on the server, so this handler
 * listens to both fall events and additionally tracks falling in the player
 * tick. The tick fallback is important because creative-mode players fire
 * {@link PlayerFlyableFallEvent} instead of {@link LivingFallEvent}, and some
 * blocks do not call the regular fall callback at all.
 */
public class GlassFallBreakHandler {

	private static final float MIN_FALL = 8.0F;
	/** Glass with this hardness or above is considered reinforced and is not breakable by a hard landing. */
	private static final float MAX_BREAKABLE_HARDNESS = 1.0F;

	/** Last (maximum) fall distance per player, server side only. */
	private final Map<EntityPlayer, Float> falling = new WeakHashMap<>();

	@SubscribeEvent
	public void onLivingFall(LivingFallEvent event) {
		if(event.getEntity() instanceof EntityPlayer) {
			tryBreakGlass((EntityPlayer) event.getEntity(), event.getDistance());
		}
	}

	@SubscribeEvent
	public void onFlyableFall(PlayerFlyableFallEvent event) {
		tryBreakGlass(event.getEntityPlayer(), event.getDistance());
	}

	@SubscribeEvent
	public void onPlayerTick(TickEvent.PlayerTickEvent event) {
		if(event.phase != TickEvent.Phase.END || event.player.world == null || event.player.world.isRemote) {
			return;
		}

		EntityPlayer player = event.player;

		if(player.onGround) {
			Float distance = falling.remove(player);
			if(distance != null) {
				tryBreakGlass(player, distance);
			}
		} else {
			float current = player.fallDistance;
			Float previous = falling.get(player);
			if(previous == null || current > previous) {
				falling.put(player, current);
			}
		}
	}

	private void tryBreakGlass(EntityPlayer player, float distance) {
		if(player == null || player.world == null || player.world.isRemote) {
			return;
		}
		if(distance < MIN_FALL) {
			return;
		}
		if(!hasHardLandingChest(player)) {
			return;
		}

		BlockPos center = findGlassBelow(player);
		if(center == null) {
			return;
		}

		int radius = distance >= 25.0F ? 2 : 1;
		int broken = 0;
		World world = player.world;

		for(int dx = -radius; dx <= radius; dx++) {
			for(int dz = -radius; dz <= radius; dz++) {
				BlockPos pos = center.add(dx, 0, dz);
				if(isBreakableGlass(world, pos)) {
					world.destroyBlock(pos, false);
					broken++;
				}
			}
		}

		if(broken > 0) {
			MainRegistry.logger.info("[GlassFall] Broke " + broken + " glass block(s), fall distance " + distance + " at " + center);
		}
	}

	private static BlockPos findGlassBelow(EntityPlayer player) {
		World world = player.world;
		int y = MathHelper.floor(player.posY - 0.2D);

		double half = player.width / 2.0D;
		int minX = MathHelper.floor(player.posX - half + 0.001D);
		int maxX = MathHelper.floor(player.posX + half - 0.001D);
		int minZ = MathHelper.floor(player.posZ - half + 0.001D);
		int maxZ = MathHelper.floor(player.posZ + half - 0.001D);

		for(int dy = 0; dy <= 1; dy++) {
			for(int x = minX; x <= maxX; x++) {
				for(int z = minZ; z <= maxZ; z++) {
					BlockPos pos = new BlockPos(x, y - dy, z);

					if(isBreakableGlass(world, pos)) {
						return pos;
					}
				}
			}
		}

		return null;
	}

	private static boolean hasHardLandingChest(EntityPlayer player) {
		ItemStack chest = player.getItemStackFromSlot(EntityEquipmentSlot.CHEST);
		return !chest.isEmpty()
				&& chest.getItem() instanceof ArmorFSB
				&& ((ArmorFSB) chest.getItem()).isHardLanding();
	}

	private static boolean isGlass(IBlockState state) {
		return state.getMaterial() == Material.GLASS;
	}

	/**
	 * Only ordinary glass is shattered by a hard landing. Reinforced/hardened
	 * glass types (e.g. NTM reinforced glass, ash glass) are left intact.
	 */
	private static boolean isBreakableGlass(World world, BlockPos pos) {
		IBlockState state = world.getBlockState(pos);
		if(!isGlass(state)) {
			return false;
		}

		float hardness = state.getBlockHardness(world, pos);
		return hardness >= 0.0F && hardness < MAX_BREAKABLE_HARDNESS;
	}
}
