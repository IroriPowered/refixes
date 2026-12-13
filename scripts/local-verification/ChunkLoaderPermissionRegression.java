package local.hyinit.verify;

import static local.hyinit.verify.RegressionRunner.require;

import cc.irori.refixes.command.ChunkLoaderCommand;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.AbstractCommand;
import com.hypixel.hytale.server.core.command.system.CommandManager;
import com.hypixel.hytale.server.core.command.system.CommandSender;
import java.util.Set;
import java.util.UUID;

public final class ChunkLoaderPermissionRegression {

    public static void main(String[] args) {
        ChunkLoaderCommand root = new ChunkLoaderCommand(null);
        root.setOwner(new CommandManager());
        for (String name : new String[] {"add", "remove", "list"}) {
            AbstractCommand sub = root.getSubCommands().get(name);
            require(sub != null, "/chunkloader has no " + name + " subcommand");
            String documented = "hytale.command.refixes.chunkloader." + name;
            require(sub.hasPermission(new Sender(Set.of(documented))),
                    "/chunkloader " + name + " refuses a player who holds " + documented);
            require(!sub.hasPermission(new Sender(Set.of())), "/chunkloader " + name + " is open to everyone");
        }
        System.out.println("ChunkLoaderPermissionRegression passed");
    }

    private record Sender(Set<String> permissions) implements CommandSender {
        @Override
        public boolean hasPermission(String id) {
            return permissions.contains(id);
        }

        @Override
        public boolean hasPermission(String id, boolean def) {
            return permissions.contains(id) || def;
        }

        @Override
        public String getUsername() {
            return "leaf-only";
        }

        @Override
        public UUID getUuid() {
            return new UUID(0, 1);
        }

        @Override
        public void sendMessage(Message message) {}
    }
}
