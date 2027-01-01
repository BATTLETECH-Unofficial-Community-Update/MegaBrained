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

    public static final String INPUT_EXPORT = wrap(WIDE_WIDTH_PX,
          "HBS Export (hbs-export.json)",
          "<p style='margin: 0 0 6px 0;'>The JSON snapshot exported in-game from HBS BattleTech "
                + "(retail 1.9.1 or Unity 7 UCU) by the MegaBrained mod "
                + "(<b>Esc &rarr; EXPORT TO MEKHQ</b> or <b>Ctrl+Shift+E</b>).</p>"
                + "<p style='margin: 0 0 6px 0;'>Usually located under "
                + "<code>&lt;BattleTech&gt;/Mods/MegaBrained/exports/&lt;company&gt;-day-&lt;n&gt;/"
                + "hbs-export.json</code>.</p>"
                + "<p style='margin: 0;'>Rendered pilot portraits in the adjacent <code>portraits/</code> "
                + "folder are detected and staged automatically.</p>");

    public static final String MEKHQ_INSTALL = wrap(WIDE_WIDTH_PX,
          "MekHQ Install Folder",
          "<p style='margin: 0 0 6px 0;'>Root directory of your MegaMek / MekHQ (0.51.01+) installation "
                + "&mdash; the folder containing <code>MekHQ.jar</code>, <code>MegaMek.jar</code>, "
                + "<code>MegaMekLab.jar</code>, and <code>data/</code>.</p>"
                + "<p style='margin: 0 0 6px 0;'>Auto-detected when <code>MegaBrainedConverter.exe</code> "
                + "(or <code>.jar</code>) is placed inside your MekHQ folder or when the <code>MEKHQ_HOME</code> "
                + "environment variable is set.</p>"
                + "<p style='margin: 0;'>Used to load canonical units, factions, and star systems "
                + "and to verify the converted campaign; MekHQ's core jars and <code>data/</code> files are "
                + "never modified.</p>");

    public static final String MEKHQ_STATUS = wrap(COMPACT_WIDTH_PX,
          "MekHQ Folder Check",
          "<p style='margin: 0;'>Live check confirming whether the selected MekHQ folder contains "
                + "<code>MekHQ.jar</code>, <code>MegaMek.jar</code>, <code>MegaMekLab.jar</code>, and "
                + "<code>data/</code>.</p>");

    public static final String OUTPUT_DIR = wrap(WIDE_WIDTH_PX,
          "Output Folder",
          "<p style='margin: 0 0 6px 0;'>Destination folder where MegaBrained writes your converted campaign:</p>"
                + "<p style='margin: 0 0 6px 0;'>"
                + "&bull; <code>&lt;company-slug&gt;.cpnx.gz</code> &mdash; ready to open in MekHQ "
                + "(<b>Load Campaign</b>)<br>"
                + "&bull; <code>userdata/</code> &mdash; staged pilot portraits and any custom "
                + "<code>.mtf</code> / <code>.blk</code> unit files (refits &amp; Argo)<br>"
                + "&bull; <code>translation-report.md</code> &amp; <code>.json</code> &mdash; full summary of "
                + "every mapped and unmapped item</p>"
                + "<p style='margin: 0;'>Defaults to <code>&lt;MekHQ Install&gt;/campaigns/megabrained</code> "
                + "so your converted save sits inside MekHQ's Load Campaign folder without cluttering existing "
                + "campaigns.</p>");

    public static final String MEGAMEK_USER_DATA = wrap(WIDE_WIDTH_PX,
          "MegaMek User Data (Optional)",
          "<p style='margin: 0 0 6px 0;'>Your shared MegaMek / MekHQ <b>User Files Directory</b> "
                + "(configured inside MegaMek or MekHQ under <b>Client Settings &rarr; User Files Directory</b>, "
                + "or in the MegaMek Launcher). Auto-detected from <code>mmconf/clientsettings.xml</code> when "
                + "configured there.</p>"
                + "<p style='margin: 0 0 6px 0;'><b>When set:</b> MegaBrained automatically copies exported "
                + "pilot portraits to <code>&lt;User Data&gt;/data/images/portraits/&lt;company-slug&gt;/</code>, "
                + "custom unit files (<code>.mtf</code> refits &amp; Argo <code>.blk</code>) to "
                + "<code>&lt;User Data&gt;/data/mekfiles/</code>, and any exported retail Argo graphics to "
                + "<code>data/images/units/</code> and <code>data/images/fluff/DropShip/</code>. "
                + "(Note: MegaMek's hex tileset reads 84&times;72 unit sprites from "
                + "<code>&lt;MekHQ&gt;/userdata/data/images/units/</code>.)</p>"
                + "<p style='margin: 0;'><b>When left blank:</b> Nothing is lost &mdash; those exact files are "
                + "still staged under <code>&lt;Output Folder&gt;/userdata/</code> so you can copy them manually "
                + "whenever you like.</p>");

    public static final String USER_DIR_STATUS = wrap(COMPACT_WIDTH_PX,
          "MegaMek Client Settings Check",
          "<p style='margin: 0;'>Reads <code>UserDir</code> from the selected MekHQ folder's "
                + "<code>mmconf/clientsettings.xml</code> so you can see whether MekHQ already has a User Files "
                + "Directory configured and whether it matches the path above.</p>");

    public static final String CUSTOM_MAPPING_TABLES = wrap(WIDE_WIDTH_PX,
          "Custom Mapping Tables (Optional)",
          "<p style='margin: 0 0 6px 0;'>Optional folder of JSON override files to customize how HBS "
                + "BattleTech data translates into MekHQ (useful for modpacks, custom units, or house-rule "
                + "skill scaling). Supply only the file(s) you want to change; any omitted file falls back to "
                + "the bundled Vanilla + BTA defaults:</p>"
                + "<p style='margin: 0 0 6px 0;'>"
                + "&bull; <code>skills.json</code> &mdash; Gunnery/Piloting/Guts/Tactics &amp; tech skill "
                + "scaling<br>"
                + "&bull; <code>abilities.json</code> &mdash; pilot abilities &amp; traits &rarr; MekHQ SPAs<br>"
                + "&bull; <code>factions.json</code> &mdash; HBS faction IDs &rarr; MekHQ codes &amp; regard "
                + "scale<br>"
                + "&bull; <code>units.json</code> &mdash; def/chassis/UI names &amp; DropShips &rarr; MegaMek "
                + "names<br>"
                + "&bull; <code>equipment.json</code> &mdash; weapons, ammo &amp; gear &rarr; <code>.mtf</code> "
                + "names &amp; ignored upgrades<br>"
                + "&bull; <code>systems.json</code> &mdash; star system overrides &amp; fallback world "
                + "(<code>Galatea</code>)</p>"
                + "<p style='margin: 0;'><b>When left blank:</b> Uses MegaBrained's built-in Vanilla + BTA "
                + "mapping tables.</p>");

    public static final String FILL_SUPPORT_STAFF = wrap(WIDE_WIDTH_PX,
          "Generate Missing Support Staff &amp; Ship Crew",
          "<p style='margin: 0 0 6px 0;'>Runs MekHQ's built-in <code>MultiCrewAssembler</code> and "
                + "<code>SupportPersonnelGenerator</code> after importing your HBS roster to fill in missing "
                + "DropShip vessel crews, multi-crew vehicle crews, shortfall MekTechs, Mechanics, Battle Armor "
                + "Techs, Doctors, Administrators, Astech/Medic pools, and maintenance assignments.</p>"
                + "<p style='margin: 0;'>Never overwrites or duplicates your imported HBS pilots, commander, or "
                + "techs. Uncheck to import only personnel exported directly from HBS.</p>");

    public static final String VERIFY_RELOAD = wrap(WIDE_WIDTH_PX,
          "Verify Generated Campaign via MekHQ Reload",
          "<p style='margin: 0 0 6px 0;'>Reloads the written <code>.cpnx.gz</code> headlessly through "
                + "MekHQ's <code>CampaignFactory</code> right after conversion to confirm company name, date, "
                + "star system, funds, unit entities, and personnel counts round-trip cleanly "
                + "(<code>RESULT=OK</code>).</p>"
                + "<p style='margin: 0;'>Recommended to leave checked; uncheck only to skip the post-write "
                + "verification step.</p>");

    public static final String INCLUDE_DECEASED = wrap(WIDE_WIDTH_PX,
          "Include Deceased (Graveyard) Pilots",
          "<p style='margin: 0 0 6px 0;'>Imports fallen pilots from your HBS Memorial Wall / Graveyard as "
                + "KIA personnel in MekHQ.</p>"
                + "<p style='margin: 0;'>Requires <code>\"IncludeGraveyard\": true</code> in the HBS mod's "
                + "<code>settings.json</code> when exporting. Leave unchecked to import only active "
                + "personnel.</p>");

    public static final String CONVERT_BUTTON = wrap(COMPACT_WIDTH_PX,
          "Convert Campaign",
          "<p style='margin: 0;'>Validates all paths, saves your current settings for next launch, and runs "
                + "the conversion in the background against the selected MekHQ installation.</p>");

    public static final String OPEN_OUTPUT_BUTTON = wrap(COMPACT_WIDTH_PX,
          "Open Output Folder",
          "<p style='margin: 0;'>Opens the output directory in your file manager so you can access "
                + "<code>&lt;company-slug&gt;.cpnx.gz</code>, <code>userdata/</code>, and reports. Enabled "
                + "after a conversion completes.</p>");

    public static final String OPEN_REPORT_BUTTON = wrap(COMPACT_WIDTH_PX,
          "Open Translation Report",
          "<p style='margin: 0;'>Opens <code>translation-report.md</code> in your default Markdown or text "
                + "viewer. Enabled once a report is written.</p>");

    public static final String BANNER_STATUS = wrap(COMPACT_WIDTH_PX,
          "Conversion Status",
          "<p style='margin: 0;'>Shows whether the converter is ready, running, verified OK, verified with "
                + "warnings to review, or stopped on an error.</p>");

    public static final String TAB_REPORT = wrap(WIDE_WIDTH_PX,
          "Translation Report",
          "<p style='margin: 0;'>Human-readable Markdown summary of the last conversion: company metadata, "
                + "every unit resolution (stock vs. custom <code>.mtf</code> vs. unmapped), pilot skills, SPAs, "
                + "portraits, faction standings, generated support staff, reload verification, and warnings.</p>");

    public static final String TAB_LOG = wrap(COMPACT_WIDTH_PX,
          "Conversion Log",
          "<p style='margin: 0;'>Live console output from the MekHQ conversion process, useful for monitoring "
                + "progress or diagnosing errors.</p>");

    private ConverterTooltips() {
    }

    private static String wrap(int widthPx, String title, String bodyHtml) {
        return "<html><body style='width: " + widthPx + "px;'>"
              + "<p style='margin: 0 0 6px 0;'><b>" + title + "</b></p>"
              + bodyHtml
              + "</body></html>";
    }
}
