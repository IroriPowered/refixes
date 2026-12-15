package com.hypixel.hytale.server.core.io;
import com.hypixel.hytale.protocol.ToClientPacket;
import java.util.ArrayList;
import java.util.List;
public class PacketHandler {
public final List<ToClientPacket> sent=new ArrayList<>();
public void writeNoCache(ToClientPacket packet) {sent.add(packet);}
}
