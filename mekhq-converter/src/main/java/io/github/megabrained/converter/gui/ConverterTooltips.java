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

import io.github.megabrained.converter.Messages;

/**
 * Wrapped HTML tooltips explaining every input field, option, action button, and output tab in {@link ConverterFrame}.
 */
public final class ConverterTooltips {
    /** Delay in milliseconds before a tooltip opens on hover. */
    public static final int TOOLTIP_INITIAL_DELAY_MS = 350;
    /** Duration in milliseconds a multi-line tooltip remains visible while reading. */
    public static final int TOOLTIP_DISMISS_DELAY_MS = 30_000;

    private static final int WIDE_WIDTH_PX = 380;
    private static final int COMPACT_WIDTH_PX = 310;

    public static final String INPUT_EXPORT = wrap(WIDE_WIDTH_PX, "INPUT_EXPORT");

    public static final String MEKHQ_INSTALL = wrap(WIDE_WIDTH_PX, "MEKHQ_INSTALL");

    public static final String MEKHQ_STATUS = wrap(COMPACT_WIDTH_PX, "MEKHQ_STATUS");

    public static final String OUTPUT_DIR = wrap(WIDE_WIDTH_PX, "OUTPUT_DIR");

    public static final String MEGAMEK_USER_DATA = wrap(WIDE_WIDTH_PX, "MEGAMEK_USER_DATA");

    public static final String USER_DIR_STATUS = wrap(COMPACT_WIDTH_PX, "USER_DIR_STATUS");

    public static final String CUSTOM_MAPPING_TABLES = wrap(WIDE_WIDTH_PX, "CUSTOM_MAPPING_TABLES");

    public static final String FILL_SUPPORT_STAFF = wrap(WIDE_WIDTH_PX, "FILL_SUPPORT_STAFF");

    public static final String VERIFY_RELOAD = wrap(WIDE_WIDTH_PX, "VERIFY_RELOAD");

    public static final String INCLUDE_DECEASED = wrap(WIDE_WIDTH_PX, "INCLUDE_DECEASED");

    public static final String CONVERT_BUTTON = wrap(COMPACT_WIDTH_PX, "CONVERT_BUTTON");

    public static final String OPEN_OUTPUT_BUTTON = wrap(COMPACT_WIDTH_PX, "OPEN_OUTPUT_BUTTON");

    public static final String OPEN_REPORT_BUTTON = wrap(COMPACT_WIDTH_PX, "OPEN_REPORT_BUTTON");

    public static final String BANNER_STATUS = wrap(COMPACT_WIDTH_PX, "BANNER_STATUS");

    public static final String TAB_REPORT = wrap(WIDE_WIDTH_PX, "TAB_REPORT");

    public static final String TAB_LOG = wrap(COMPACT_WIDTH_PX, "TAB_LOG");

    private ConverterTooltips() {
    }

    private static String wrap(int widthPx, String name) {
        return "<html><body style='width: " + widthPx + "px;'>"
              + "<p style='margin: 0 0 6px 0;'><b>"
              + Messages.getString("ConverterTooltips." + name + ".title") + "</b></p>"
              + Messages.getString("ConverterTooltips." + name + ".text")
              + "</body></html>";
    }
}
