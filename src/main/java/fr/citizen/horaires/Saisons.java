package fr.citizen.horaires;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.GameRules;

/**
 * Les saisons (Serene Seasons, règle doSeasonCycle) n'avancent que pendant les heures d'ouverture.
 * Sans Serene Seasons, rien n'est fait.
 */
final class Saisons {
    private static final String REGLE = "doSeasonCycle";

    private static GameRules.Key<GameRules.BooleanValue> cle;
    private static boolean cherchee;
    private static Boolean dernierEtat;

    private Saisons() {}

    /** Appelé chaque seconde : active ou coupe les saisons selon l'état du serveur. */
    static void appliquer(MinecraftServer serveur, HoraireConfig config, boolean ouvert) {
        if (!config.actif || !config.saisonsSeulementOuvert) {
            dernierEtat = null;
            return;
        }
        GameRules.Key<GameRules.BooleanValue> k = cle();
        if (k == null) return;
        GameRules.BooleanValue regle = serveur.getGameRules().getRule(k);
        if (regle.get() != ouvert || dernierEtat == null || dernierEtat != ouvert) {
            if (regle.get() != ouvert) {
                regle.set(ouvert, serveur);
                CitizenHoraires.LOGGER.info("[CitizenHoraires] Saisons {} (serveur {}).",
                        ouvert ? "relancées" : "en pause", ouvert ? "ouvert" : "fermé");
            }
            dernierEtat = ouvert;
        }
    }

    /** Serene Seasons est-il présent ? */
    static boolean disponibles() {
        return cle() != null;
    }

    static void oublier() {
        dernierEtat = null;
    }

    @SuppressWarnings("unchecked")
    private static GameRules.Key<GameRules.BooleanValue> cle() {
        if (!cherchee) {
            cherchee = true;
            GameRules.visitGameRuleTypes(new GameRules.GameRuleTypeVisitor() {
                @Override
                public void visitBoolean(GameRules.Key<GameRules.BooleanValue> key, GameRules.Type<GameRules.BooleanValue> type) {
                    if (REGLE.equals(key.getId())) cle = key;
                }
            });
        }
        return cle;
    }
}
