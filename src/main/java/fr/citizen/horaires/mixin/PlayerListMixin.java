package fr.citizen.horaires.mixin;

import com.mojang.authlib.GameProfile;
import fr.citizen.horaires.CitizenHoraires;
import java.net.SocketAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({PlayerList.class})
public abstract class PlayerListMixin {
   @Inject(
      method = {"canPlayerLogin"},
      at = {@At("RETURN")},
      cancellable = true
   )
   private void citizenhoraires$horaires(SocketAddress adresse, GameProfile profil, CallbackInfoReturnable<Component> cir) {
      if (cir.getReturnValue() == null) {
         if (!CitizenHoraires.peutRejoindre(profil)) {
            CitizenHoraires.LOGGER.info("[CitizenHoraires] Connexion refusée (serveur fermé) : {}", profil.getName());
            cir.setReturnValue(CitizenHoraires.messageExclusion());
         }
      }
   }
}
