package chat.seabird.seabird_minecraft_backend;

import chat.seabird.seabird_minecraft_backend.events.AdvancementEvent;
import chat.seabird.seabird_minecraft_backend.events.CommandEvent;
import chat.seabird.seabird_minecraft_backend.events.EmoteEvent;
import chat.seabird.seabird_minecraft_backend.events.MessageReceivedEvent;
import chat.seabird.seabird_minecraft_backend.events.PlayerDiedEvent;
import chat.seabird.seabird_minecraft_backend.events.PlayerJoinedEvent;
import chat.seabird.seabird_minecraft_backend.events.PlayerLeftEvent;
import chat.seabird.seabird_minecraft_backend.events.SystemMessageEvent;
import com.google.gson.Gson;
import io.coded.seabird.chat_ingest.ChatIngestGrpc;
import io.coded.seabird.chat_ingest.SeabirdChatIngest;
import io.coded.seabird.common.Common;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.stub.StreamObserver;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.FileReader;
import java.nio.file.Path;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.TimeUnit;

public class SeabirdMod {
    public static final String MOD_ID = "seabird_minecraft_backend";
    static final Logger LOGGER = LogManager.getLogger();
    static Config config;
    // Set by the loader entrypoints while a server is running.
    private static volatile MinecraftServer server;
    // Chat events are added to the back so they're sent in order. Stream errors
    // go to the front so a dead stream is torn down before anything else is
    // written to it.
    static LinkedBlockingDeque<Object> outgoingQueue = new LinkedBlockingDeque<>();

    // Proxies in front of seabird-core (Caddy 2.11.6+ defaults to 1m) drop
    // request streams that upload nothing for too long.
    private static final long KEEPALIVE_SECONDS = 30;

    public static void init(Path configDir) {
        config = readConfig(configDir);

        Thread grpcThread = new Thread(SeabirdMod::runGrpc, "Seabird gRPC Client");
        // Don't keep the JVM alive after the server stops.
        grpcThread.setDaemon(true);
        grpcThread.start();
    }

    public static void setServer(MinecraftServer server) {
        SeabirdMod.server = server;
    }

    private static Config readConfig(Path configDir) {
        try {
            Gson gson = new Gson();

            Path configPath = configDir.resolve("seabird-minecraft-backend.json");

            Config config = gson.fromJson(new FileReader(configPath.toString()), Config.class);

            if (config.seabirdHost == null) {
                config.seabirdHost = "api.seabird.chat";
            }
            if (config.seabirdPort == 0) {
                config.seabirdPort = 443;
            }
            if (config.seabirdTls == null) {
                config.seabirdTls = true;
            }
            if (config.seabirdToken == null) {
                throw new Error("cannot start without seabirdToken");
            }
            if (config.backendId == null) {
                config.backendId = "minecraft";
            }
            if (config.backendChannel == null) {
                config.backendChannel = "minecraft";
            }
            if (config.systemDisplayName == null) {
                config.systemDisplayName = "Minecraft";
            }

            return config;
        } catch (Exception e) {
            LOGGER.fatal("failed to load config: {}", (Object) e);
            return null;
        }
    }

    static void onAdvancement(AdvancementEvent advancementEvent) {
        SeabirdChatIngest.ChatEvent event = SeabirdChatIngest.ChatEvent.newBuilder()
                .setMessage(Common.MessageEvent.newBuilder()
                        .setSource(Common.ChannelSource.newBuilder()
                                .setChannelId(SeabirdMod.config.backendChannel)
                                .setUser(Common.User.newBuilder()
                                        .setId("SYSTEM")
                                        .setDisplayName(SeabirdMod.config.systemDisplayName)))
                        .setText(String.format(
                                "%s has made the advancement %s.",
                                advancementEvent.getPlayerName(),
                                advancementEvent.getAdvancementName()
                        ))).build();

        SeabirdMod.outgoingQueue.addLast(event);
    }

    static void onPlayerDied(PlayerDiedEvent playerDiedEvent) {
        SeabirdChatIngest.ChatEvent event = SeabirdChatIngest.ChatEvent.newBuilder()
                .setMessage(Common.MessageEvent.newBuilder()
                        .setSource(Common.ChannelSource.newBuilder()
                                .setChannelId(SeabirdMod.config.backendChannel)
                                .setUser(Common.User.newBuilder()
                                        .setId("SYSTEM")
                                        .setDisplayName(SeabirdMod.config.systemDisplayName)))
                        .setText(playerDiedEvent.getDeathMessage())).build();

        SeabirdMod.outgoingQueue.addLast(event);
    }

    static void onPlayerJoined(PlayerJoinedEvent playerJoinedEvent) {
        SeabirdChatIngest.ChatEvent event = SeabirdChatIngest.ChatEvent.newBuilder()
                .setMessage(Common.MessageEvent.newBuilder()
                        .setSource(Common.ChannelSource.newBuilder()
                                .setChannelId(SeabirdMod.config.backendChannel)
                                .setUser(Common.User.newBuilder()
                                        .setId("SYSTEM")
                                        .setDisplayName(SeabirdMod.config.systemDisplayName)))
                        .setText(String.format("%s joined the server.", playerJoinedEvent.getPlayerName()))).build();

        SeabirdMod.outgoingQueue.addLast(event);
    }

    static void onPlayerLeft(PlayerLeftEvent playerLeftEvent) {
        SeabirdChatIngest.ChatEvent event = SeabirdChatIngest.ChatEvent.newBuilder()
                .setMessage(Common.MessageEvent.newBuilder()
                        .setSource(Common.ChannelSource.newBuilder()
                                .setChannelId(SeabirdMod.config.backendChannel)
                                .setUser(Common.User.newBuilder()
                                        .setId("SYSTEM")
                                        .setDisplayName(SeabirdMod.config.systemDisplayName)))
                        .setText(String.format("%s left the server.", playerLeftEvent.getPlayerName()))).build();

        SeabirdMod.outgoingQueue.addLast(event);
    }

    public static void onMessage(MessageReceivedEvent messageReceivedEvent) {
        SeabirdChatIngest.ChatEvent event = SeabirdChatIngest.ChatEvent.newBuilder()
                .setMessage(Common.MessageEvent.newBuilder()
                        .setSource(Common.ChannelSource.newBuilder()
                                .setChannelId(SeabirdMod.config.backendChannel)
                                .setUser(Common.User.newBuilder()
                                        .setId(messageReceivedEvent.getPlayerId())
                                        .setDisplayName(messageReceivedEvent.getPlayerName())))
                        .setText(messageReceivedEvent.getMessageText())).build();

        SeabirdMod.outgoingQueue.addLast(event);
    }

    static void onCommand(CommandEvent commandEvent) {
        switch (commandEvent.getCommandName()) {
            case "me" -> {
                if (commandEvent.getPlayerId() == null || commandEvent.getPlayerName() == null) {
                    return;
                }
                String message = String.join(" ", commandEvent.getArguments());
                EmoteEvent event = new EmoteEvent(commandEvent.getPlayerId(), commandEvent.getPlayerName(), message);
                onEmote(event);
            }
            case "say" -> {
                String text = String.join(" ", commandEvent.getArguments());
                SystemMessageEvent event = new SystemMessageEvent(commandEvent.getSenderDisplayName(), text);
                onSystemMessage(event);
            }
        }
    }

    public static void onEmote(EmoteEvent emoteEvent) {
        SeabirdChatIngest.ChatEvent event = SeabirdChatIngest.ChatEvent.newBuilder()
                .setAction(Common.ActionEvent.newBuilder()
                        .setSource(Common.ChannelSource.newBuilder()
                                .setChannelId(SeabirdMod.config.backendChannel)
                                .setUser(Common.User.newBuilder()
                                        .setId(emoteEvent.getPlayerId())
                                        .setDisplayName(emoteEvent.getPlayerName())))
                        .setText(emoteEvent.getMessage())).build();

        SeabirdMod.outgoingQueue.addLast(event);
    }

    public static void onSystemMessage(SystemMessageEvent systemMessageEvent) {
        SeabirdChatIngest.ChatEvent event = SeabirdChatIngest.ChatEvent.newBuilder()
                .setMessage(Common.MessageEvent.newBuilder()
                        .setSource(Common.ChannelSource.newBuilder()
                                .setChannelId(SeabirdMod.config.backendChannel)
                                .setUser(Common.User.newBuilder()
                                        .setId("SYSTEM")
                                        .setDisplayName(systemMessageEvent.getSender())))
                        .setText(systemMessageEvent.getText())).build();

        SeabirdMod.outgoingQueue.addLast(event);
    }

    public static void runGrpc() {
        //noinspection InfiniteLoopStatement
        while (true) {
            try {
                LOGGER.info("Connecting to Seabird Core at {}:{}", SeabirdMod.config.seabirdHost, SeabirdMod.config.seabirdPort);
                ManagedChannelBuilder<?> builder = ManagedChannelBuilder.forAddress(SeabirdMod.config.seabirdHost, SeabirdMod.config.seabirdPort);
                if (SeabirdMod.config.seabirdTls) {
                    builder.useTransportSecurity();
                } else {
                    builder.usePlaintext();
                }
                ManagedChannel channel = builder.build();

                ChatIngestGrpc.ChatIngestStub stub = ChatIngestGrpc.newStub(channel)
                        .withCallCredentials(new AccessTokenCallCredentials(config.seabirdToken));

                StreamObserver<SeabirdChatIngest.ChatEvent> output = stub.ingestEvents(new StreamObserver<SeabirdChatIngest.ChatRequest>() {
                    @Override
                    public void onNext(SeabirdChatIngest.ChatRequest event) {
                        boolean success = false;

                        // This backend only supports SEND_MESSAGE.
                        if (event.getInnerCase() == SeabirdChatIngest.ChatRequest.InnerCase.SEND_MESSAGE) {
                            SeabirdChatIngest.SendMessageChatRequest req = event.getSendMessage();
                            SeabirdMod.sendToAll("chat.type.text", "seabird", req.getText());
                            success = true;
                        } else {
                            LOGGER.warn("Unknown or unsupported request type");
                        }

                        // If the event needed a response, make sure we respond.
                        String id = event.getId();
                        if (!id.equals("")) {
                            if (success) {
                                SeabirdMod.outgoingQueue.addLast(SeabirdChatIngest.ChatEvent.newBuilder().setId(id).setSuccess(SeabirdChatIngest.SuccessChatEvent.newBuilder()).build());
                            } else {
                                SeabirdMod.outgoingQueue.addLast(SeabirdChatIngest.ChatEvent.newBuilder().setId(id).setFailed(SeabirdChatIngest.FailedChatEvent.newBuilder()).build());
                            }
                        }
                    }

                    @Override
                    public void onError(Throwable t) {
                        SeabirdMod.outgoingQueue.addFirst(t);
                    }

                    @Override
                    public void onCompleted() {
                        SeabirdMod.outgoingQueue.addFirst(new Error("seabird-core ended the stream"));
                    }
                });

                try {
                    // Send the first hello event.
                    output.onNext(
                            SeabirdChatIngest.ChatEvent.newBuilder()
                                    .setHello(SeabirdChatIngest.HelloChatEvent.newBuilder()
                                            .setBackendInfo(Common.Backend.newBuilder()
                                                    .setType("minecraft").setId(config.backendId))).build());

                    // Core forgets a backend's channels when its stream ends,
                    // so every stream announces the server's one channel.
                    output.onNext(
                            SeabirdChatIngest.ChatEvent.newBuilder()
                                    .setJoinChannel(SeabirdChatIngest.JoinChannelChatEvent.newBuilder()
                                            .setChannelId(config.backendChannel)
                                            .setDisplayName(config.backendChannel)).build());

                    while (true) {
                        // Now that we're here, we need to wait for items on the queue, and push them out as chat events.
                        Object event = SeabirdMod.outgoingQueue.poll(KEEPALIVE_SECONDS, TimeUnit.SECONDS);

                        // There's no heartbeat message, but core ignores a
                        // Success event that isn't tied to a request.
                        if (event == null) {
                            event = SeabirdChatIngest.ChatEvent.newBuilder()
                                    .setSuccess(SeabirdChatIngest.SuccessChatEvent.newBuilder())
                                    .build();
                        }

                        if (event instanceof SeabirdChatIngest.ChatEvent) {
                            output.onNext((SeabirdChatIngest.ChatEvent) event);
                        } else if (event instanceof Throwable) {
                            throw (Throwable) event;
                        } else {
                            throw new Error(String.format("Unknown event type: %s", event));
                        }
                    }
                } finally {
                    channel.shutdown();
                    channel.awaitTermination(1, TimeUnit.SECONDS);
                }
            } catch (InterruptedException e) {
                LOGGER.warn("Lost connection to Seabird Core, restarting connection in 1 second.");
                SeabirdMod.sleepNoFail(1000);
            } catch (Throwable e) {
                LOGGER.warn("Exception while handling gRPC connection, restarting connection in 1 second: {}", (Object) e);
                SeabirdMod.sleepNoFail(1000);
            }
        }
    }

    private static void sendToAll(String key, Object... args) {
        // TODO: try to do the "right" thing re PlayerChatMessages
        MinecraftServer server = SeabirdMod.server;
        if (server == null) {
            LOGGER.warn("Dropping message received while the server isn't running");
            return;
        }

        // This is called from gRPC threads, so hand off to the server thread.
        Component component = Component.translatable(key, args);
        server.execute(() -> server.getPlayerList().broadcastSystemMessage(component, false));
    }

    static void sleepNoFail(long ms) {
        try {
            Thread.sleep(ms);
        } catch (Exception e) {
            LOGGER.warn("Exception while sleeping: %s", e);
        }
    }

    static class Config {
        String seabirdHost;
        int seabirdPort;
        // Defaults to true; turn off for a plaintext local seabird-core.
        Boolean seabirdTls;
        String seabirdToken;
        String backendId;
        String backendChannel;
        String systemDisplayName;
    }
}

