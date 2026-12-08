# seabird-minecraft-backend

A Fabric and NeoForge mod that exposes a Minecraft server as a seabird chat
backend. It needs Fabric API on Fabric and nothing extra on NeoForge.

## Configuring

The mod reads `config/seabird-minecraft-backend.json` from the server
directory:

```json
{
  "seabirdHost": "api.seabird.chat",
  "seabirdPort": 443,
  "seabirdToken": "sbt_...",
  "backendId": "minecraft",
  "backendChannel": "minecraft",
  "systemDisplayName": "Minecraft"
}
```

Only `seabirdToken` is required; the rest default to the values shown. Set
`"seabirdTls": false` to connect to a local seabird-core, which serves
plaintext gRPC.
