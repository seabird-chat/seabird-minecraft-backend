package chat.seabird.seabird_minecraft_backend.common;

// What the seabird side needs from the game. Each Minecraft version
// implements it. Both methods are called from gRPC threads.
public interface MinecraftBridge {
    // Shows a chat message from seabird to every player.
    void broadcastMessage(String sender, String text);

    // Shows an action (/me) from seabird to every player.
    void broadcastAction(String sender, String text);
}
