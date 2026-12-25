package fr.citizen.horaires;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Planning {
   private static final Pattern HEURE = Pattern.compile("^\\s*(\\d{1,2})\\s*(?:[:hH]\\s*(\\d{2})?)?\\s*$");

   private Planning() {
   }

   public static LocalTime parseHeure(String s) {
      if (s == null) {
         throw new IllegalArgumentException("heure manquante");
      } else {
         Matcher m = HEURE.matcher(s);
         if (!m.matches()) {
            throw new IllegalArgumentException("heure invalide « " + s + " » (exemple : 19:00 ou 19h30)");
         } else {
            int h = Integer.parseInt(m.group(1));
            int min = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
            if (h == 24 && min == 0) {
               h = 0;
            }

            if (h <= 23 && min <= 59) {
               return LocalTime.of(h, min);
            } else {
               throw new IllegalArgumentException("heure invalide « " + s + " »");
            }
         }
      }
   }

   public static String nomJour(DayOfWeek d) {
      return HoraireConfig.JOURS[d.getValue() - 1];
   }

   private static Planning.Session session(HoraireConfig c, LocalDate date, ZoneId zone) {
      HoraireConfig.Jour j = c.horaires.get(nomJour(date.getDayOfWeek()));
      if (j != null && !j.ferme) {
         LocalTime o = parseHeure(j.ouverture);
         LocalTime f = parseHeure(j.fermeture);
         ZonedDateTime debut = ZonedDateTime.of(date, o, zone);
         ZonedDateTime fin = f.isAfter(o) ? ZonedDateTime.of(date, f, zone) : ZonedDateTime.of(date.plusDays(1L), f, zone);
         return new Planning.Session(debut, fin);
      } else {
         return null;
      }
   }

   private static ZonedDateTime finFusionnee(HoraireConfig c, Planning.Session s, LocalDate dateSession, ZoneId zone) {
      ZonedDateTime fin = s.fin();
      LocalDate d = dateSession;

      for (int i = 0; i < 8; i++) {
         d = d.plusDays(1L);
         Planning.Session suivante = session(c, d, zone);
         if (suivante == null || suivante.debut().isAfter(fin)) {
            break;
         }

         if (suivante.fin().isAfter(fin)) {
            fin = suivante.fin();
         }
      }

      return fin;
   }

   public static Planning.Etat calculer(HoraireConfig c, ZonedDateTime maintenant) {
      Planning.Mode mode = Planning.Mode.valueOf(c.mode.toUpperCase(Locale.ROOT));
      if (mode == Planning.Mode.OUVERT) {
         return new Planning.Etat(true, null, null);
      } else if (mode == Planning.Mode.FERME) {
         return new Planning.Etat(false, null, null);
      } else {
         ZoneId zone = maintenant.getZone();
         LocalDate aujourdHui = maintenant.toLocalDate();

         for (int i = -1; i <= 0; i++) {
            LocalDate d = aujourdHui.plusDays((long)i);
            Planning.Session s = session(c, d, zone);
            if (s != null && s.contient(maintenant)) {
               return new Planning.Etat(true, finFusionnee(c, s, d, zone), null);
            }
         }

         for (int ix = 0; ix <= 8; ix++) {
            Planning.Session s = session(c, aujourdHui.plusDays((long)ix), zone);
            if (s != null && s.debut().isAfter(maintenant)) {
               return new Planning.Etat(false, null, s.debut());
            }
         }

         return new Planning.Etat(false, null, null);
      }
   }

   public static String heure(HoraireConfig c, ZonedDateTime t) {
      return t == null ? c.texteInconnu : t.format(DateTimeFormatter.ofPattern(c.formatHeure, Locale.FRENCH));
   }

   public static String jourRelatif(HoraireConfig c, ZonedDateTime t, ZonedDateTime maintenant) {
      if (t == null) {
         return c.texteInconnu;
      } else {
         LocalDate d = t.toLocalDate();
         LocalDate auj = maintenant.toLocalDate();
         if (d.equals(auj)) {
            return c.texteAujourdhui;
         } else {
            return d.equals(auj.plusDays(1L)) ? c.texteDemain : nomJour(d.getDayOfWeek()).toUpperCase(Locale.FRENCH);
         }
      }
   }

   public static String reouverture(HoraireConfig c, Planning.Etat e, ZonedDateTime maintenant) {
      return e.reouverture() == null
         ? c.texteInconnu
         : c.formatReouverture.replace("{jour}", jourRelatif(c, e.reouverture(), maintenant)).replace("{heure}", heure(c, e.reouverture()));
   }

   public static String remplir(HoraireConfig c, String modele, Planning.Etat e, ZonedDateTime maintenant) {
      String txt = modele.replace("{fermeture}", heure(c, e.fermeture()))
         .replace("{reouverture}", reouverture(c, e, maintenant))
         .replace("{jour_reouverture}", jourRelatif(c, e.reouverture(), maintenant))
         .replace("{heure_reouverture}", heure(c, e.reouverture()));
      return couleurs(txt);
   }

   public static String duree(long secondes) {
      long min = Math.max(1L, (secondes + 59L) / 60L);
      long h = min / 60L;
      long r = min % 60L;
      if (h == 0L) {
         return min + " MIN";
      } else {
         return r == 0L ? h + "H" : h + "H" + (r < 10L ? "0" : "") + r;
      }
   }

   public static ZonedDateTime annonceDue(HoraireConfig c, ZonedDateTime maintenant) {
      ZoneId zone = maintenant.getZone();

      for (int i = -1; i <= 0; i++) {
         LocalDate d = maintenant.toLocalDate().plusDays((long)i);
         Planning.Session s = session(c, d, zone);
         if (s != null && s.contient(maintenant)) {
            HoraireConfig.Jour j = c.horaires.get(nomJour(d.getDayOfWeek()));
            LocalTime ouv = parseHeure(j.ouverture);

            for (String txt : j.annonces) {
               LocalTime t = parseHeure(txt);
               ZonedDateTime a = ZonedDateTime.of(t.isBefore(ouv) ? d.plusDays(1L) : d, t, zone);
               if (s.contient(a)) {
                  long ecart = Duration.between(a, maintenant).getSeconds();
                  if (ecart >= 0L && ecart < 60L) {
                     return a;
                  }
               }
            }
         }
      }

      return null;
   }

   public static String couleurs(String s) {
      return s.replace("\\n", "\n").replaceAll("&([0-9a-fk-orA-FK-OR])", "§$1");
   }

   public static record Etat(boolean ouvert, ZonedDateTime fermeture, ZonedDateTime reouverture) {
   }

   public static enum Mode {
      AUTO,
      OUVERT,
      FERME;
   }

   private static record Session(ZonedDateTime debut, ZonedDateTime fin) {
      boolean contient(ZonedDateTime t) {
         return !t.isBefore(this.debut) && t.isBefore(this.fin);
      }
   }
}
