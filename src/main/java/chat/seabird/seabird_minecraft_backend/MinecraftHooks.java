package chat.seabird.seabird_minecraft_backend;

import chat.seabird.seabird_minecraft_backend.common.SeabirdBackend;
import chat.seabird.seabird_minecraft_backend.common.events.*;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.context.CommandContextBuilder;
import com.mojang.brigadier.context.ParsedCommandNode;
import net.minecraft.advancements.Advancement;
//? if >=1.20.2 {
import net.minecraft.advancements.AdvancementHolder;
//?}
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.List;

// Converts Minecraft objects into Seabird events. The loader entrypoints
// call these from their own event hooks.
public class MinecraftHooks {
    public static String playerName(Player player) {
        //? if >=1.21.9 {
        /*return player.getGameProfile().name();
        *///?} else {
        return player.getGameProfile().getName();
        //?}
    }

    public static void playerJoined(Player player) {
        SeabirdBackend.onPlayerJoined(new PlayerJoinedEvent(playerName(player)));
    }

    public static void playerLeft(Player player) {
        SeabirdBackend.onPlayerLeft(new PlayerLeftEvent(playerName(player)));
    }

    public static void chat(ServerPlayer player, Component message) {
        MessageReceivedEvent event = new MessageReceivedEvent(
                player.getStringUUID(), playerName(player), message.getString());
        SeabirdBackend.onMessage(event);
    }

    public static void livingDied(LivingEntity entity, DamageSource source) {
        if (entity instanceof ServerPlayer) {
            Component message = source.getLocalizedDeathMessage(entity);
            SeabirdBackend.onPlayerDied(new PlayerDiedEvent(message.getString()));
        }
    }

    //? if >=1.20.2 {
    public static void advancement(ServerPlayer player, AdvancementHolder holder) {
        Advancement advancement = holder.value();
        Component advancementName = advancement.name().orElse(null);
        DisplayInfo display = advancement.display().orElse(null);
    //?} else {
    /*public static void advancement(ServerPlayer player, Advancement advancement) {
        Component advancementName = advancement.getChatComponent();
        DisplayInfo display = advancement.getDisplay();
    *///?}

        // Recipes are reported as advancements but have no DisplayInfo.
        // Checking shouldAnnounceChat also skips the empty advancements
        // VanillaTweaks awards constantly.
        //? if >=26.1 {
        /*boolean shouldAnnounce = display != null && display.announceToChat();
        *///?} else {
        boolean shouldAnnounce = display != null && display.shouldAnnounceChat();
        //?}
        if (!shouldAnnounce || advancementName == null) {
            return;
        }

        AdvancementEvent event = new AdvancementEvent(playerName(player), advancementName.getString());
        SeabirdBackend.onAdvancement(event);
    }

    public static void command(ParseResults<CommandSourceStack> results) {
        CommandContextBuilder<CommandSourceStack> ctx = results.getContext();
        List<ParsedCommandNode<CommandSourceStack>> nodes = ctx.getNodes();

        // Normally we'd check for 1, but because what we need only has 2
        // arguments (a literal and a command argument), we can take a shortcut.
        if (nodes.size() < 2) {
            return;
        }

        CommandSourceStack src = ctx.getSource();
        String commandName = nodes.get(0).getNode().getName();

        List<String> arguments = new java.util.ArrayList<>();
        for (int i = 1; i < nodes.size(); i++) {
            arguments.add(nodes.get(i).getRange().get(results.getReader()));
        }

        String playerId = null;
        String playerName = null;
        Entity entity = src.getEntity();
        if (entity instanceof ServerPlayer player) {
            playerId = player.getStringUUID();
            playerName = playerName(player);
        }

        String senderDisplayName = src.getDisplayName().getString();

        SeabirdBackend.onCommand(new CommandEvent(commandName, arguments, playerId, playerName, senderDisplayName));
    }
}
