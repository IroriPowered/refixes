package cc.irori.refixes.service;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
public final class ChunkLoaderService {
public final Set<String> kept=ConcurrentHashMap.newKeySet();
public boolean hasKeptChunks(String worldName) {return kept.contains(worldName);}
}
