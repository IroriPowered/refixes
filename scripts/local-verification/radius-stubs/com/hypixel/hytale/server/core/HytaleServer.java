package com.hypixel.hytale.server.core;
public final class HytaleServer {
private static final HytaleServer INSTANCE=new HytaleServer();
public volatile HytaleServerConfig config=new HytaleServerConfig();
public static HytaleServer get() {return INSTANCE;}
public HytaleServerConfig getConfig() {return config;}
public boolean shuttingDown;
public boolean isShuttingDown() {return shuttingDown;}
}
