package com.hbm.tileentity.machine;

import java.util.List;

import com.hbm.entity.particle.EntitySSmokeFX;
import com.hbm.entity.particle.EntityTSmokeFX;
import com.hbm.forgefluid.FFUtils;
import com.hbm.forgefluid.ModForgeFluids;
import com.hbm.handler.threading.PacketThreading;
import com.hbm.interfaces.ITankPacketAcceptor;
import com.hbm.items.ModItems;
import com.hbm.main.MainRegistry;
import com.hbm.inventory.EngineRecipes;
import com.hbm.inventory.EngineRecipes.FuelGrade;
import com.hbm.lib.Library;
import com.hbm.lib.ForgeDirection;
import com.hbm.lib.ModDamageSource;
import com.hbm.lib.HBMSoundHandler;
import com.hbm.sound.AudioWrapper;
import com.hbm.packet.AuxElectricityPacket;
import com.hbm.packet.AuxParticlePacketNT;
import com.hbm.packet.FluidTankPacket;
import com.hbm.packet.LoopedSoundPacket;
import com.hbm.packet.PacketDispatcher;
import com.hbm.packet.TETurbofanPacket;
import com.hbm.tileentity.TileEntityLoadedBase;

import api.hbm.energy.IEnergyGenerator;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.DamageSource;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.SoundCategory;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.fluids.capability.FluidTankProperties;
import net.minecraftforge.fml.common.network.NetworkRegistry.TargetPoint;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.ItemStackHandler;

public class TileEntityMachineTurbofan extends TileEntityLoadedBase implements ITickable, IEnergyGenerator, IFluidHandler, ITankPacketAcceptor {

	public ItemStackHandler inventory;

	public long power;
	public int soundCycle = 0;
	public static final long maxPower = 1_000_000;
	public static final int BASE_BURN = 10;
	public static final long MAX_HEAT = 1_000_000L;
	public static final int WATER_TANK_SIZE = 16_000;
	public static final int STEAM_TANK_SIZE = 256_000;

	public FluidTank tank;
	public FluidTank waterTank;
	public FluidTank steamTank;
	public long heatBuffer;
	public int afterburner;
	public boolean isRunning;
	public float spin;
	public float lastSpin;
	public int momentum = 0;

	public boolean needsUpdate = false;

	//private static final int[] slots_top = new int[] { 0 };
	//private static final int[] slots_bottom = new int[] { 0, 0 };
	//private static final int[] slots_side = new int[] { 0 };

	private String customName;
	public AudioWrapper audio;

	public TileEntityMachineTurbofan() {
		inventory = new ItemStackHandler(4){
			@Override
			protected void onContentsChanged(int slot) {
				markDirty();
				super.onContentsChanged(slot);
			}
		};
		tank = new FluidTank(64000);
		waterTank = new FluidTank(WATER_TANK_SIZE);
		steamTank = new FluidTank(STEAM_TANK_SIZE);
	}

	public String getInventoryName() {
		return this.hasCustomInventoryName() ? this.customName : "container.machineTurbofan";
	}

	public boolean hasCustomInventoryName() {
		return this.customName != null && this.customName.length() > 0;
	}

	public void setCustomName(String name) {
		this.customName = name;
	}

	public boolean isUseableByPlayer(EntityPlayer player) {
		if (world.getTileEntity(pos) != this) {
			return false;
		} else {
			return player.getDistanceSq(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) <= 64;
		}
	}

	@Override
	public void readFromNBT(NBTTagCompound compound) {
		this.power = compound.getLong("powerTime");
		tank.readFromNBT(compound);
		if(compound.hasKey("waterTank"))
			waterTank.readFromNBT(compound.getCompoundTag("waterTank"));
		if(compound.hasKey("steamTank"))
			steamTank.readFromNBT(compound.getCompoundTag("steamTank"));
		this.heatBuffer = compound.getLong("exhaustHeat");
		if(compound.hasKey("inventory"))
			inventory.deserializeNBT(compound.getCompoundTag("inventory"));
		super.readFromNBT(compound);
	}

	@Override
	public NBTTagCompound writeToNBT(NBTTagCompound compound) {
		compound.setLong("powerTime", power);
		tank.writeToNBT(compound);
		compound.setTag("waterTank", waterTank.writeToNBT(new NBTTagCompound()));
		compound.setTag("steamTank", steamTank.writeToNBT(new NBTTagCompound()));
		compound.setLong("exhaustHeat", heatBuffer);
		compound.setTag("inventory", inventory.serializeNBT());
		return super.writeToNBT(compound);
	}

	public long getPowerScaled(long i) {
		return (power * i) / maxPower;
	}

	@Override
	public void update() {
		if(!world.isRemote) {

			afterburner = 0;
			if(!inventory.getStackInSlot(2).isEmpty()) {
				if(inventory.getStackInSlot(2).getItem() == ModItems.upgrade_afterburn_1) {
					afterburner = 1;
				}
				if(inventory.getStackInSlot(2).getItem() == ModItems.upgrade_afterburn_2) {
					afterburner = 2;
				}
				if(inventory.getStackInSlot(2).getItem() == ModItems.upgrade_afterburn_3) {
					afterburner = 3;
				}
			}

			int prevFluidAmount = tank.getFluidAmount();
			int prevWaterAmount = waterTank.getFluidAmount();
			int prevSteamAmount = steamTank.getFluidAmount();
			long prevHeat = heatBuffer;
			long prevPower = power;
			boolean changed = needsUpdate;
			needsUpdate = false;

			int[] burnRates = { BASE_BURN, 25, 50, 75 };
			int amount = burnRates[Math.max(0, Math.min(3, this.afterburner))];
			double production = 1 + this.afterburner;

			long burnValue = 0;
			if(tank.getFluid() != null && isValidFuel(tank.getFluid().getFluid())) {
				burnValue = EngineRecipes.getEnergy(tank.getFluid().getFluid()) / 1_000L;
			}

			int amountToBurn = Math.min(amount, tank.getFluidAmount());

			this.sendTurboPower();

			power = Library.chargeItemsFromTE(inventory, 3, power, maxPower);

			//Tank Management: slot 0 accepts either fuel or water, slot 1 receives the empty container.
			if(this.inputValidForFuel(0)) {
				if(FFUtils.fillFromFluidContainer(inventory, tank, 0, 1))
					changed = true;
			} else if(this.inputValidForWater(0)) {
				if(FFUtils.fillFromFluidContainer(inventory, waterTank, 0, 1))
					changed = true;
			}

			isRunning = false;

			if(amountToBurn > 0 && burnValue > 0) {
				tank.drain(amountToBurn, true);
				changed = true;

				// Afterburner matches its description: output x2/x3/x4, fuel consumption x2.5/x5/x7.5.
				double ratio = (double) amountToBurn / (double) amount;
				long totalOutput = Math.round(BASE_BURN * burnValue * production * ratio);
				long electric = totalOutput * 70L / 100L;
				long heat = totalOutput - electric;
				power += electric;
				heatBuffer = Math.min(MAX_HEAT, heatBuffer + heat);

				isRunning = true;

				if(power > maxPower)
					power = maxPower;

				ForgeDirection dir = ForgeDirection.getOrientation(this.getBlockMetadata() - 10).getRotation(ForgeDirection.UP);
				ForgeDirection rot = dir.getRotation(ForgeDirection.UP);

				if(this.afterburner > 0){
					for(int i = 0; i < afterburner * 2; i++){
						if(afterburner > 0 && world.rand.nextInt(2) == 0) {
							double speed = 2 + world.rand.nextDouble() * 3;
							double deviation = world.rand.nextGaussian() * 0.2;
							EntitySSmokeFX smoke = new EntitySSmokeFX(world);
							smoke.posX = pos.getX() + 0.5;
							smoke.posY = pos.getY() + 1.25;
							smoke.posZ = pos.getZ() + 0.5;
							smoke.motionX = -dir.offsetX * speed + deviation;
							smoke.motionY = 0;
							smoke.motionZ = -dir.offsetZ * speed + deviation;
							if(!world.isRemote)
								world.spawnEntity(smoke);
						}
					}
				}


				//Intake pull
				double minX = pos.getX() + 0.5 + dir.offsetX * 3.5 - rot.offsetX * 1.5;
				double maxX = pos.getX() + 0.5 + dir.offsetX * 12.5 + rot.offsetX * 1.5;
				double minZ = pos.getZ() + 0.5 + dir.offsetZ * 3.5 - rot.offsetZ * 1.5;
				double maxZ = pos.getZ() + 0.5 + dir.offsetZ * 12.5 + rot.offsetZ * 1.5;

				List<Entity> listIntake = world.getEntitiesWithinAABB(Entity.class, new AxisAlignedBB(Math.min(minX, maxX), pos.getY(), Math.min(minZ, maxZ), Math.max(minX, maxX), pos.getY() + 3, Math.max(minZ, maxZ)));

				for(Entity e : listIntake) {
					e.addVelocity(-dir.offsetX * 0.3 * (afterburner+1), 0, -dir.offsetZ * 0.3 * (afterburner+1));
				}

				//Intake kill
				minX = pos.getX() + 0.5 + dir.offsetX * 3.5 - rot.offsetX * 1.5;
				maxX = pos.getX() + 0.5 + dir.offsetX * 3.75 + rot.offsetX * 1.5;
				minZ = pos.getZ() + 0.5 + dir.offsetZ * 3.5 - rot.offsetZ * 1.5;
				maxZ = pos.getZ() + 0.5 + dir.offsetZ * 3.75 + rot.offsetZ * 1.5;

				List<Entity> listKill = world.getEntitiesWithinAABB(Entity.class, new AxisAlignedBB(Math.min(minX, maxX), pos.getY(), Math.min(minZ, maxZ), Math.max(minX, maxX), pos.getY() + 3, Math.max(minZ, maxZ)));

				for(Entity e : listKill) {
					e.attackEntityFrom(ModDamageSource.turbofan, 1000);
					e.setInWeb();
					if(!e.isEntityAlive() && e instanceof EntityLivingBase) {
						NBTTagCompound vdat = new NBTTagCompound();
						vdat.setString("type", "giblets");
						vdat.setInteger("ent", e.getEntityId());
						PacketThreading.createAllAroundThreadedPacket(new AuxParticlePacketNT(vdat, e.posX, e.posY + e.height * 0.5, e.posZ), new TargetPoint(e.dimension, e.posX, e.posY + e.height * 0.5, e.posZ, 150));

						world.playSound(null, e.posX, e.posY, e.posZ, SoundEvents.ENTITY_ZOMBIE_BREAK_DOOR_WOOD, SoundCategory.HOSTILE, 2.0F, 0.95F + world.rand.nextFloat() * 0.2F);

					}
				}

				//Exhaust push
				minX = pos.getX() + 0.5 - dir.offsetX * 3.5 - rot.offsetX * 1.5;
				maxX = pos.getX() + 0.5 - dir.offsetX * 19.5 + rot.offsetX * 1.5;
				minZ = pos.getZ() + 0.5 - dir.offsetZ * 3.5 - rot.offsetZ * 1.5;
				maxZ = pos.getZ() + 0.5 - dir.offsetZ * 19.5 + rot.offsetZ * 1.5;

				List<Entity> listExhaust = world.getEntitiesWithinAABB(Entity.class, new AxisAlignedBB(Math.min(minX, maxX), pos.getY(), Math.min(minZ, maxZ), Math.max(minX, maxX), pos.getY() + 3, Math.max(minZ, maxZ)));

				for(Entity e : listExhaust) {

					if(this.afterburner > 0) {
						e.setFire(5);
						e.attackEntityFrom(DamageSource.IN_FIRE, 3F*afterburner);
					}
					e.addVelocity(-dir.offsetX * 0.5 * (afterburner+1), 0, -dir.offsetZ * 0.5 * (afterburner+1));
				}
			}
			if(convertHeatToSteam()) {
				changed = true;
			}
			if(steamTank.getFluidAmount() > 0 && world.getTotalWorldTime() % 5 == 0) {
				if(pushSteam()) {
					changed = true;
				}
			}

			if(changed || prevFluidAmount != tank.getFluidAmount() || prevWaterAmount != waterTank.getFluidAmount()
					|| prevSteamAmount != steamTank.getFluidAmount() || prevHeat != heatBuffer || prevPower != power){
				markDirty();
			}
		} else {
			this.lastSpin = this.spin;

			if(isRunning) {
				if(this.momentum < (50+afterburner*50)){
					this.momentum++;
				} else if(this.momentum > (50+afterburner*50)){
					this.momentum--;
				}

				/*
				 * All movement related stuff has to be repeated on the client, but only for the client's player
				 * Otherwise this could lead to desync since the motion is never sent form the server
				 */

				//Intake pull
				ForgeDirection dir = ForgeDirection.getOrientation(this.getBlockMetadata() - 10).getRotation(ForgeDirection.UP);
				ForgeDirection rot = dir.getRotation(ForgeDirection.UP);

				double minX = pos.getX() + 0.5 + dir.offsetX * 3.5 - rot.offsetX * 1.5;
				double maxX = pos.getX() + 0.5 + dir.offsetX * 12.5 + rot.offsetX * 1.5;
				double minZ = pos.getZ() + 0.5 + dir.offsetZ * 3.5 - rot.offsetZ * 1.5;
				double maxZ = pos.getZ() + 0.5 + dir.offsetZ * 12.5 + rot.offsetZ * 1.5;

				List<EntityPlayer> listIntake = world.getEntitiesWithinAABB(EntityPlayer.class, new AxisAlignedBB(Math.min(minX, maxX), pos.getY(), Math.min(minZ, maxZ), Math.max(minX, maxX), pos.getY() + 3, Math.max(minZ, maxZ)));

				for(EntityPlayer e : listIntake) {
					if(e == MainRegistry.proxy.me()) {
						e.addVelocity(-dir.offsetX * 0.3 * (afterburner+1), 0, -dir.offsetZ * 0.3 * (afterburner+1));
					}
				}

				//Exhaust push
				minX = pos.getX() + 0.5 - dir.offsetX * 3.5 - rot.offsetX * 1.5;
				maxX = pos.getX() + 0.5 - dir.offsetX * 19.5 + rot.offsetX * 1.5;
				minZ = pos.getZ() + 0.5 - dir.offsetZ * 3.5 - rot.offsetZ * 1.5;
				maxZ = pos.getZ() + 0.5 - dir.offsetZ * 19.5 + rot.offsetZ * 1.5;

				List<EntityPlayer> listExhaust = world.getEntitiesWithinAABB(EntityPlayer.class, new AxisAlignedBB(Math.min(minX, maxX), pos.getY(), Math.min(minZ, maxZ), Math.max(minX, maxX), pos.getY() + 3, Math.max(minZ, maxZ)));

				for(EntityPlayer e : listExhaust) {
					if(e == MainRegistry.proxy.me()) {
						e.addVelocity(-dir.offsetX * 0.5 * (afterburner+1), 0, -dir.offsetZ * 0.5 * (afterburner+1));
					}
				}

			} else {
				if(this.momentum > 0)
					this.momentum--;
			}
			this.spin += momentum / 2;

			if(this.spin >= 360) {
				this.spin -= 360F;
				this.lastSpin -= 360F;
			}

			if(this.momentum > 0) {

				if(audio == null) {
					audio = createAudioLoop();
					audio.startSound();
				}

				audio.updateVolume(this.momentum);
				audio.updatePitch(this.momentum / 150F + 0.75F);

			} else {

				if(audio != null) {
					audio.stopSound();
					audio = null;
					this.momentum = 0;
				}
			}
		}

		if(!world.isRemote) {
			PacketDispatcher.wrapper.sendToAllAround(new TETurbofanPacket(pos.getX(), pos.getY(), pos.getZ(), isRunning), new TargetPoint(world.provider.getDimension(), pos.getX(), pos.getY(), pos.getZ(), 50));
			PacketDispatcher.wrapper.sendToAllAround(new AuxElectricityPacket(pos, power), new TargetPoint(world.provider.getDimension(), pos.getX(), pos.getY(), pos.getZ(), 10));
			PacketDispatcher.wrapper.sendToAllAround(new FluidTankPacket(pos, new FluidTank[] {tank, waterTank, steamTank}), new TargetPoint(world.provider.getDimension(), pos.getX(), pos.getY(), pos.getZ(), 10));
		}
	}

	public AudioWrapper createAudioLoop() {
		return MainRegistry.proxy.getLoopedSound(HBMSoundHandler.turbofan_operate2, SoundCategory.BLOCKS, pos.getX(), pos.getY(), pos.getZ(), 4.0F, 1.0F);
	}

	@Override
	public void onChunkUnload() {

		if(audio != null) {
			audio.stopSound();
			audio = null;
		}
	}

	@Override
	public void invalidate() {

		super.invalidate();

		if(audio != null) {
			audio.stopSound();
			audio = null;
		}
	}

	private boolean inputValidForFuel(int slot){
		if(!inventory.getStackInSlot(slot).isEmpty()){
			return isValidFuel(FluidUtil.getFluidContained(inventory.getStackInSlot(slot)));
		}
		return false;
	}

	private boolean inputValidForWater(int slot){
		if(!inventory.getStackInSlot(slot).isEmpty()){
			return isValidWater(FluidUtil.getFluidContained(inventory.getStackInSlot(slot)));
		}
		return false;
	}

	private boolean isValidFuel(FluidStack stack) {
		return stack != null && isValidFuel(stack.getFluid());
	}

	private boolean isValidFuel(Fluid fluid) {
		if(fluid == null) return false;
		return EngineRecipes.isAero(fluid) || EngineRecipes.getFuelGrade(fluid) == FuelGrade.GAS;
	}

	private boolean isValidWater(FluidStack stack) {
		return stack != null && stack.getFluid() == FluidRegistry.WATER;
	}

	private boolean convertHeatToSteam() {
		if(heatBuffer < 200 || waterTank.getFluidAmount() <= 0 || steamTank.getFluidAmount() >= steamTank.getCapacity()) return false;

		int space = steamTank.getCapacity() - steamTank.getFluidAmount();
		int maxByHeat = (int) Math.min(Integer.MAX_VALUE, heatBuffer / 200L);
		int maxByWater = waterTank.getFluidAmount();
		int maxBySpace = space / 100;
		int ops = Math.min(maxByHeat, Math.min(maxByWater, maxBySpace));
		if(ops <= 0) return false;

		waterTank.drain(ops, true);
		steamTank.fill(new FluidStack(ModForgeFluids.steam, ops * 100), true);
		heatBuffer -= ops * 200L;
		return true;
	}

	private boolean pushSteam() {
		ForgeDirection dir = ForgeDirection.getOrientation(this.getBlockMetadata() - 10).getRotation(ForgeDirection.UP);
		ForgeDirection rot = dir.getRotation(ForgeDirection.DOWN);
		int[][] offsets = {
				{ rot.offsetX * 2, 0, rot.offsetZ * 2 },
				{ rot.offsetX * 2 - dir.offsetX, 0, rot.offsetZ * 2 - dir.offsetZ },
				{ rot.offsetX * -2, 0, rot.offsetZ * -2 },
				{ rot.offsetX * -2 - dir.offsetX, 0, rot.offsetZ * -2 - dir.offsetZ }
		};
		boolean pushed = false;
		for(int[] off : offsets) {
			if(steamTank.getFluidAmount() <= 0) break;
			if(FFUtils.fillFluid(this, steamTank, world, pos.add(off[0], off[1], off[2]), steamTank.getCapacity())) {
				pushed = true;
			}
		}
		return pushed;
	}

	protected void sendTurboPower() {
		ForgeDirection dir = ForgeDirection.getOrientation(this.getBlockMetadata() - 10).getRotation(ForgeDirection.UP);
		ForgeDirection rot = dir.getRotation(ForgeDirection.DOWN);

		this.sendPower(world, pos.add(rot.offsetX * 2, 0, rot.offsetZ * 2), rot);
		this.sendPower(world, pos.add(rot.offsetX * 2 - dir.offsetX, 0, rot.offsetZ * 2 - dir.offsetZ), rot);
		this.sendPower(world, pos.add(rot.offsetX * -2, 0, rot.offsetZ * -2), rot.getOpposite());
		this.sendPower(world, pos.add(rot.offsetX * -2 - dir.offsetX, 0, rot.offsetZ * -2 - dir.offsetZ), rot.getOpposite());
	}

	@Override
	public AxisAlignedBB getRenderBoundingBox() {
		return TileEntity.INFINITE_EXTENT_AABB;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public double getMaxRenderDistanceSquared()
	{
		return 65536.0D;
	}

	@Override
	public IFluidTankProperties[] getTankProperties() {
		return new IFluidTankProperties[] {
				new FluidTankProperties(tank.getFluid(), tank.getCapacity(), true, false),
				new FluidTankProperties(waterTank.getFluid(), waterTank.getCapacity(), true, false),
				new FluidTankProperties(steamTank.getFluid(), steamTank.getCapacity(), false, true)
		};
	}

	@Override
	public int fill(FluidStack resource, boolean doFill) {
		if(resource == null || resource.getFluid() == null) return 0;
		int filled = 0;
		if(isValidFuel(resource)) {
			filled = tank.fill(resource, doFill);
		} else if(isValidWater(resource)) {
			filled = waterTank.fill(resource, doFill);
		}
		if(doFill && filled > 0) needsUpdate = true;
		return filled;
	}

	@Override
	public FluidStack drain(FluidStack resource, boolean doDrain) {
		if(resource == null || resource.getFluid() != ModForgeFluids.steam) return null;
		FluidStack drained = steamTank.drain(resource.amount, doDrain);
		if(doDrain && drained != null && drained.amount > 0) needsUpdate = true;
		return drained;
	}

	@Override
	public FluidStack drain(int maxDrain, boolean doDrain) {
		FluidStack drained = steamTank.drain(maxDrain, doDrain);
		if(doDrain && drained != null && drained.amount > 0) needsUpdate = true;
		return drained;
	}

	@Override
	public void recievePacket(NBTTagCompound[] tags) {
		if(tags.length >= 1) tank.readFromNBT(tags[0]);
		if(tags.length >= 2) waterTank.readFromNBT(tags[1]);
		if(tags.length >= 3) steamTank.readFromNBT(tags[2]);
	}

	@Override
	public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
		if(capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY){
			return true;
		} else if(capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY){
			return true;
		} else {
			return super.hasCapability(capability, facing);
		}
	}

	@Override
	public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
		if(capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY){
			return CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(inventory);
		} else if(capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY){
			return CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(this);
		} else {
			return super.getCapability(capability, facing);
		}
	}

	@Override
	public long getPower() {
		return power;
	}

	@Override
	public void setPower(long i) {
		power = i;
	}

	@Override
	public long getMaxPower() {
		return maxPower;
	}
}
