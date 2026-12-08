package chat.seabird.seabird_minecraft_backend.common;

// What the seabird side needs from the game. Each Minecraft version
// implements it.
public interface MinecraftBridge {
    // Shows a chat message from seabird to every player. Called from gRPC
    // threads.
    void broadcast(String sender, String text);
}
