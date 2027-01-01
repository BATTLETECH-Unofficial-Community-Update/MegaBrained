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

import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;

import io.github.megabrained.converter.CliArgs;

/**
 * Installs FlatLaf (falling back gracefully to the system Look &amp; Feel) and opens {@link ConverterFrame} on the
 * Swing Event Dispatch Thread.
 */
public final class ConverterGui {
    private static final Logger LOGGER = Logger.getLogger(ConverterGui.class.getName());

    private ConverterGui() {
    }

    /**
     * Launches the converter desktop window on the Swing EDT.
     *
     * @param initialArgs optional CLI prefill arguments
     */
    public static void launch(CliArgs initialArgs) {
        SwingUtilities.invokeLater(() -> {
            installLookAndFeel();
            ConverterFrame frame = new ConverterFrame(initialArgs, new ConverterPreferences());
            frame.setVisible(true);
        });
    }

    /**
     * Installs FlatLaf Dark when available on the runtime classpath, falling back to the OS Look &amp; Feel.
     */
    static void installLookAndFeel() {
        try {
            Class<?> flatDark = Class.forName("com.formdev.flatlaf.FlatDarkLaf");
            flatDark.getMethod("setup").invoke(null);
            return;
        } catch (ReflectiveOperationException ex) {
            LOGGER.log(Level.INFO, "FlatLaf unavailable on classpath ({0}); using system Look & Feel", ex.getMessage());
        }
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (ReflectiveOperationException | UnsupportedLookAndFeelException ex) {
            LOGGER.log(Level.WARNING, "Unable to set system Look & Feel; keeping Swing default", ex);
        }
    }
}
