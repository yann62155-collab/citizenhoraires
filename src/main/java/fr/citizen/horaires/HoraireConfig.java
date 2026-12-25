package fr.citizen.horaires;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import net.neoforged.fml.loading.FMLPaths;

public final class HoraireConfig {
   public static final String[] JOURS = new String[]{"lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi", "dimanche"};
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
   public boolean actif = true;
   public String mode = "AUTO";
   public String fuseauHoraire = "Europe/Paris";
   public Map<String, HoraireConfig.Jour> horaires = new LinkedHashMap<>();
   public String motdOuvert = "CITIZEN | S2 | VOTRE SURVIE ! OUVERT JUSQUE : {fermeture}";
   public String motdFerme = "§4§lLE SERVEUR EST FERMÉ \"{reouverture}\"\n§4§lCITIZEN SAISON 2";
   public String messageExclusion = "§4§lLE SERVEUR EST FERMÉ\n\n§fRéouverture : §6{reouverture}\n\n§7CITIZEN SAISON 2";
   public String messageAvertissement = "§6[Citizen] §eFermeture du serveur à §6{fermeture}§e, il reste §6{restant}§e.";
   public List<Integer> avertissementsMinutes = new ArrayList<>();
   public String formatReouverture = "{jour} À {heure}";
   public String texteAujourdhui = "AUJOURD'HUI";
   public String texteDemain = "DEMAIN";
   public String texteInconnu = "PROCHAINEMENT";
   public String formatHeure = "HH'H'mm";
   public boolean opsAutorises = true;
   public boolean saisonsSeulementOuvert = true;
   public List<HoraireConfig.Staff> staff = new ArrayList<>();

   public static Path chemin() {
      return FMLPaths.CONFIGDIR.get().resolve("citizenhoraires.json");
   }

   public static HoraireConfig parDefaut() {
      HoraireConfig c = new HoraireConfig();

      for (int i = 0; i < 5; i++) {
         c.horaires.put(JOURS[i], new HoraireConfig.Jour("19:00", "00:30", "23:00", "23:30", "00:00"));
      }

      for (String j : new String[]{"samedi", "dimanche"}) {
         c.horaires.put(j, new HoraireConfig.Jour("18:00", "03:00", "23:00", "23:30", "00:00", "01:00", "02:00", "02:30"));
      }

      return c;
   }

   public static HoraireConfig charger() throws IOException {
      Path p = chemin();
      if (!Files.exists(p)) {
         HoraireConfig c = parDefaut();
         c.sauvegarder();
         return c;
      } else {
         HoraireConfig c;
         try (Reader r = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
            c = (HoraireConfig)GSON.fromJson(r, HoraireConfig.class);
         }

         if (c == null) {
            throw new IOException("Fichier vide : " + p);
         } else {
            c.completer();
            c.valider();
            return c;
         }
      }
   }

   private void completer() {
      HoraireConfig d = parDefaut();
      if (this.horaires == null) {
         this.horaires = new LinkedHashMap<>();
      }

      for (String j : JOURS) {
         this.horaires.putIfAbsent(j, d.horaires.get(j));
      }

      for (HoraireConfig.Jour j : this.horaires.values()) {
         if (j.annonces == null) {
            j.annonces = new ArrayList<>();
         }
      }

      if (this.staff == null) {
         this.staff = new ArrayList<>();
      }

      if (this.avertissementsMinutes == null) {
         this.avertissementsMinutes = new ArrayList<>();
      }

      if (this.mode == null) {
         this.mode = "AUTO";
      }

      if (this.fuseauHoraire == null) {
         this.fuseauHoraire = d.fuseauHoraire;
      }

      if (this.motdOuvert == null) {
         this.motdOuvert = d.motdOuvert;
      }

      if (this.motdFerme == null) {
         this.motdFerme = d.motdFerme;
      }

      if (this.messageExclusion == null) {
         this.messageExclusion = d.messageExclusion;
      }

      if (this.messageAvertissement == null) {
         this.messageAvertissement = d.messageAvertissement;
      }

      if (this.formatReouverture == null) {
         this.formatReouverture = d.formatReouverture;
      }

      if (this.texteAujourdhui == null) {
         this.texteAujourdhui = d.texteAujourdhui;
      }

      if (this.texteDemain == null) {
         this.texteDemain = d.texteDemain;
      }

      if (this.texteInconnu == null) {
         this.texteInconnu = d.texteInconnu;
      }

      if (this.formatHeure == null) {
         this.formatHeure = d.formatHeure;
      }
   }

   public void valider() throws IOException {
      try {
         ZoneId.of(this.fuseauHoraire);
         DateTimeFormatter.ofPattern(this.formatHeure);

         for (Entry<String, HoraireConfig.Jour> e : this.horaires.entrySet()) {
            Planning.parseHeure(e.getValue().ouverture);
            Planning.parseHeure(e.getValue().fermeture);

            for (String a : e.getValue().annonces) {
               Planning.parseHeure(a);
            }
         }

         Planning.Mode.valueOf(this.mode.toUpperCase());
      } catch (RuntimeException var5) {
         throw new IOException("Configuration invalide : " + var5.getMessage(), var5);
      }
   }

   public synchronized void sauvegarder() throws IOException {
      Path p = chemin();
      Files.createDirectories(p.getParent());
      Path tmp = p.resolveSibling(p.getFileName() + ".tmp");

      try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
         GSON.toJson(this, w);
      }

      Files.move(tmp, p, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
   }

   public static final class Jour {
      public boolean ferme = false;
      public String ouverture = "19:00";
      public String fermeture = "00:30";
      public List<String> annonces = new ArrayList<>();

      public Jour() {
      }

      public Jour(String ouverture, String fermeture, String... annonces) {
         this.ouverture = ouverture;
         this.fermeture = fermeture;
         this.annonces = new ArrayList<>(List.of(annonces));
      }
   }

   public static final class Staff {
      public String nom;
      public String uuid;

      public Staff() {
      }

      public Staff(String nom, String uuid) {
         this.nom = nom;
         this.uuid = uuid;
      }
   }
}
