/*
 * Copyright (C) 2026-2027 MegaBrained Contributors. All Rights Reserved.
 *
 * This file is part of MegaBrained, a BattleTech campaign exporter targeting
 * MegaMek and MekHQ (https://megamek.org). MegaMek and MekHQ are
 * Copyright (C) The MegaMek Team and licensed under GPLv3.
 *
 * MegaBrained is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License (GPL),
 * version 3 or (at your option) any later version,
 * as published by the Free Software Foundation.
 *
 * MegaBrained is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty
 * of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * A copy of the GPL should have been included with this project;
 * if not, see <https://www.gnu.org/licenses/>.
 *
 * NOTICE: MegaBrained is a community project creating free software for the
 * BattleTech community and integrating with MegaMek/MekHQ.
 *
 * MechWarrior, BattleMech, `Mech and AeroTech are registered trademarks
 * of The Topps Company, Inc. All Rights Reserved.
 *
 * Catalyst Game Labs and the Catalyst Game Labs logo are trademarks of
 * InMediaRes Productions, LLC.
 *
 * MechWarrior Copyright Microsoft Corporation. MegaBrained was created under
 * Microsoft's "Game Content Usage Rules"
 * <https://www.xbox.com/en-US/developers/rules> and it is not endorsed by or
 * affiliated with Microsoft.
 */
package io.github.megabrained.converter.gui;

import java.util.prefs.Preferences;

import jakarta.annotation.Nullable;

/**
 * Persists last-used paths and toggle states for the converter Swing GUI via {@link Preferences}.
 */
public final class ConverterPreferences {
    private static final String KEY_INPUT = "inputPath";
    private static final String KEY_MEKHQ = "mekhqPath";
    private static final String KEY_OUTPUT = "outputPath";
    private static final String KEY_USER_DIR = "userDirPath";
    private static final String KEY_MAPS_DIR = "mapsDirPath";
    private static final String KEY_INCLUDE_DECEASED = "includeDeceased";
    private static final String KEY_VERIFY = "verify";
    private static final String KEY_FILL_SUPPORT = "fillSupportStaff";

    private final Preferences prefs;

    /**
     * Creates a preferences store scoped to the MegaBrained converter user node.
     */
    public ConverterPreferences() {
        this(Preferences.userNodeForPackage(ConverterPreferences.class));
    }

    /**
     * Creates a preferences store backed by the given node (useful for isolated tests).
     *
     * @param prefs backing {@link Preferences} node
     */
    public ConverterPreferences(Preferences prefs) {
        this.prefs = prefs;
    }

    /**
     * Loads the last-saved form state.
     *
     * @return saved {@link ConverterFormValidator.FormState}
     */
    public ConverterFormValidator.FormState load() {
        return new ConverterFormValidator.FormState(
              prefs.get(KEY_INPUT, ""),
              prefs.get(KEY_MEKHQ, ""),
              prefs.get(KEY_OUTPUT, ""),
              prefs.get(KEY_USER_DIR, ""),
              prefs.get(KEY_MAPS_DIR, ""),
              prefs.getBoolean(KEY_INCLUDE_DECEASED, false),
              prefs.getBoolean(KEY_VERIFY, true),
              prefs.getBoolean(KEY_FILL_SUPPORT, true));
    }

    /**
     * Persists the supplied form state.
     *
     * @param state form state to save
     */
    public void save(ConverterFormValidator.FormState state) {
        prefs.put(KEY_INPUT, nonNull(state.inputPath()));
        prefs.put(KEY_MEKHQ, nonNull(state.mekhqPath()));
        prefs.put(KEY_OUTPUT, nonNull(state.outputPath()));
        prefs.put(KEY_USER_DIR, nonNull(state.userDirPath()));
        prefs.put(KEY_MAPS_DIR, nonNull(state.mapsDirPath()));
        prefs.putBoolean(KEY_INCLUDE_DECEASED, state.includeDeceased());
        prefs.putBoolean(KEY_VERIFY, state.verify());
        prefs.putBoolean(KEY_FILL_SUPPORT, state.fillSupportStaff());
    }

    private static String nonNull(@Nullable String value) {
        return (value == null) ? "" : value.trim();
    }
}
