package chat.seabird.seabird_minecraft_backend;

import chat.seabird.seabird_minecraft_backend.common.MinecraftBridge;
import chat.seabird.seabird_minecraft_backend.common.SeabirdBackend;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.nio.file.Path;

// The game side of the mod, shared by every loader entrypoint.
public class SeabirdMod {
    public static final String MOD_ID = "seabird_minecraft_backend";
    private static final Logger LOGGER = LogManager.getLogger();
    // Set by the loader entrypoints while a server is running.
    private static volatile MinecraftServer server;

    public static void init(Path configDir) {
        SeabirdBackend.init(configDir, new MinecraftBridge() {
            @Override
            public void broadcastMessage(String sender, String text) {
                broadcast("chat.type.text", sender, text);
            }

            @Override
            public void broadcastAction(String sender, String text) {
                broadcast("chat.type.emote", sender, text);
            }
        });
    }

    public static void setServer(MinecraftServer server) {
        SeabirdMod.server = server;
    }

    // Shows a vanilla chat format, such as "<%s> %s", to every player.
    private static void broadcast(String key, String sender, String text) {
        // TODO: try to do the "right" thing re PlayerChatMessages
        MinecraftServer server = SeabirdMod.server;
        if (server == null) {
            LOGGER.warn("Dropping message received while the server isn't running");
            return;
        }

        // This is called from gRPC threads, so hand off to the server thread.
        Component component = Component.translatable(key, sender, text);
        server.execute(() -> server.getPlayerList().broadcastSystemMessage(component, false));
    }
}
