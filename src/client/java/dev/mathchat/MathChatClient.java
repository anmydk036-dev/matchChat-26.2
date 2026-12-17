package dev.mathchat;

import java.util.ArrayDeque;
import java.util.Deque;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;

/**
 * Client-side mod: when you send a chat message that is a math equation
 * (e.g. "6 x 4?"), it automatically sends the answer ("24") right after.
 */
public class MathChatClient implements ClientModInitializer {
    /** Wait a few ticks before answering so it doesn't look/behave like instant spam. */
    private static final int DELAY_TICKS = 10;
    /** Safety cap so a burst of equations can't flood the server. */
    private static final int MAX_QUEUE = 3;

    private record Pending(String answer, int readyAtTick) {}

    private final Deque<Pending> queue = new ArrayDeque<>();
    private int tick = 0;
    private boolean sending = false;

    @Override
    public void onInitializeClient() {
        ClientSendMessageEvents.CHAT.register(message -> {
            if (sending) {
                return; // this is our own answer, don't react to it
            }
            MathSolver.solve(message).ifPresent(answer -> {
                if (queue.size() < MAX_QUEUE) {
                    queue.add(new Pending(answer, tick + DELAY_TICKS));
                }
            });
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            tick++;
            Pending next = queue.peek();
            if (next == null || tick < next.readyAtTick()) {
                return;
            }
            if (client.player == null) {
                queue.clear(); // left the world
                return;
            }
            queue.poll();
            sending = true;
            try {
                client.player.connection.sendChat(next.answer());
            } finally {
                sending = false;
            }
        });
    }
}
