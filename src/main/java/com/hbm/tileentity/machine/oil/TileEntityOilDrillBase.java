package com.hbm.tileentity.machine.oil;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;

import com.hbm.blocks.ModBlocks;
import com.hbm.forgefluid.FFUtils;
import com.hbm.forgefluid.ModForgeFluids;
import com.hbm.interfaces.ITankPacketAcceptor;
import com.hbm.saveddata.OilReservoirData;
import com.hbm.tileentity.TileEntityLoadedBase;

import api.hbm.energy.IEnergyUser;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.ItemStackHandler;

public abstract class TileEntityOilDrillBase extends TileEntityLoadedBase implements ITickable, IEnergyUser, IFluidHandler, ITankPacketAcceptor
{
    public ItemStackHandler inventory;

    public long power;
    public int warning;
    public int warning2;
    public int age = 0;
    public int age2 = 0;
    public FluidTank[] tanks;
    public Fluid[] tankTypes;
    public boolean needsUpdate;

    public TileEntityOilDrillBase() {
        this(6);
    }

    public TileEntityOilDrillBase(int slots) {
        inventory = new ItemStackHandler(slots){
            @Override
            protected void onContentsChanged(int slot) {
                markDirty();
                super.onContentsChanged(slot);
            }
        };
        tanks = new FluidTank[3];
        tankTypes = new Fluid[3];

        tanks[0] = new FluidTank(128000);
        tankTypes[0] = ModForgeFluids.oil;
        tanks[1] = new FluidTank(128000);
        tankTypes[1] = ModForgeFluids.petroleum_raw;
        needsUpdate = false;
    }

    private String customName;

    public boolean hasCustomInventoryName() {
        return this.customName != null && this.customName.length() > 0;
    }

    public void setCustomName(String name) {
        this.customName = name;
    }

    protected String getCustomName() {
        return customName;
    }

    public boolean isUseableByPlayer(EntityPlayer player) {
        if(world.getTileEntity(pos) != this)
        {
            return false;
        }else{
            return player.getDistanceSq(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) <=128;
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        this.power = compound.getLong("powerTime");
        this.age = compound.getInteger("age");
        tankTypes[0] = ModForgeFluids.oil;
        tankTypes[1] = ModForgeFluids.petroleum_raw;
        if(compound.hasKey("tanks"))
            FFUtils.deserializeTankArray(compound.getTagList("tanks", 10), tanks);
        if(compound.hasKey("inventory"))
            inventory.deserializeNBT(compound.getCompoundTag("inventory"));
        super.readFromNBT(compound);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        compound.setLong("powerTime", power);
        compound.setInteger("age", age);
        compound.setTag("tanks", FFUtils.serializeTankArray(tanks));
        compound.setTag("inventory", inventory.serializeNBT());
        return super.writeToNBT(compound);
    }

    public long getPowerScaled(long i) {
        return (power * i) / getMaxPower();
    }

    List<int[]> list = new ArrayList<int[]>();
    HashSet<BlockPos> processed = new HashSet<BlockPos>();

    public byte succ(int x, int y, int z) {
        list.clear();
        processed.clear();

        succ1Start(x, y, z);
        succ2Start(x, y, z);

        byte result = 0;

        if(!list.isEmpty()) {
            int i = world.rand.nextInt(list.size());
            int a = list.get(i)[0];
            int b = list.get(i)[1];
            int c = list.get(i)[2];
            BlockPos abc = new BlockPos(a, b, c);

            if(world.getBlockState(abc).getBlock() == ModBlocks.ore_oil) {
                world.setBlockState(abc, ModBlocks.ore_oil_empty.getDefaultState());
                OilReservoirData.invalidateChunk(world, a >> 4, c >> 4);
                result = 1;
            } else if(world.getBlockState(abc).getBlock() == ModBlocks.ore_bedrock_oil) {
                result = 2;
            }
        }

        list.clear();
        processed.clear();

        return result;
    }

    public void succ1Start(int startX, int startY, int startZ) {
        ArrayDeque<BlockPos> stack = new ArrayDeque<>();
        stack.push(new BlockPos(startX, startY, startZ));

        while(!stack.isEmpty()) {
            BlockPos pos = stack.pop();

            if(!processed.add(pos)) {
                continue;
            }

            if(world.getBlockState(pos).getBlock() == ModBlocks.ore_oil_empty) {
                stack.push(pos.east());
                stack.push(pos.west());
                stack.push(pos.up());
                stack.push(pos.down());
                stack.push(pos.south());
                stack.push(pos.north());
            }
        }
    }

    public void succ2Start(int startX, int startY, int startZ) {
        ArrayDeque<BlockPos> stack = new ArrayDeque<>();
        stack.push(new BlockPos(startX, startY, startZ));

        HashSet<BlockPos> visited2 = new HashSet<>();

        while(!stack.isEmpty()) {
            BlockPos pos = stack.pop();

            if(!visited2.add(pos)) {
                continue;
            }

            if(world.getBlockState(pos).getBlock() == ModBlocks.ore_oil_empty && processed.contains(pos)) {
                stack.push(pos.east());
                stack.push(pos.west());
                stack.push(pos.up());
                stack.push(pos.down());
                stack.push(pos.south());
                stack.push(pos.north());
            } else if(world.getBlockState(pos).getBlock() == ModBlocks.ore_oil
                    || world.getBlockState(pos).getBlock() == ModBlocks.ore_bedrock_oil) {
                list.add(new int[] { pos.getX(), pos.getY(), pos.getZ() });
            }
        }
    }

    @Override
    public void setPower(long i) {
        power = i;
    }

    @Override
    public long getPower() {
        return power;
    }

    @Override
    public long getMaxPower() {
        return 100000L;
    }

    @Override
    public IFluidTankProperties[] getTankProperties() {
        return new IFluidTankProperties[] { tanks[0].getTankProperties()[0], tanks[1].getTankProperties()[0] };
    }

    @Override
    public int fill(FluidStack resource, boolean doFill) { return 0; }

    @Override
    public void recievePacket(NBTTagCompound[] tags) {
        if(tags.length != 2) {
            return;
        } else {
            tanks[0].readFromNBT(tags[0]);
            tanks[1].readFromNBT(tags[1]);
        }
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
}