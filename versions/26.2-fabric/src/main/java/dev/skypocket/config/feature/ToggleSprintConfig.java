package dev.skypocket.config.feature;

import com.google.gson.annotations.SerializedName;

/**
 * Persisted state for the <code>toggle_sprint</code> feature.
 *
 * <p>Fields keep the names they had on ModConfig so the rewrite of every read site is an
 * insertion rather than a rename. Defaults are the ones the flat fields carried.
 */
public final class ToggleSprintConfig {
    // The alternate name reads configs written before the module was renamed; saves always use
    // the new key.
    @SerializedName(value = "toggleSprintEnabled", alternate = {"autoSprintEnabled"})
    public boolean toggleSprintEnabled = false;
}
