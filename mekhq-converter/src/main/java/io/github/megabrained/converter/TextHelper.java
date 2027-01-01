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
package io.github.megabrained.converter;

import java.util.Locale;
import java.util.Map;

import jakarta.annotation.Nullable;

/**
 * Small text helpers shared by the mappers, the unit builders and the report.
 */
public final class TextHelper {

    private TextHelper() {
    }

    /**
     * Returns {@code value} without surrounding whitespace, or {@code fallback} when there is no text in it.
     *
     * @param value    text that may be missing
     * @param fallback text to use instead
     *
     * @return trimmed value or fallback
     */
    public static String nonBlank(@Nullable String value, String fallback) {
        return ((value == null) || value.isBlank()) ? fallback : value.trim();
    }

    /**
     * Reduces a name to lower-case letters and digits, so that spelling variants such as {@code "AC/10"} and
     * {@code "ac 10"} compare equal.
     *
     * @param value name, or {@code null}
     *
     * @return normalized name, empty for {@code null}
     */
    public static String normalize(@Nullable String value) {
        return (value == null) ? "" : value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    /**
     * Looks up {@code key} in a mapping table, first as written and then ignoring case.
     *
     * @param map mapping table
     * @param key HBS identifier, or {@code null}
     *
     * @return mapped value, or {@code null} when the table has no entry
     */
    public static @Nullable String lookupIgnoreCase(Map<String, String> map, @Nullable String key) {
        if (key == null) {
            return null;
        }
        String exact = map.get(key);
        if (exact != null) {
            return exact;
        }
        for (Map.Entry<String, String> entry : map.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(key)) {
                return entry.getValue();
            }
        }
        return null;
    }
}
