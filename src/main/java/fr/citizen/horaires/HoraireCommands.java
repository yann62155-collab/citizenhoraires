package fr.citizen.horaires;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import java.io.IOException;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.GameProfileCache;

public final class HoraireCommands {
   private static final List<String> CIBLES_JOUR = new ArrayList<>(List.of(HoraireConfig.JOURS));
   private static final SuggestionProvider<CommandSourceStack> SUG_JOURS = (c, b) -> SharedSuggestionProvider.suggest(CIBLES_JOUR, b);
   private static final SuggestionProvider<CommandSourceStack> SUG_HEURES = (c, b) -> SharedSuggestionProvider.suggest(
         List.of("18:00", "19:00", "20:00", "00:30", "02:00", "03:00"), b
      );
   private static final SuggestionProvider<CommandSourceStack> SUG_JOUEURS = (c, b) -> SharedSuggestionProvider.suggest(
         ((CommandSourceStack)c.getSource()).getServer().getPlayerNames(), b
      );
   private static final SuggestionProvider<CommandSourceStack> SUG_STAFF = (c, b) -> SharedSuggestionProvider.suggest(
         CitizenHoraires.config().staff.stream().map(s -> s.nom).toList(), b
      );

   private HoraireCommands() {
   }

   public static void enregistrer(CommandDispatcher<CommandSourceStack> d) {
      d.register(
         (LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal(
                                                            "horaires"
                                                         )
                                                         .requires(s -> s.hasPermission(3)))
                                                      .then(Commands.literal("info").executes(HoraireCommands::info)))
                                                   .executes(HoraireCommands::info))
                                                .then(
                                                   Commands.literal("set")
                                                      .then(
                                                         Commands.argument("jour", StringArgumentType.word())
                                                            .suggests(SUG_JOURS)
                                                            .then(
                                                               Commands.argument("ouverture", StringArgumentType.word())
                                                                  .suggests(SUG_HEURES)
                                                                  .then(
                                                                     Commands.argument("fermeture", StringArgumentType.word())
                                                                        .suggests(SUG_HEURES)
                                                                        .executes(HoraireCommands::definir)
                                                                  )
                                                            )
                                                      )
                                                ))
                                             .then(
                                                Commands.literal("fermer-jour")
                                                   .then(
                                                      Commands.argument("jour", StringArgumentType.word())
                                                         .suggests(SUG_JOURS)
                                                         .executes(c -> fermerJour(c, true))
                                                   )
                                             ))
                                          .then(
                                             Commands.literal("ouvrir-jour")
                                                .then(
                                                   Commands.argument("jour", StringArgumentType.word()).suggests(SUG_JOURS).executes(c -> fermerJour(c, false))
                                                )
                                          ))
                                       .then(
                                          Commands.literal("annonces")
                                             .then(
                                                Commands.argument("jour", StringArgumentType.word())
                                                   .suggests(SUG_JOURS)
                                                   .then(Commands.argument("heures", StringArgumentType.greedyString()).executes(HoraireCommands::annonces))
                                             )
                                       ))
                                    .then(
                                       ((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("motd")
                                                .then(Commands.literal("voir").executes(HoraireCommands::voirMotd)))
                                             .then(
                                                Commands.literal("ouvert")
                                                   .then(Commands.argument("texte", StringArgumentType.greedyString()).executes(c -> texte(c, "motdOuvert")))
                                             ))
                                          .then(
                                             Commands.literal("ferme")
                                                .then(Commands.argument("texte", StringArgumentType.greedyString()).executes(c -> texte(c, "motdFerme")))
                                          )
                                    ))
                                 .then(
                                    ((LiteralArgumentBuilder)Commands.literal("message")
                                          .then(
                                             Commands.literal("exclusion")
                                                .then(Commands.argument("texte", StringArgumentType.greedyString()).executes(c -> texte(c, "messageExclusion")))
                                          ))
                                       .then(
                                          Commands.literal("avertissement")
                                             .then(
                                                Commands.argument("texte", StringArgumentType.greedyString()).executes(c -> texte(c, "messageAvertissement"))
                                             )
                                       )
                                 ))
                              .then(
                                 Commands.literal("avertissements")
                                    .then(Commands.argument("minutes", StringArgumentType.greedyString()).executes(HoraireCommands::avertissements))
                              ))
                           .then(
                              ((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("staff")
                                       .then(
                                          Commands.literal("add")
                                             .then(
                                                Commands.argument("pseudo", StringArgumentType.word())
                                                   .suggests(SUG_JOUEURS)
                                                   .executes(HoraireCommands::staffAjouter)
                                             )
                                       ))
                                    .then(
                                       Commands.literal("remove")
                                          .then(
                                             Commands.argument("pseudo", StringArgumentType.word()).suggests(SUG_STAFF).executes(HoraireCommands::staffRetirer)
                                          )
                                    ))
                                 .then(Commands.literal("list").executes(HoraireCommands::staffListe))
                           ))
                        .then(
                           ((LiteralArgumentBuilder)Commands.literal("ops").then(Commands.literal("oui").executes(c -> ops(c, true))))
                              .then(Commands.literal("non").executes(c -> ops(c, false)))
                        ))
                     .then(
                        ((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("mode")
                                 .then(Commands.literal("auto").executes(c -> mode(c, Planning.Mode.AUTO))))
                              .then(Commands.literal("ouvert").executes(c -> mode(c, Planning.Mode.OUVERT))))
                           .then(Commands.literal("ferme").executes(c -> mode(c, Planning.Mode.FERME)))
                     ))
                  .then(Commands.literal("activer").executes(c -> activer(c, true))))
               .then(Commands.literal("desactiver").executes(c -> activer(c, false))))
            .then(Commands.literal("reload").executes(HoraireCommands::recharger))
      );
      d.register(
         Commands.literal("horaires")
            .requires(s -> s.hasPermission(3))
            .then(Commands.literal("saisons")
               .then(Commands.literal("oui").executes(c -> saisons(c, true)))
               .then(Commands.literal("non").executes(c -> saisons(c, false))))
      );
   }

   private static int saisons(CommandContext<CommandSourceStack> c, boolean oui) throws CommandSyntaxException {
      CitizenHoraires.config().saisonsSeulementOuvert = oui;
      Saisons.oublier();
      sauver(c);
      if (!Saisons.disponibles()) {
         ok(c, "§eRéglage enregistré, mais Serene Seasons n'est pas installé : aucune saison à gérer.");
      } else {
         ok(c, oui ? "§aLes saisons n'avancent que pendant les heures d'ouverture."
                   : "§eLes saisons ne sont plus gérées par les horaires (§f/gamerule doSeasonCycle§e pour les régler à la main).");
      }
      return 1;
   }

   private static int info(CommandContext<CommandSourceStack> c) {
      HoraireConfig cfg = CitizenHoraires.config();
      ZonedDateTime now = CitizenHoraires.maintenant();
      Planning.Etat e = Planning.calculer(cfg, now);
      StringBuilder sb = new StringBuilder();
      sb.append("§6§l=== Citizen Horaires ===\n");
      sb.append("§eÉtat : §f").append(CitizenHoraires.etatLisible()).append("\n");
      sb.append("§eHeure serveur : §f").append(Planning.heure(cfg, now)).append(" (").append(cfg.fuseauHoraire).append(")\n");
      if (e.ouvert()) {
         sb.append("§eFermeture : §f").append(Planning.heure(cfg, e.fermeture())).append("\n");
      } else {
         sb.append("§eRéouverture : §f").append(Planning.reouverture(cfg, e, now)).append("\n");
      }

      for (String j : HoraireConfig.JOURS) {
         HoraireConfig.Jour h = cfg.horaires.get(j);
         sb.append("§7 - ").append(j).append(" : §f");
         if (h != null && !h.ferme) {
            sb.append(h.ouverture).append(" → ").append(h.fermeture);
            if (!h.annonces.isEmpty()) {
               sb.append(" §7(annonces : ").append(String.join(", ", h.annonces)).append(")");
            }
         } else {
            sb.append("§cfermé toute la journée");
         }

         sb.append("\n");
      }

      if (Saisons.disponibles()) {
         sb.append("§eSaisons : §f").append(cfg.saisonsSeulementOuvert ? (e.ouvert() ? "en cours (serveur ouvert)" : "en pause (serveur fermé)") : "non gérées").append("\n");
      }

      sb.append("§eStaff : §f").append(cfg.staff.size()).append(" joueur(s)").append(cfg.opsAutorises ? " + les ops" : "");
      ok(c, sb.toString());
      return 1;
   }

   private static int definir(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
      String cible = StringArgumentType.getString(c, "jour").toLowerCase(Locale.ROOT);
      String o = StringArgumentType.getString(c, "ouverture");
      String f = StringArgumentType.getString(c, "fermeture");

      String ouv;
      String fer;
      try {
         ouv = Planning.parseHeure(o).toString();
         fer = Planning.parseHeure(f).toString();
      } catch (IllegalArgumentException var10) {
         throw erreur(var10.getMessage());
      }

      List<String> jours = jours(cible);

      for (String j : jours) {
         HoraireConfig.Jour h = CitizenHoraires.config().horaires.computeIfAbsent(j, k -> new HoraireConfig.Jour());
         h.ouverture = ouv;
         h.fermeture = fer;
         h.ferme = false;
      }

      sauver(c);
      ok(c, "§aHoraires mis à jour pour " + String.join(", ", jours) + " : §f" + ouv + " → " + fer);
      return 1;
   }

   private static int annonces(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
      List<String> jours = jours(StringArgumentType.getString(c, "jour").toLowerCase(Locale.ROOT));
      String brut = StringArgumentType.getString(c, "heures").trim();
      List<String> heures = new ArrayList<>();
      if (!brut.equalsIgnoreCase("aucune") && !brut.equalsIgnoreCase("aucun")) {
         for (String part : brut.split("[,;\\s]+")) {
            if (!part.isBlank()) {
               try {
                  heures.add(Planning.parseHeure(part).toString());
               } catch (IllegalArgumentException var9) {
                  throw erreur(var9.getMessage());
               }
            }
         }
      }

      for (String j : jours) {
         CitizenHoraires.config().horaires.computeIfAbsent(j, k -> new HoraireConfig.Jour()).annonces = new ArrayList<>(heures);
      }

      sauver(c);
      ok(
         c,
         heures.isEmpty()
            ? "§eAucune annonce de fermeture pour : §f" + String.join(", ", jours)
            : "§aAnnonces de fermeture pour " + String.join(", ", jours) + " : §f" + String.join(", ", heures)
      );
      return 1;
   }

   private static int fermerJour(CommandContext<CommandSourceStack> c, boolean ferme) throws CommandSyntaxException {
      List<String> jours = jours(StringArgumentType.getString(c, "jour").toLowerCase(Locale.ROOT));

      for (String j : jours) {
         CitizenHoraires.config().horaires.computeIfAbsent(j, k -> new HoraireConfig.Jour()).ferme = ferme;
      }

      sauver(c);
      ok(c, (ferme ? "§cFermé toute la journée : §f" : "§aRouvert (horaires conservés) : §f") + String.join(", ", jours));
      return 1;
   }

   private static int texte(CommandContext<CommandSourceStack> c, String champ) throws CommandSyntaxException {
      String t = StringArgumentType.getString(c, "texte");
      HoraireConfig cfg = CitizenHoraires.config();
      switch (champ) {
         case "motdOuvert":
            cfg.motdOuvert = t;
            break;
         case "motdFerme":
            cfg.motdFerme = t;
            break;
         case "messageExclusion":
            cfg.messageExclusion = t;
            break;
         case "messageAvertissement":
            cfg.messageAvertissement = t;
            break;
         default:
            throw erreur("champ inconnu");
      }

      sauver(c);
      ok(c, "§aTexte mis à jour. Aperçu :\n§r" + apercu(t));
      return 1;
   }

   private static int voirMotd(CommandContext<CommandSourceStack> c) {
      HoraireConfig cfg = CitizenHoraires.config();
      ok(c, "§eMOTD ouvert :\n§r" + apercu(cfg.motdOuvert) + "\n§eMOTD fermé :\n§r" + apercu(cfg.motdFerme));
      return 1;
   }

   private static int avertissements(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
      String s = StringArgumentType.getString(c, "minutes").trim();
      List<Integer> l = new ArrayList<>();
      if (!s.equalsIgnoreCase("aucun")) {
         for (String part : s.split("[,;\\s]+")) {
            if (!part.isBlank()) {
               try {
                  int m = Integer.parseInt(part);
                  if (m <= 0) {
                     throw new NumberFormatException();
                  }

                  l.add(m);
               } catch (NumberFormatException var8) {
                  throw erreur("Minutes invalides : « " + part + " » (exemple : 15,5,1 ou aucun)");
               }
            }
         }
      }

      CitizenHoraires.config().avertissementsMinutes = l;
      CitizenHoraires.remplacerConfig(CitizenHoraires.config());
      sauver(c);
      ok(c, l.isEmpty() ? "§aAnnonces de fermeture désactivées." : "§aAnnonces à : §f" + l + " minute(s) avant la fermeture.");
      return 1;
   }

   private static int staffAjouter(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
      String pseudo = StringArgumentType.getString(c, "pseudo");
      MinecraftServer srv = ((CommandSourceStack)c.getSource()).getServer();
      String nom = pseudo;
      String uuid = null;
      ServerPlayer enLigne = srv.getPlayerList().getPlayerByName(pseudo);
      if (enLigne != null) {
         nom = enLigne.getGameProfile().getName();
         uuid = enLigne.getUUID().toString();
      } else {
         GameProfileCache cache = srv.getProfileCache();
         if (cache != null) {
            Optional<GameProfile> p = cache.get(pseudo);
            if (p.isPresent()) {
               nom = p.get().getName();
               uuid = p.get().getId().toString();
            }
         }
      }

      for (HoraireConfig.Staff st : CitizenHoraires.config().staff) {
         if (st.nom.equalsIgnoreCase(nom) || uuid != null && uuid.equalsIgnoreCase(st.uuid)) {
            throw erreur(nom + " est déjà dans le staff.");
         }
      }

      CitizenHoraires.config().staff.add(new HoraireConfig.Staff(nom, uuid));
      sauver(c);
      ok(c, "§a" + nom + " peut maintenant rejoindre pendant la fermeture." + (uuid == null ? " §7(UUID complété à sa prochaine connexion)" : ""));
      return 1;
   }

   private static int staffRetirer(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
      String pseudo = StringArgumentType.getString(c, "pseudo");
      boolean retire = CitizenHoraires.config().staff.removeIf(st -> st.nom.equalsIgnoreCase(pseudo));
      if (!retire) {
         throw erreur(pseudo + " n'est pas dans le staff.");
      } else {
         sauver(c);
         ok(c, "§e" + pseudo + " retiré du staff.");
         return 1;
      }
   }

   private static int staffListe(CommandContext<CommandSourceStack> c) {
      List<HoraireConfig.Staff> l = CitizenHoraires.config().staff;
      if (l.isEmpty()) {
         ok(c, "§7Aucun staff enregistré." + (CitizenHoraires.config().opsAutorises ? " Les ops passent quand même." : ""));
         return 1;
      } else {
         StringBuilder sb = new StringBuilder("§6Staff autorisé pendant la fermeture :");

         for (HoraireConfig.Staff st : l) {
            sb.append("\n§7 - §f").append(st.nom);
         }

         if (CitizenHoraires.config().opsAutorises) {
            sb.append("\n§7(+ tous les ops du serveur)");
         }

         ok(c, sb.toString());
         return l.size();
      }
   }

   private static int ops(CommandContext<CommandSourceStack> c, boolean oui) throws CommandSyntaxException {
      CitizenHoraires.config().opsAutorises = oui;
      sauver(c);
      ok(c, oui ? "§aLes ops peuvent rejoindre pendant la fermeture." : "§eLes ops doivent être dans le staff pour rejoindre.");
      return 1;
   }

   private static int mode(CommandContext<CommandSourceStack> c, Planning.Mode m) throws CommandSyntaxException {
      CitizenHoraires.config().mode = m.name();
      sauver(c);

      ok(c, switch (m) {
         case AUTO -> "§aMode automatique : le serveur suit les horaires.";
         case OUVERT -> "§aServeur OUVERT jusqu'à nouvel ordre (§f/horaires mode auto§a pour revenir aux horaires).";
         case FERME -> "§cServeur FERMÉ jusqu'à nouvel ordre (§f/horaires mode auto§c pour revenir aux horaires).";
      });
      return 1;
   }

   private static int activer(CommandContext<CommandSourceStack> c, boolean on) throws CommandSyntaxException {
      CitizenHoraires.config().actif = on;
      sauver(c);
      ok(c, on ? "§aCitizen Horaires activé." : "§eCitizen Horaires désactivé (MOTD d'origine, plus de blocage).");
      return 1;
   }

   private static int recharger(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
      try {
         CitizenHoraires.remplacerConfig(HoraireConfig.charger());
      } catch (IOException var2) {
         throw erreur("Rechargement impossible, ancienne configuration conservée : " + var2.getMessage());
      }

      CitizenHoraires.appliquer();
      ok(c, "§aConfiguration rechargée. État : §f" + CitizenHoraires.etatLisible());
      return 1;
   }

   private static List<String> jours(String cible) throws CommandSyntaxException {
      switch (cible) {
         case "semaine":
            return List.of("lundi", "mardi", "mercredi", "jeudi", "vendredi");
         case "weekend":
            return List.of("samedi", "dimanche");
         case "tous":
            return List.of(HoraireConfig.JOURS);
         default:
            for (String j : HoraireConfig.JOURS) {
               if (j.equals(cible)) {
                  return List.of(j);
               }
            }

            throw erreur("Jour inconnu : « " + cible + " ». Utilise lundi…dimanche, semaine, weekend ou tous.");
      }
   }

   private static String apercu(String modele) {
      HoraireConfig cfg = CitizenHoraires.config();
      ZonedDateTime now = CitizenHoraires.maintenant();
      return Planning.remplir(cfg, modele, Planning.calculer(cfg, now), now);
   }

   private static void sauver(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
      try {
         CitizenHoraires.config().valider();
         CitizenHoraires.sauvegarderEtAppliquer();
      } catch (IOException var2) {
         CitizenHoraires.LOGGER.error("[CitizenHoraires] Sauvegarde impossible", var2);
         throw erreur("Appliqué mais sauvegarde impossible : " + var2.getMessage());
      }
   }

   private static void ok(CommandContext<CommandSourceStack> c, String msg) {
      ((CommandSourceStack)c.getSource()).sendSuccess(() -> Component.literal(msg), true);
   }

   private static CommandSyntaxException erreur(String msg) {
      return new SimpleCommandExceptionType(Component.literal(msg)).create();
   }

   static {
      CIBLES_JOUR.add("semaine");
      CIBLES_JOUR.add("weekend");
      CIBLES_JOUR.add("tous");
   }
}
