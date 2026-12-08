//? if fabric {
/*package chat.seabird.seabird_minecraft_backend.mixin;

import chat.seabird.seabird_minecraft_backend.MinecraftHooks;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//? if >=1.20.2 {
import net.minecraft.advancements.AdvancementHolder;
//?} else {
/^import net.minecraft.advancements.Advancement;
^///?}

// Fabric API has no advancement event, so hook the point where vanilla grants
// the rewards. This only runs once per advancement, when it's completed.
@Mixin(PlayerAdvancements.class)
public class PlayerAdvancementsMixin {
    @Shadow
    private ServerPlayer player;

    @Inject(
            method = "award",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/advancements/AdvancementRewards;grant(Lnet/minecraft/server/level/ServerPlayer;)V",
                    shift = At.Shift.AFTER))
    //? if >=1.20.2 {
    private void seabird$onAward(AdvancementHolder advancement, String criterion, CallbackInfoReturnable<Boolean> cir) {
    //?} else {
    /^private void seabird$onAward(Advancement advancement, String criterion, CallbackInfoReturnable<Boolean> cir) {
    ^///?}
        MinecraftHooks.advancement(player, advancement);
    }
}
*///?}
