package cc.irori.refixes.util;
import com.hypixel.hytale.server.core.universe.world.World;
public final class TpsUtil {
public static volatile double tps=30;
private TpsUtil() {}
public static double getWorldTps(World world) {return tps;}
public static double getTargetTps(World world) {return 30;}
}
