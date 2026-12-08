package chat.seabird.seabird_minecraft_backend.common;

import chat.seabird.seabird_minecraft_backend.common.events.AdvancementEvent;
import chat.seabird.seabird_minecraft_backend.common.events.CommandEvent;
import chat.seabird.seabird_minecraft_backend.common.events.EmoteEvent;
import chat.seabird.seabird_minecraft_backend.common.events.MessageReceivedEvent;
import chat.seabird.seabird_minecraft_backend.common.events.PlayerDiedEvent;
import chat.seabird.seabird_minecraft_backend.common.events.PlayerJoinedEvent;
import chat.seabird.seabird_minecraft_backend.common.events.PlayerLeftEvent;
import chat.seabird.seabird_minecraft_backend.common.events.SystemMessageEvent;
import com.google.gson.Gson;
import io.coded.seabird.chat_ingest.ChatIngestGrpc;
import io.coded.seabird.chat_ingest.SeabirdChatIngest;
import io.coded.seabird.common.Common;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.stub.StreamObserver;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.FileReader;
import java.nio.file.Path;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.TimeUnit;

// The seabird side of the mod: config, the connection to seabird-core, and
// turning game events into chat events. It must not use Minecraft types, so
// every version shares it unchanged.
public class SeabirdBackend {
    static final Logger LOGGER = LogManager.getLogger();
    static Config config;
    static MinecraftBridge bridge;
    // Chat events are added to the back so they're sent in order. Stream errors
    // go to the front so a dead stream is torn down before anything else is
    // written to it.
    static LinkedBlockingDeque<Object> outgoingQueue = new LinkedBlockingDeque<>();

    // Proxies in front of seabird-core (Caddy 2.11.6+ defaults to 1m) drop
    // request streams that upload nothing for too long.
    private static final long KEEPALIVE_SECONDS = 30;

    public static void init(Path configDir, MinecraftBridge bridge) {
        config = readConfig(configDir);
        SeabirdBackend.bridge = bridge;

        Thread grpcThread = new Thread(SeabirdBackend::runGrpc, "Seabird gRPC Client");
        // Don't keep the JVM alive after the server stops.
        grpcThread.setDaemon(true);
        grpcThread.start();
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
            if (config.backendDisplayName == null) {
                config.backendDisplayName = "Minecraft";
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

    public static void onAdvancement(AdvancementEvent advancementEvent) {
        SeabirdChatIngest.ChatEvent event = SeabirdChatIngest.ChatEvent.newBuilder()
                .setMessage(Common.MessageEvent.newBuilder()
                        .setSource(Common.ChannelSource.newBuilder()
                                .setChannelId(SeabirdBackend.config.backendChannel)
                                .setUser(Common.User.newBuilder()
                                        .setId("SYSTEM")
                                        .setDisplayName(SeabirdBackend.config.systemDisplayName)))
                        .setText(String.format(
                                "%s has made the advancement %s.",
                                advancementEvent.getPlayerName(),
                                advancementEvent.getAdvancementName()
                        ))).build();

        SeabirdBackend.outgoingQueue.addLast(event);
    }

    public static void onPlayerDied(PlayerDiedEvent playerDiedEvent) {
        SeabirdChatIngest.ChatEvent event = SeabirdChatIngest.ChatEvent.newBuilder()
                .setMessage(Common.MessageEvent.newBuilder()
                        .setSource(Common.ChannelSource.newBuilder()
                                .setChannelId(SeabirdBackend.config.backendChannel)
                                .setUser(Common.User.newBuilder()
                                        .setId("SYSTEM")
                                        .setDisplayName(SeabirdBackend.config.systemDisplayName)))
                        .setText(playerDiedEvent.getDeathMessage())).build();

        SeabirdBackend.outgoingQueue.addLast(event);
    }

    public static void onPlayerJoined(PlayerJoinedEvent playerJoinedEvent) {
        SeabirdChatIngest.ChatEvent event = SeabirdChatIngest.ChatEvent.newBuilder()
                .setMessage(Common.MessageEvent.newBuilder()
                        .setSource(Common.ChannelSource.newBuilder()
                                .setChannelId(SeabirdBackend.config.backendChannel)
                                .setUser(Common.User.newBuilder()
                                        .setId("SYSTEM")
                                        .setDisplayName(SeabirdBackend.config.systemDisplayName)))
                        .setText(String.format("%s joined the server.", playerJoinedEvent.getPlayerName()))).build();

        SeabirdBackend.outgoingQueue.addLast(event);
    }

    public static void onPlayerLeft(PlayerLeftEvent playerLeftEvent) {
        SeabirdChatIngest.ChatEvent event = SeabirdChatIngest.ChatEvent.newBuilder()
                .setMessage(Common.MessageEvent.newBuilder()
                        .setSource(Common.ChannelSource.newBuilder()
                                .setChannelId(SeabirdBackend.config.backendChannel)
                                .setUser(Common.User.newBuilder()
                                        .setId("SYSTEM")
                                        .setDisplayName(SeabirdBackend.config.systemDisplayName)))
                        .setText(String.format("%s left the server.", playerLeftEvent.getPlayerName()))).build();

        SeabirdBackend.outgoingQueue.addLast(event);
    }

    public static void onMessage(MessageReceivedEvent messageReceivedEvent) {
        SeabirdChatIngest.ChatEvent event = SeabirdChatIngest.ChatEvent.newBuilder()
                .setMessage(Common.MessageEvent.newBuilder()
                        .setSource(Common.ChannelSource.newBuilder()
                                .setChannelId(SeabirdBackend.config.backendChannel)
                                .setUser(Common.User.newBuilder()
                                        .setId(messageReceivedEvent.getPlayerId())
                                        .setDisplayName(messageReceivedEvent.getPlayerName())))
                        .setText(messageReceivedEvent.getMessageText())).build();

        SeabirdBackend.outgoingQueue.addLast(event);
    }

    public static void onCommand(CommandEvent commandEvent) {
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
                                .setChannelId(SeabirdBackend.config.backendChannel)
                                .setUser(Common.User.newBuilder()
                                        .setId(emoteEvent.getPlayerId())
                                        .setDisplayName(emoteEvent.getPlayerName())))
                        .setText(emoteEvent.getMessage())).build();

        SeabirdBackend.outgoingQueue.addLast(event);
    }

    public static void onSystemMessage(SystemMessageEvent systemMessageEvent) {
        SeabirdChatIngest.ChatEvent event = SeabirdChatIngest.ChatEvent.newBuilder()
                .setMessage(Common.MessageEvent.newBuilder()
                        .setSource(Common.ChannelSource.newBuilder()
                                .setChannelId(SeabirdBackend.config.backendChannel)
                                .setUser(Common.User.newBuilder()
                                        .setId("SYSTEM")
                                        .setDisplayName(systemMessageEvent.getSender())))
                        .setText(systemMessageEvent.getText())).build();

        SeabirdBackend.outgoingQueue.addLast(event);
    }

    public static void runGrpc() {
        //noinspection InfiniteLoopStatement
        while (true) {
            try {
                LOGGER.info("Connecting to Seabird Core at {}:{}", SeabirdBackend.config.seabirdHost, SeabirdBackend.config.seabirdPort);
                ManagedChannelBuilder<?> builder = ManagedChannelBuilder.forAddress(SeabirdBackend.config.seabirdHost, SeabirdBackend.config.seabirdPort);
                if (SeabirdBackend.config.seabirdTls) {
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

                        // This backend only supports SEND_MESSAGE and PERFORM_ACTION.
                        switch (event.getInnerCase()) {
                            case SEND_MESSAGE -> {
                                SeabirdChatIngest.SendMessageChatRequest req = event.getSendMessage();
                                String sender = SeabirdBackend.senderName(req.getAuthor(), req.getAuthorBackend());
                                SeabirdBackend.bridge.broadcastMessage(sender, req.getText());
                                success = true;
                            }
                            case PERFORM_ACTION -> {
                                SeabirdChatIngest.PerformActionChatRequest req = event.getPerformAction();
                                String sender = SeabirdBackend.senderName(req.getAuthor(), req.getAuthorBackend());
                                SeabirdBackend.bridge.broadcastAction(sender, req.getText());
                                success = true;
                            }
                            default -> LOGGER.warn("Unknown or unsupported request type");
                        }

                        // If the event needed a response, make sure we respond.
                        String id = event.getId();
                        if (!id.equals("")) {
                            if (success) {
                                SeabirdBackend.outgoingQueue.addLast(SeabirdChatIngest.ChatEvent.newBuilder().setId(id).setSuccess(SeabirdChatIngest.SuccessChatEvent.newBuilder()).build());
                            } else {
                                SeabirdBackend.outgoingQueue.addLast(SeabirdChatIngest.ChatEvent.newBuilder().setId(id).setFailed(SeabirdChatIngest.FailedChatEvent.newBuilder()).build());
                            }
                        }
                    }

                    @Override
                    public void onError(Throwable t) {
                        SeabirdBackend.outgoingQueue.addFirst(t);
                    }

                    @Override
                    public void onCompleted() {
                        SeabirdBackend.outgoingQueue.addFirst(new Error("seabird-core ended the stream"));
                    }
                });

                try {
                    // Send the first hello event.
                    output.onNext(
                            SeabirdChatIngest.ChatEvent.newBuilder()
                                    .setHello(SeabirdChatIngest.HelloChatEvent.newBuilder()
                                            .setBackendInfo(SeabirdChatIngest.HelloChatEvent.Backend.newBuilder()
                                                    .setType("minecraft")
                                                    .setId(config.backendId)
                                                    .setDisplayName(config.backendDisplayName))
                                            // Relayed chat shows who sent it; see senderName.
                                            .addFeatures(SeabirdChatIngest.BackendFeature.BACKEND_FEATURE_AUTHOR)).build());

                    // Core forgets a backend's channels when its stream ends,
                    // so every stream announces the server's one channel.
                    output.onNext(
                            SeabirdChatIngest.ChatEvent.newBuilder()
                                    .setJoinChannel(SeabirdChatIngest.JoinChannelChatEvent.newBuilder()
                                            .setChannelId(config.backendChannel)
                                            .setDisplayName(config.backendChannel)).build());

                    while (true) {
                        // Now that we're here, we need to wait for items on the queue, and push them out as chat events.
                        Object event = SeabirdBackend.outgoingQueue.poll(KEEPALIVE_SECONDS, TimeUnit.SECONDS);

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
                SeabirdBackend.sleepNoFail(1000);
            } catch (Throwable e) {
                LOGGER.warn("Exception while handling gRPC connection, restarting connection in 1 second: {}", (Object) e);
                SeabirdBackend.sleepNoFail(1000);
            }
        }
    }

    // Who to show a message from seabird as, such as "alice (Discord)". Core
    // only sets an author for chat relayed from other backends, so anything
    // else comes from a plugin.
    static String senderName(Common.User author, Common.Backend authorBackend) {
        String name = author.getDisplayName();
        if (name.isEmpty()) {
            return "seabird";
        }

        String backend = authorBackend.getDisplayName();
        if (backend.isEmpty()) {
            backend = authorBackend.getType();
        }
        return backend.isEmpty() ? name : name + " (" + backend + ")";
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
        String backendDisplayName;
        String backendChannel;
        String systemDisplayName;
    }
}

