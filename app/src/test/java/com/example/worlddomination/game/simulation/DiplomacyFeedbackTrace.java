package com.example.worlddomination.game.simulation;

import java.lang.reflect.Field;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.List;

/** Observes answer settlement order across nations' separate result histories. */
final class DiplomacyFeedbackTrace {
    private DiplomacyFeedbackTrace() { }

    static List<String> observe(GameState game, int... playerIds) throws ReflectiveOperationException {
        List<String> trace = new ArrayList<>();
        Field field = GameState.PlayerState.class.getDeclaredField("shortMessages");
        field.setAccessible(true);
        for (int playerId : playerIds) {
            GameState.PlayerState player = game.getPlayerState(playerId);
            List<String> history = game.getMessages(playerId);
            @SuppressWarnings("unchecked")
            List<String> backing = (List<String>) field.get(player);
            field.set(player, new AbstractList<String>() {
                @Override public String get(int index) { return history.get(index); }
                @Override public int size() { return history.size(); }
                @Override public void clear() { backing.clear(); }

                @Override public boolean add(String message) {
                    if (message.startsWith("Diplomacy was "))
                        trace.add(playerId + ": " + message);
                    return backing.add(message);
                }
            });
        }
        return trace;
    }
}
