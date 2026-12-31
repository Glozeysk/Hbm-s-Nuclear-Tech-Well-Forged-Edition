package com.hbm.tileentity.machine;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.machine.MachineGasWell;
import com.hbm.config.MachineConfig;
import com.hbm.forgefluid.ModForgeFluids;
import com.hbm.lib.HBMSoundHandler;
import com.hbm.main.MainRegistry;
import com.hbm.saveddata.OilReservoirData;
import com.hbm.sound.AudioWrapper;
import com.hbm.tileentity.IBufPacketReceiver;
import com.hbm.tileentity.TileEntityLoadedBase;

import api.hbm.energy.IEnergyUser;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Natural gas wellhead. It has no internal battery or fluid buffer and no GUI:
 * it consumes HE directly from the cable network per operation and pushes produced
 * gas straight out through its facing side into connected pipes or tanks.
 * Storage is left entirely to the player's tanks. Like the oil derrick, it drills
 * a pipe column down block by block, then extracts one connected gas shale block
 * per operation from its own chunk.
 */
public class TileEntityMachineGasWell extends TileEntityLoadedBase implements ITickable, IEnergyUser, IBufPacketReceiver, IFluidHandler {

	public static final int MAX_DRILL_DEPTH = 250;
	public static final int STATUS_EXTRACTING = 0;
	public static final int STATUS_DRILLING = 1;
	public static final int STATUS_DEPLETED = 2;
	public static final int STATUS_NO_POWER_OR_FULL = 3;

	public int age;
	public int warning;
	public boolean isWorking;
	/** Only holds the power needed for the next operation; not saved and not shown. */
	private long operationPower;
	private AudioWrapper audio;

	public TileEntityMachineGasWell() {
		super();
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

	/** Client-synced operating state shown in the hover overlay. */
	public int getStatus() {
		if(warning == 1) return STATUS_NO_POWER_OR_FULL;
		if(warning == 2) return STATUS_DEPLETED;
		return isWorking ? STATUS_EXTRACTING : STATUS_DRILLING;
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		age = nbt.getInteger("age");
	}

	@Override
	public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
		nbt.setInteger("age", age);
		return super.writeToNBT(nbt);
	}

	@Override
	public void update() {
		if(world.isRemote) {
			updateClientAudio();
			return;
		}

		int prevWarning = warning;
		boolean prevWorking = isWorking;

		this.updateStandardConnections(world, pos);

		int timer = Math.max(1, MachineConfig.delayPerOperationGasWell);
		age++;
		if(age >= timer) {
			age = 0;
			tryWork();
		}

		networkPackNT(50);

		if(prevWarning != warning || prevWorking != isWorking) {
			markDirty();
		}
	}

	private void tryWork() {
		int cost = Math.max(0, MachineConfig.powerConsumptionPerOperationGasWell);
		int gasMin = Math.max(1, MachineConfig.gasPerDepositBlockMinGasWell);
		int gasExtra = Math.max(0, MachineConfig.gasPerDepositBlockMaxExtraGasWell);
		int gas = gasMin + (gasExtra > 0 ? world.rand.nextInt(gasExtra) : 0);

		if(operationPower < cost) {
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
				BlockPos target = findGasTarget(p);
				if(target == null) {
					isWorking = false;
					warning = 2;
					return;
				}
				// No internal buffer: the full operation output must fit into the connected tank/pipe.
				if(!outputGas(gas)) {
					isWorking = false;
					warning = 1;
					return;
				}

				operationPower -= cost;
				world.setBlockState(target, ModBlocks.ore_gneiss_gas_empty.getDefaultState(), 3);
				OilReservoirData.invalidateChunk(world, pos.getX() >> 4, pos.getZ() >> 4);
				isWorking = true;
				warning = 0;
				return;
			}

			boolean drillable = block.isReplaceable(world, p) || block.getExplosionResistance(null) < 1000.0F;
			if(drillable && block != ModBlocks.ore_oil && block != ModBlocks.ore_oil_empty
					&& block != ModBlocks.ore_bedrock_oil && block != ModBlocks.ore_bedrock_block) {
				world.setBlockState(p, ModBlocks.oil_pipe.getDefaultState(), 3);
				operationPower -= cost;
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

	/** Pushes the produced gas directly into the fluid handler on the pipe-facing side. */
	private boolean outputGas(int amount) {
		TileEntity te = world.getTileEntity(pos.offset(getFacing()));
		if(te == null) return false;

		IFluidHandler handler = te.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, getFacing().getOpposite());
		if(handler == null) {
			handler = te.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null);
		}
		if(handler == null) return false;

		try {
			FluidStack stack = new FluidStack(ModForgeFluids.gas, amount);
			if(handler.fill(stack, false) < amount) return false;
			return handler.fill(stack, true) >= amount;
		} catch(Throwable t) {
			return false;
		}
	}

	/**
	 * Same connected-ore logic as the oil derrick, restricted to this wellhead's own chunk.
	 * Picks exactly one gas shale block connected to the already-depleted vein.
	 */
	private BlockPos findGasTarget(BlockPos start) {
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

		if(targets.isEmpty()) return null;
		return targets.get(world.rand.nextInt(targets.size()));
	}

	private static boolean inOwnChunk(BlockPos p, int chunkX, int chunkZ) {
		return (p.getX() >> 4) == chunkX && (p.getZ() >> 4) == chunkZ;
	}

	private void updateClientAudio() {
		if(isWorking) {
			if(audio == null) {
				audio = MainRegistry.proxy.getLoopedSound(HBMSoundHandler.gasWellHiss, SoundCategory.BLOCKS,
						pos.getX() + 0.5F, pos.getY() + 0.5F, pos.getZ() + 0.5F, 0.65F, 1.0F);
				audio.updateVolume(0.65F);
				audio.updatePitch(1.0F);
				audio.updateRange(20.0F);
				audio.startSound();
			}
		} else if(audio != null) {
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

	@Override
	public void onChunkUnload() {
		if(audio != null) {
			audio.stopSound();
			audio = null;
		}
		super.onChunkUnload();
	}

	@Override
	public void serialize(ByteBuf buf) {
		buf.writeByte(warning);
		buf.writeBoolean(isWorking);
	}

	@Override
	public void deserialize(ByteBuf buf) {
		warning = buf.readByte();
		isWorking = buf.readBoolean();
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
		operationPower = Math.max(0L, Math.min(getMaxPower(), i));
	}

	@Override
	public long getPower() {
		return operationPower;
	}

	@Override
	public long getMaxPower() {
		// Only enough transient power for a single operation; the well does not store energy.
		return Math.max(1L, MachineConfig.powerConsumptionPerOperationGasWell);
	}

	@Override
	public IFluidTankProperties[] getTankProperties() {
		// No internal fluid buffer; this capability only marks the output pipe port for ducts.
		return new IFluidTankProperties[0];
	}

	@Override
	public int fill(FluidStack resource, boolean doFill) {
		return 0;
	}

	@Override
	public FluidStack drain(FluidStack resource, boolean doDrain) {
		return null;
	}

	@Override
	public FluidStack drain(int maxDrain, boolean doDrain) {
		return null;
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
