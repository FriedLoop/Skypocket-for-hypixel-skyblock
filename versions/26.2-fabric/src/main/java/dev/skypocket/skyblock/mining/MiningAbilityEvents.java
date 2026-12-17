package dev.skypocket.skyblock.mining;

import dev.skypocket.net.ClientSession;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;

import java.util.HashMap;
import java.util.Map;

/** Pickaxe ability transitions reported by chat, dispatched synchronously on the client thread. */
public final class MiningAbilityEvents implements ClientSession.SessionScoped {
    public enum Kind { USED, READY, EXPIRED }
    public enum Source { SYSTEM, PLAYER_CHAT }

    public record Transition(MiningAbility ability, Kind kind, long receivedAtMs, Source source) {}

    @FunctionalInterface
    public interface Listener {
        void onTransition(Transition transition);
    }

    public static final Event<Listener> CHAT_TRANSITION = EventFactory.createArrayBacked(
            Listener.class, listeners -> transition -> {
                for (Listener listener : listeners) {
                    listener.onTransition(transition);
                }
            });

    private record Signal(MiningAbility ability, Kind kind) {}
    private record Delivery(Signal signal, Source source) {}

    private static final Map<String, Signal> SIGNALS = signals();
    private static final MiningAbilityEvents INSTANCE = new MiningAbilityEvents();
    private static final long DUPLICATE_WINDOW_MS = 500;
    private final Map<Delivery, Long> lastReceived = new HashMap<>();

    MiningAbilityEvents() {}

    public static void init() {
        ClientSession.registerLevelScoped(INSTANCE);
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) dispatch(message.getString(), Source.SYSTEM);
        });
        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, timestamp) ->
                dispatch(message.getString(), Source.PLAYER_CHAT));
    }

    private static Map<String, Signal> signals() {
        Map<String, Signal> signals = new HashMap<>();
        for (MiningAbility ability : MiningAbility.values()) {
            signals.put("You used your " + ability.matchName + " Pickaxe Ability!",
                    new Signal(ability, Kind.USED));
            signals.put(ability.matchName + " is now available!", new Signal(ability, Kind.READY));
        }
        signals.put("Your Mining Speed Boost has expired!",
                new Signal(MiningAbility.MINING_SPEED_BOOST, Kind.EXPIRED));
        return Map.copyOf(signals);
    }

    private static void dispatch(String text, Source source) {
        Transition transition = INSTANCE.accept(text, source, System.currentTimeMillis());
        if (transition != null) {
            CHAT_TRANSITION.invoker().onTransition(transition);
        }
    }

    Transition accept(String text, Source source, long now) {
        Signal signal = SIGNALS.get(text);
        if (signal == null) {
            return null;
        }
        // READY can be upgraded from player chat to a server message during a transfer.
        // Keep shared deduplication for the other transitions.
        Delivery key = new Delivery(signal, signal.kind() == Kind.READY ? source : null);
        Long previous = lastReceived.get(key);
        if (previous != null && now - previous < DUPLICATE_WINDOW_MS) {
            return null;
        }
        lastReceived.put(key, now);
        return new Transition(signal.ability(), signal.kind(), now, source);
    }

    @Override
    public void resetSession() {
        lastReceived.clear();
    }
}
