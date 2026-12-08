//? if fabric {
/*package chat.seabird.seabird_minecraft_backend;

import chat.seabird.seabird_minecraft_backend.common.SeabirdBackend;
import chat.seabird.seabird_minecraft_backend.common.events.EmoteEvent;
import chat.seabird.seabird_minecraft_backend.common.events.SystemMessageEvent;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
//? if <1.20.5 {
/^import net.minecraft.core.registries.Registries;
^///?}

public class SeabirdEntrypointFabric implements ModInitializer {
    private static final Logger LOGGER = LogManager.getLogger();

    @Override
    public void onInitialize() {
        LOGGER.info("Bootstrapping SeabirdMod from Fabric");
        SeabirdMod.init(FabricLoader.getInstance().getConfigDir());

        ServerLifecycleEvents.SERVER_STARTING.register(SeabirdMod::setServer);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> SeabirdMod.setServer(null));

        ServerPlayConnectionEvents.JOIN.register(
                (handler, sender, server) -> MinecraftHooks.playerJoined(handler.player));
        ServerPlayConnectionEvents.DISCONNECT.register(
                (handler, server) -> MinecraftHooks.playerLeft(handler.player));

        ServerMessageEvents.CHAT_MESSAGE.register(SeabirdEntrypointFabric::onChatMessage);
        ServerMessageEvents.COMMAND_MESSAGE.register(SeabirdEntrypointFabric::onCommandMessage);

        ServerLivingEntityEvents.AFTER_DEATH.register(MinecraftHooks::livingDied);

        // Advancements have no Fabric API event; see PlayerAdvancementsMixin.
    }

    private static void onChatMessage(PlayerChatMessage message, ServerPlayer sender, ChatType.Bound params) {
        // 26.x also fires this for /me and /say, which onCommandMessage
        // already handles.
        RegistryAccess registries = sender.level().registryAccess();
        if (isChatType(registries, params, ChatType.EMOTE_COMMAND) || isChatType(registries, params, ChatType.SAY_COMMAND)) {
            return;
        }
        MinecraftHooks.chat(sender, message.decoratedContent());
    }

    // Fired for the messages /me and /say broadcast.
    private static void onCommandMessage(PlayerChatMessage message, CommandSourceStack source, ChatType.Bound params) {
        String text = message.decoratedContent().getString();
        RegistryAccess registries = source.getServer().registryAccess();

        if (isChatType(registries, params, ChatType.EMOTE_COMMAND)) {
            ServerPlayer player = source.getPlayer();
            if (player != null) {
                SeabirdBackend.onEmote(new EmoteEvent(player.getStringUUID(), MinecraftHooks.playerName(player), text));
            }
        } else if (isChatType(registries, params, ChatType.SAY_COMMAND)) {
            SeabirdBackend.onSystemMessage(new SystemMessageEvent(source.getDisplayName().getString(), text));
        }
    }

    private static boolean isChatType(RegistryAccess registries, ChatType.Bound params, ResourceKey<ChatType> key) {
        //? if >=1.20.5 {
        return params.chatType().is(key);
        //?} else {
        /^return registries.registryOrThrow(Registries.CHAT_TYPE)
                .getResourceKey(params.chatType())
                .filter(key::equals)
                .isPresent();
        ^///?}
    }
}
*///?}
