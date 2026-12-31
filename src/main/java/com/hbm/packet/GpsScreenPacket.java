package com.hbm.packet;

import com.hbm.render.GpsScreenRenderer;

import io.netty.buffer.ByteBuf;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

public class GpsScreenPacket implements IMessage {

	public int[] xs;
	public int[] zs;
	public byte[] types;
	public byte[] sizes;
	public byte filter;
	public int ttlTicks;

	public GpsScreenPacket() { }

	public GpsScreenPacket(int[] xs, int[] zs, byte[] types, byte[] sizes, int filter, int ttlTicks) {
		this.xs = xs;
		this.zs = zs;
		this.types = types;
		this.sizes = sizes;
		this.filter = (byte) filter;
		this.ttlTicks = ttlTicks;
	}

	@Override
	public void fromBytes(ByteBuf buf) {
		filter = buf.readByte();
		ttlTicks = buf.readUnsignedShort();
		int count = buf.readUnsignedShort();
		xs = new int[count];
		zs = new int[count];
		types = new byte[count];
		sizes = new byte[count];
		for(int i = 0; i < count; i++) {
			xs[i] = buf.readInt();
			zs[i] = buf.readInt();
			types[i] = buf.readByte();
			sizes[i] = buf.readByte();
		}
	}

	@Override
	public void toBytes(ByteBuf buf) {
		int count = xs == null ? 0 : xs.length;
		buf.writeByte(filter);
		buf.writeShort(Math.max(0, Math.min(65535, ttlTicks)));
		buf.writeShort(count);
		for(int i = 0; i < count; i++) {
			buf.writeInt(xs[i]);
			buf.writeInt(zs[i]);
			buf.writeByte(types[i]);
			buf.writeByte(sizes != null && i < sizes.length ? sizes[i] : 3);
		}
	}

	public static class Handler implements IMessageHandler<GpsScreenPacket, IMessage> {

		@Override
		@SideOnly(Side.CLIENT)
		public IMessage onMessage(GpsScreenPacket message, MessageContext ctx) {
			Minecraft.getMinecraft().addScheduledTask(() -> GpsScreenRenderer.setMarkers(message.xs, message.zs, message.types, message.sizes, message.filter, message.ttlTicks));
			return null;
		}
	}
}
