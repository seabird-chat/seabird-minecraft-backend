//? if neoforge {
package chat.seabird.seabird_minecraft_backend;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.CommandEvent;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.LogManager;

@Mod(SeabirdMod.MOD_ID)
public class SeabirdEntrypointNeoforge {
    private static final Logger LOGGER = LogManager.getLogger();

    public SeabirdEntrypointNeoforge() {
        LOGGER.info("Bootstrapping SeabirdMod from Neoforge");
        SeabirdMod.init(FMLPaths.CONFIGDIR.get());

        IEventBus bus = NeoForge.EVENT_BUS;
        bus.addListener(ServerStartingEvent.class, e -> SeabirdMod.setServer(e.getServer()));
        bus.addListener(ServerStoppedEvent.class, e -> SeabirdMod.setServer(null));

        bus.addListener(PlayerEvent.PlayerLoggedInEvent.class, e -> MinecraftHooks.playerJoined(e.getEntity()));
        bus.addListener(PlayerEvent.PlayerLoggedOutEvent.class, e -> MinecraftHooks.playerLeft(e.getEntity()));
        bus.addListener(AdvancementEvent.AdvancementEarnEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer player) {
                MinecraftHooks.advancement(player, e.getAdvancement());
            }
        });

        // These can be cancelled, so listen last and only report what
        // actually went through.
        bus.addListener(EventPriority.LOWEST, ServerChatEvent.class,
                e -> MinecraftHooks.chat(e.getPlayer(), e.getMessage()));
        bus.addListener(EventPriority.LOWEST, CommandEvent.class,
                e -> MinecraftHooks.command(e.getParseResults()));
        bus.addListener(EventPriority.LOWEST, LivingDeathEvent.class,
                e -> MinecraftHooks.livingDied(e.getEntity(), e.getSource()));
    }
}
//?}
