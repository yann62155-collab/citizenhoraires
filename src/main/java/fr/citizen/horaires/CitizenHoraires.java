package fr.citizen.horaires;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.time.Duration;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import org.slf4j.Logger;

@Mod("citizenhoraires")
public final class CitizenHoraires {
   public static final String MODID = "citizenhoraires";
   public static final Logger LOGGER = LogUtils.getLogger();
   private static volatile HoraireConfig config = HoraireConfig.parDefaut();
   private static volatile MinecraftServer serveur;
   private static volatile Planning.Etat etat;
   private static String motdOrigine;
   private static String dernierMotd;
   private static int compteurTicks;
   private static ZonedDateTime fermetureAvertie;
   private static ZonedDateTime derniereAnnonce;
   private static final Set<Integer> avertissementsFaits = new HashSet<>();

   public CitizenHoraires(IEventBus modBus) {
      NeoForge.EVENT_BUS.addListener(CitizenHoraires::onServeurDemarre);
      NeoForge.EVENT_BUS.addListener(CitizenHoraires::onServeurArrete);
      NeoForge.EVENT_BUS.addListener(CitizenHoraires::onTick);
      NeoForge.EVENT_BUS.addListener(CitizenHoraires::onConnexion);
      NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.RegisterCommandsEvent e) -> HoraireCommands.enregistrer(e.getDispatcher()));
   }

   public static HoraireConfig config() {
      return config;
   }

   public static ZonedDateTime maintenant() {
      return ZonedDateTime.now(ZoneId.of(config.fuseauHoraire));
   }

   public static void appliquer() {
      MinecraftServer s = serveur;
      if (s != null) {
         ZonedDateTime now = maintenant();
         Planning.Etat e = Planning.calculer(config, now);
         etat = e;
         Saisons.appliquer(s, config, e.ouvert());
         String motd;
         if (!config.actif) {
            motd = motdOrigine;
         } else {
            motd = Planning.remplir(config, e.ouvert() ? config.motdOuvert : config.motdFerme, e, now);
         }

         if (motd != null && !motd.equals(dernierMotd)) {
            s.setMotd(motd);
            dernierMotd = motd;
         }

         if (config.actif) {
            if (e.ouvert()) {
               if (e.fermeture() != null) {
                  if (!e.fermeture().equals(fermetureAvertie)) {
                     fermetureAvertie = e.fermeture();
                     avertissementsFaits.clear();
                  }

                  long secondes = Duration.between(now, e.fermeture()).getSeconds();
                  boolean annoncer = false;
                  ZonedDateTime due = Planning.annonceDue(config, now);
                  if (due != null && !due.equals(derniereAnnonce)) {
                     derniereAnnonce = due;
                     annoncer = true;
                  }

                  for (Integer m : config.avertissementsMinutes) {
                     if (m != null && m > 0 && secondes <= (long)m.intValue() * 60L && !avertissementsFaits.contains(m)) {
                        avertissementsFaits.add(m);
                        annoncer = true;
                     }
                  }

                  if (annoncer && secondes > 0L) {
                     long minutes = Math.max(1L, (secondes + 59L) / 60L);
                     String txt = Planning.remplir(config, config.messageAvertissement, e, now)
                        .replace("{minutes}", Long.toString(minutes))
                        .replace("{restant}", Planning.duree(secondes));
                     s.getPlayerList().broadcastSystemMessage(Component.literal(txt), false);
                  }
               }
            } else {
               List<ServerPlayer> aExclure = new ArrayList<>();

               for (ServerPlayer p : s.getPlayerList().getPlayers()) {
                  if (!estAutorise(p.getGameProfile())) {
                     aExclure.add(p);
                  }
               }

               if (!aExclure.isEmpty()) {
                  Component msg = messageExclusion();

                  for (ServerPlayer px : aExclure) {
                     LOGGER.info("[CitizenHoraires] Serveur fermé : {} est expulsé.", px.getGameProfile().getName());
                     px.connection.disconnect(msg);
                  }
               }
            }
         }
      }
   }

   public static boolean peutRejoindre(GameProfile profil) {
      if (!config.actif) {
         return true;
      } else {
         Planning.Etat e = etat;
         if (e == null) {
            e = Planning.calculer(config, maintenant());
         }

         return e.ouvert() || estAutorise(profil);
      }
   }

   public static boolean estAutorise(GameProfile profil) {
      if (profil == null) {
         return false;
      } else {
         String uuid = profil.getId() == null ? null : profil.getId().toString();
         String nom = profil.getName() == null ? "" : profil.getName();

         for (HoraireConfig.Staff st : config.staff) {
            if (uuid != null && uuid.equalsIgnoreCase(st.uuid)) {
               return true;
            }

            if (st.nom != null && st.nom.equalsIgnoreCase(nom)) {
               return true;
            }
         }

         MinecraftServer s = serveur;
         return config.opsAutorises && s != null && s.getPlayerList().isOp(profil);
      }
   }

   public static Component messageExclusion() {
      Planning.Etat e = etat;
      ZonedDateTime now = maintenant();
      if (e == null) {
         e = Planning.calculer(config, now);
      }

      return Component.literal(Planning.remplir(config, config.messageExclusion, e, now));
   }

   public static void remplacerConfig(HoraireConfig nouvelle) {
      config = nouvelle;
      fermetureAvertie = null;
      avertissementsFaits.clear();
   }

   public static void sauvegarderEtAppliquer() throws IOException {
      config.sauvegarder();
      appliquer();
   }

   private static void onServeurDemarre(ServerStartedEvent event) {
      serveur = event.getServer();
      motdOrigine = serveur.getMotd();
      dernierMotd = null;

      try {
         remplacerConfig(HoraireConfig.charger());
         LOGGER.info("[CitizenHoraires] Configuration chargée depuis {}", HoraireConfig.chemin());
      } catch (Exception var2) {
         LOGGER.error("[CitizenHoraires] Impossible de lire {} : {}. Horaires par défaut utilisés.", HoraireConfig.chemin(), var2.getMessage());
         remplacerConfig(HoraireConfig.parDefaut());
      }

      appliquer();
      Planning.Etat e = etat;
      LOGGER.info("[CitizenHoraires] Serveur actuellement {}.", e != null && e.ouvert() ? "OUVERT" : "FERMÉ");
   }

   private static void onServeurArrete(ServerStoppedEvent event) {
      Saisons.oublier();
      serveur = null;
      etat = null;
   }

   private static void onTick(Post event) {
      if (++compteurTicks >= 20) {
         compteurTicks = 0;

         try {
            appliquer();
         } catch (Exception var2) {
            LOGGER.error("[CitizenHoraires] Erreur pendant la mise à jour des horaires", var2);
         }
      }
   }

   private static void onConnexion(PlayerLoggedInEvent event) {
      if (event.getEntity() instanceof ServerPlayer p) {
         GameProfile var7 = p.getGameProfile();
         boolean modifie = false;

         for (HoraireConfig.Staff st : config.staff) {
            if (st.uuid == null && st.nom != null && st.nom.equalsIgnoreCase(var7.getName())) {
               st.uuid = var7.getId().toString();
               st.nom = var7.getName();
               modifie = true;
            }
         }

         if (modifie) {
            try {
               config.sauvegarder();
            } catch (IOException var6) {
            }
         }

         if (!peutRejoindre(var7)) {
            p.connection.disconnect(messageExclusion());
         }
      }
   }

   static String etatLisible() {
      Planning.Etat e = etat;
      return e == null
         ? "inconnu"
         : (e.ouvert() ? "OUVERT" : "FERMÉ") + " (mode " + config.mode.toUpperCase(Locale.ROOT) + (config.actif ? "" : ", mod DÉSACTIVÉ") + ")";
   }
}
