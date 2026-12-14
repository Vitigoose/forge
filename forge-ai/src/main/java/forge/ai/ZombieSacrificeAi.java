package forge.ai;

import forge.game.GameObject;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.card.CounterEnumType;
import forge.game.keyword.Keyword;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;

import java.util.List;
import java.util.stream.Collectors;

public final class ZombieSacrificeAi {
    private static final String GOBLIN = "Putrid Goblin";
    private static final String MIMIC = "Metallic Mimic";
    private static final String ALTAR = "Altar of Dementia";
    private static final String FEEDER = "Carrion Feeder";
    private static final String BELCHER = "Plague Belcher";
    private static final List<List<String>> COMBOS = List.of(
            List.of(GOBLIN, MIMIC, ALTAR), List.of(GOBLIN, MIMIC, FEEDER, BELCHER));

    private ZombieSacrificeAi() {
    }

    public static boolean repeatsPersist(Player ai, Card card) {
        return card.getName().equals(GOBLIN) && card.getOwner() == ai
                && card.hasKeyword(Keyword.PERSIST) && !card.isToken()
                && card.getCounters(CounterEnumType.M1M1) == 0
                && ai.getCardsIn(ZoneType.Battlefield).anyMatch(c -> c != card && c.getName().equals(MIMIC)
                        && "Zombie".equals(c.getChosenType()));
    }

    public static boolean survivesDeaths(Player ai, Card card, int iterations) {
        if (!card.getType().hasSubtype("Zombie")) {
            return true;
        }
        long augurs = ai.getCardsIn(ZoneType.Battlefield).stream()
                .filter(c -> c.getName().equals("Undead Augur")).count();
        long triggers = augurs * iterations;
        return triggers == 0 || (triggers < ai.getLife() && triggers < ai.getCardsIn(ZoneType.Library).size());
    }

    public static Card altarPayment(Player ai, SpellAbility ability, CardCollection choices) {
        Player target = ability.getTargets().getFirstTargetedPlayer();
        if (target == null) {
            return null;
        }
        int remaining = target.getCardsIn(ZoneType.Library).size();
        if (remaining == 0) {
            return null;
        }

        boolean emptyStack = ai.getGame().getStack().isEmpty();
        List<GameObject> threatened = emptyStack ? List.of() : ComputerUtil.predictThreatenedObjects(ai, null, true);
        Card best = null;
        int bestScore = 0;
        for (Card card : choices) {
            int power = card.getNetPower();
            if (power <= 0 || !survivesDeaths(ai, card, 1)) {
                continue;
            }

            int score = 0;
            if (emptyStack && repeatsPersist(ai, card)
                    && survivesDeaths(ai, card, 1 + (remaining - 1) / Math.min(power, 2))) {
                score = 4;
            } else if (power >= remaining) {
                score = 3;
            } else if (threatened.contains(card)) {
                score = 2;
            } else if (emptyStack && ComputerUtilCard.hasActiveUndyingOrPersist(card)
                    && !repeatsPersist(ai, card)) {
                score = 1;
            }
            if (score > bestScore || (score > 0 && score == bestScore
                    && ComputerUtilCard.evaluateCreature(card) < ComputerUtilCard.evaluateCreature(best))) {
                best = card;
                bestScore = score;
            }
        }
        return best;
    }

    public static CardCollection protectTutorPieces(Player ai, CardCollection choices) {
        CardCollection spare = new CardCollection();
        for (Card card : choices) {
            if (COMBOS.stream().noneMatch(combo -> combo.contains(card.getName()))) {
                spare.add(card);
            }
        }
        return spare.isEmpty() ? choices : spare;
    }

    public static Card finishingPiece(Player ai, CardCollection candidates) {
        for (List<String> combo : COMBOS) {
            List<String> missing = combo.stream()
                    .filter(name -> !ai.getCardsIn(ZoneType.Hand, ZoneType.Battlefield).anyMatch(c ->
                            c.getName().equals(name) && (!name.equals(MIMIC) || !c.isInZone(ZoneType.Battlefield)
                                    || "Zombie".equals(c.getChosenType()))))
                    .collect(Collectors.toList());
            if (missing.size() == 1) {
                for (Card card : candidates) {
                    if (card.getName().equals(missing.get(0))) {
                        return card;
                    }
                }
            }
        }
        return null;
    }
}
