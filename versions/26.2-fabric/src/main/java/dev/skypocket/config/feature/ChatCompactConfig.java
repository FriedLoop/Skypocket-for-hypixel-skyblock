package dev.skypocket.config.feature;

/**
 * Persisted state for the <code>chat_compact</code> feature.
 *
 * <p>Fields keep the names they had on ModConfig so the rewrite of every read site is an
 * insertion rather than a rename. Defaults are the ones the flat fields carried.
 */
public final class ChatCompactConfig {
    public boolean chatCompactEnabled = false;
    public int chatCompactTimeoutSeconds = 30;
}
