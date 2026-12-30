package com.hbm.tileentity.machine;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.machine.MachineGasWell;
import com.hbm.config.MachineConfig;
import com.hbm.forgefluid.FFUtils;
import com.hbm.forgefluid.ModForgeFluids;
import com.hbm.lib.Library;
import com.hbm.saveddata.OilReservoirData;
import com.hbm.tileentity.IBufPacketReceiver;
import com.hbm.tileentity.TileEntityMachineBase;

import api.hbm.energy.IEnergyUser;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Natural gas wellhead. Like the oil derrick, it drills a pipe column down block by block,
 * then extracts connected gas shale block by block from its own chunk.
 * Gas can only leave through the facing pipe side.
 */
public class TileEntityMachineGasWell extends TileEntityMachineBase implements ITickable, IEnergyUser, IFluidHandler, IBufPacketReceiver {

	public static final long MAX_POWER = 50_000L;
	public static final int TANK_CAPACITY = 32_000;
	public static final int MAX_DRILL_DEPTH = 250;

	public long power;
	public int age;
	public int pushClock;
	public int warning;
	public boolean isWorking;
	public FluidTank tank;

	public TileEntityMachineGasWell() {
		super(3);
		tank = new FluidTank(TANK_CAPACITY);
	}

	@Override
	public String getName() {
		return "container.gasWell";
	}

	public EnumFacing getFacing() {
		if(world != null) {
			IBlockState state = world.getBlockState(pos);
			if(state.getBlock() instanceof MachineGasWell) {
				return state.getValue(MachineGasWell.FACING);
			}
		}
		return EnumFacing.EAST;
	}

	public long getPowerScaled(long scale) {
		return (power * scale) / MAX_POWER;
	}

	public int getTankScaled(int scale) {
		return (tank.getFluidAmount() * scale) / tank.getCapacity();
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		power = nbt.getLong("power");
		age = nbt.getInteger("age");
		tank.readFromNBT(nbt);
	}

	@Override
	public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
		nbt.setLong("power", power);
		nbt.setInteger("age", age);
		tank.writeToNBT(nbt);
		return super.writeToNBT(nbt);
	}

	@Override
	public void update() {
		if(world.isRemote) return;

		long prevPower = power;
		int prevAmount = tank.getFluidAmount();
		int prevWarning = warning;
		boolean prevWorking = isWorking;

		this.updateStandardConnections(world, pos);

		if(FFUtils.fillFluidContainer(inventory, tank, 1, 2)) {
			markDirty();
		}

		power = Library.chargeTEFromItems(inventory, 0, power, MAX_POWER);

		pushClock++;
		if(pushClock >= 10) {
			pushClock = 0;
			fillFluidInit();
		}

		int timer = Math.max(1, MachineConfig.delayPerOperationGasWell);
		age++;
		if(age >= timer) {
			age = 0;
			tryWork();
		}

		networkPackNT(50);

		if(prevPower != power || prevAmount != tank.getFluidAmount() || prevWarning != warning || prevWorking != isWorking) {
			markDirty();
		}
	}

	private void tryWork() {
		int cost = Math.max(0, MachineConfig.powerConsumptionPerOperationGasWell);
		int gasMin = Math.max(1, MachineConfig.gasPerDepositBlockMinGasWell);
		int gasExtra = Math.max(0, MachineConfig.gasPerDepositBlockMaxExtraGasWell);
		int gas = gasMin + (gasExtra > 0 ? world.rand.nextInt(gasExtra) : 0);

		if(power < cost) {
			isWorking = false;
			warning = 1;
			return;
		}

		int bottom = Math.max(1, pos.getY() - MAX_DRILL_DEPTH);
		for(int y = pos.getY() - 1; y >= bottom; y--) {
			BlockPos p = new BlockPos(pos.getX(), y, pos.getZ());
			Block block = world.getBlockState(p).getBlock();

			if(block == ModBlocks.oil_pipe) continue;

			if(block == ModBlocks.ore_gneiss_gas || block == ModBlocks.ore_gneiss_gas_empty) {
				if(tank.getFluidAmount() + gas > tank.getCapacity()) {
					isWorking = false;
					warning = 1;
					return;
				}
				if(extractGasBlock(p)) {
					power -= cost;
					tank.fill(new FluidStack(ModForgeFluids.gas, gas), true);
					isWorking = true;
					warning = 0;
				} else {
					isWorking = false;
					warning = 2;
				}
				return;
			}

			boolean drillable = block.isReplaceable(world, p) || block.getExplosionResistance(null) < 1000.0F;
			if(drillable && block != ModBlocks.ore_oil && block != ModBlocks.ore_oil_empty
					&& block != ModBlocks.ore_bedrock_oil && block != ModBlocks.ore_bedrock_block) {
				world.setBlockState(p, ModBlocks.oil_pipe.getDefaultState(), 3);
				power -= cost;
				isWorking = false;
				warning = 0;
				return;
			}

			isWorking = false;
			warning = 2;
			return;
		}

		isWorking = false;
		warning = 2;
	}

	/**
	 * Same connected-ore logic as the oil derrick, restricted to this wellhead's own chunk.
	 * Extracts exactly one gas shale block per operation.
	 */
	private boolean extractGasBlock(BlockPos start) {
		int chunkX = pos.getX() >> 4;
		int chunkZ = pos.getZ() >> 4;

		List<BlockPos> targets = new ArrayList<BlockPos>();
		Set<BlockPos> processed = new HashSet<BlockPos>();
		ArrayDeque<BlockPos> stack = new ArrayDeque<BlockPos>();
		stack.push(start);

		// Find the connected network of already-depleted gas shale blocks.
		while(!stack.isEmpty()) {
			BlockPos q = stack.pop();
			if(!inOwnChunk(q, chunkX, chunkZ) || !processed.add(q)) continue;
			if(world.getBlockState(q).getBlock() == ModBlocks.ore_gneiss_gas_empty) {
				for(EnumFacing dir : EnumFacing.VALUES) stack.push(q.offset(dir));
			}
		}

		// Find gas shale blocks bordering that network.
		Set<BlockPos> visited = new HashSet<BlockPos>();
		stack.push(start);
		while(!stack.isEmpty()) {
			BlockPos q = stack.pop();
			if(!inOwnChunk(q, chunkX, chunkZ) || !visited.add(q)) continue;
			Block block = world.getBlockState(q).getBlock();
			if(block == ModBlocks.ore_gneiss_gas_empty && processed.contains(q)) {
				for(EnumFacing dir : EnumFacing.VALUES) stack.push(q.offset(dir));
			} else if(block == ModBlocks.ore_gneiss_gas) {
				targets.add(q.toImmutable());
			}
		}

		if(targets.isEmpty()) return false;

		BlockPos chosen = targets.get(world.rand.nextInt(targets.size()));
		if(world.getBlockState(chosen).getBlock() != ModBlocks.ore_gneiss_gas) return false;

		world.setBlockState(chosen, ModBlocks.ore_gneiss_gas_empty.getDefaultState(), 3);
		OilReservoirData.invalidateChunk(world, chunkX, chunkZ);
		return true;
	}

	private static boolean inOwnChunk(BlockPos p, int chunkX, int chunkZ) {
		return (p.getX() >> 4) == chunkX && (p.getZ() >> 4) == chunkZ;
	}

	private void fillFluidInit() {
		// Gas only leaves through the side the curved pipe points to.
		FFUtils.fillFluid(this, tank, world, pos.offset(getFacing()), 2000);
	}

	@Override
	public void serialize(ByteBuf buf) {
		buf.writeLong(power);
		buf.writeInt(tank.getFluidAmount());
		buf.writeByte(warning);
		buf.writeBoolean(isWorking);
	}

	@Override
	public void deserialize(ByteBuf buf) {
		power = buf.readLong();
		int amount = buf.readInt();
		tank.setFluid(amount > 0 ? new FluidStack(ModForgeFluids.gas, amount) : null);
		warning = buf.readByte();
		isWorking = buf.readBoolean();
	}

	@Override
	public int[] getAccessibleSlotsFromSide(EnumFacing e) {
		return new int[] { 0, 1, 2 };
	}

	@Override
	public boolean canInsertItem(int slot, net.minecraft.item.ItemStack stack, int amount) {
		return slot == 0 || slot == 1;
	}

	@Override
	public boolean canExtractItem(int slot, net.minecraft.item.ItemStack stack, int amount) {
		return slot == 2;
	}

	@Override
	public AxisAlignedBB getRenderBoundingBox() {
		return new AxisAlignedBB(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + 4, pos.getZ() + 1);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public double getMaxRenderDistanceSquared() {
		return 65536.0D;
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
		return MAX_POWER;
	}

	@Override
	public IFluidTankProperties[] getTankProperties() {
		return new IFluidTankProperties[] { tank.getTankProperties()[0] };
	}

	@Override
	public int fill(FluidStack resource, boolean doFill) {
		return 0;
	}

	@Override
	public FluidStack drain(FluidStack resource, boolean doDrain) {
		if(resource == null || resource.getFluid() != ModForgeFluids.gas) return null;
		return tank.drain(resource.amount, doDrain);
	}

	@Override
	public FluidStack drain(int maxDrain, boolean doDrain) {
		return tank.drain(maxDrain, doDrain);
	}

	private boolean isOutputSide(EnumFacing side) {
		return side != null && side == getFacing();
	}

	@Override
	public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
		if(capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) {
			return isOutputSide(facing);
		}
		return super.hasCapability(capability, facing);
	}

	@Override
	public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
		if(capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) {
			return isOutputSide(facing) ? CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(this) : null;
		}
		return super.getCapability(capability, facing);
	}
}
