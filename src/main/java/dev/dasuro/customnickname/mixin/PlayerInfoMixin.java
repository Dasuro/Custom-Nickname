package dev.dasuro.customnickname.mixin;

import dev.dasuro.customnickname.config.NickConfig;
import dev.dasuro.customnickname.config.NickEntry;
import dev.dasuro.customnickname.config.StorageConfig;
import dev.dasuro.customnickname.util.NickDisplayBuilder;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.scores.PlayerTeam;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

/**
 * Mixin on PlayerListEntry itself – this is called by any tab-list implementation
 * (Vanilla, LabyMod, etc.) to retrieve the display name for a player.
 * This ensures our nickname replacement works even when a modded client
 * replaces the PlayerListHud rendering.
 */
@Mixin(PlayerInfo.class)
public class PlayerInfoMixin {

    @Inject(method = "getTabListDisplayName", at = @At("RETURN"), cancellable = true)
    private void customnickname$onGetDisplayName(CallbackInfoReturnable<Component> cir) {
        PlayerInfo self = (PlayerInfo) (Object) this;
        if (self.getProfile() == null) return;

        UUID uuid = self.getProfile().id();
        if (uuid == null) return;

        String currentName = self.getProfile().name();

        // Auto-update stored username if the player renamed
        NickConfig.updateUsernameIfChanged(uuid, currentName);

        PlayerTeam team = self.getTeam();
        MutableComponent original = cir.getReturnValue() != null ? cir.getReturnValue().copy() : null;

        NickEntry nick = NickConfig.get(uuid);
        if (nick == null) {
            if (StorageConfig.isTabTextFallback() && original != null) {
                MutableComponent fallback = NickDisplayBuilder.replaceConfiguredNamesInComponent(original, team);
                if (fallback != null) {
                    cir.setReturnValue(fallback);
                }
            }
            return;
        }

        cir.setReturnValue(NickDisplayBuilder.replaceInOriginalOrFallback(original, currentName, nick, team, true, true));
    }
}
