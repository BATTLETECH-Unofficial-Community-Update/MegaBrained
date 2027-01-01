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

import java.nio.file.Path;

import io.github.megabrained.converter.campaign.ConversionOptions;
import jakarta.annotation.Nullable;

/**
 * Pure, headless-safe command-line argument parser and launch-mode router for {@link HbsToMekHqCli}.
 *
 * @param mode             selected execution mode ({@link Mode#GUI}, {@link Mode#CLI}, or {@link Mode#HELP})
 * @param options          parsed conversion options when {@code mode == Mode.CLI}, or {@code null}
 * @param initialInput     optional prefill input path for GUI mode
 * @param initialMekhq     optional prefill MekHQ path for GUI mode
 * @param initialOutput    optional prefill output path for GUI mode
 * @param initialUserDir   optional prefill MegaMek user dir for GUI mode
 * @param initialMapsDir   optional prefill custom maps dir for GUI mode
 * @param includeDeceased  whether deceased pilots should be included
 * @param verify           whether headless reload verification should run
 * @param fillSupportStaff whether MekHQ support staff and ship crew fill-in should run
 * @param noReexec         internal flag preventing recursive child JVM spawning
 */
public record CliArgs(
      Mode mode,
      @Nullable ConversionOptions options,
      @Nullable Path initialInput,
      @Nullable Path initialMekhq,
      @Nullable Path initialOutput,
      @Nullable Path initialUserDir,
      @Nullable Path initialMapsDir,
      boolean includeDeceased,
      boolean verify,
      boolean fillSupportStaff,
      boolean noReexec) {

    /**
     * Launch mode determined from command-line arguments.
     */
    public enum Mode {
        GUI,
        CLI,
        HELP
    }

    /**
     * Parses CLI arguments using {@code System.getenv("MEKHQ_HOME")} as the default MekHQ directory fallback.
     *
     * @param args raw command-line arguments
     *
     * @return parsed argument specification
     *
     * @throws IllegalArgumentException if unknown flags or missing required CLI values are supplied
     */
    public static CliArgs parse(String[] args) {
        return parse(args, System.getenv("MEKHQ_HOME"));
    }

    /**
     * Parses CLI arguments with an explicit {@code mekhqHomeEnv} fallback (testable without mutating environment).
     *
     * @param args         raw command-line arguments
     * @param mekhqHomeEnv optional {@code MEKHQ_HOME} environment variable value, or {@code null}
     *
     * @return parsed argument specification
     *
     * @throws IllegalArgumentException if arguments are invalid or incomplete for CLI mode
     */
    public static CliArgs parse(String[] args, @Nullable String mekhqHomeEnv) {
        if ((args == null) || (args.length == 0)) {
            Path envPath = ((mekhqHomeEnv != null) && !mekhqHomeEnv.isBlank())
                  ? Path.of(mekhqHomeEnv.trim()).toAbsolutePath().normalize()
                  : null;
            return new CliArgs(Mode.GUI, null, null, envPath, null, null, null, false, true, true, false);
        }

        boolean explicitGui = false;
        boolean help = false;
        boolean includeDeceased = false;
        boolean verify = true;
        boolean fillSupportStaff = true;
        boolean noReexec = false;

        Path input = null;
        Path mekhq = null;
        Path out = null;
        Path userDir = null;
        Path mapsDir = null;

        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            switch (arg) {
                case "--help", "-h" -> help = true;
                case "--gui" -> explicitGui = true;
                case "--include-deceased" -> includeDeceased = true;
                case "--no-verify" -> verify = false;
                case "--no-fill-support-staff" -> fillSupportStaff = false;
                case "--no-reexec" -> noReexec = true;
                case "--input", "-i" -> input = Path.of(requireValue(args, ++i, arg)).toAbsolutePath().normalize();
                case "--mekhq", "-m" -> mekhq = Path.of(requireValue(args, ++i, arg)).toAbsolutePath().normalize();
                case "--out", "-o" -> out = Path.of(requireValue(args, ++i, arg)).toAbsolutePath().normalize();
                case "--user-dir" -> userDir = Path.of(requireValue(args, ++i, arg)).toAbsolutePath().normalize();
                case "--maps-dir" -> mapsDir = Path.of(requireValue(args, ++i, arg)).toAbsolutePath().normalize();
                default -> throw new IllegalArgumentException("Unknown argument: " + arg);
            }
        }

        if (help) {
            return new CliArgs(Mode.HELP, null, input, mekhq, out, userDir, mapsDir,
                  includeDeceased, verify, fillSupportStaff, noReexec);
        }

        if ((mekhq == null) && (mekhqHomeEnv != null) && !mekhqHomeEnv.isBlank()) {
            mekhq = Path.of(mekhqHomeEnv.trim()).toAbsolutePath().normalize();
        }

        if (explicitGui) {
            return new CliArgs(Mode.GUI, null, input, mekhq, out, userDir, mapsDir,
                  includeDeceased, verify, fillSupportStaff, noReexec);
        }

        if (input == null) {
            throw new IllegalArgumentException("Missing required option --input <hbs-export.json>");
        }
        if (mekhq == null) {
            throw new IllegalArgumentException("Missing required option --mekhq <mekhq-install-dir> (or MEKHQ_HOME)");
        }
        if (out == null) {
            throw new IllegalArgumentException("Missing required option --out <output-dir>");
        }

        ConversionOptions options = new ConversionOptions(
              input, mekhq, out, userDir, mapsDir, includeDeceased, verify, fillSupportStaff);
        return new CliArgs(Mode.CLI, options, input, mekhq, out, userDir, mapsDir,
              includeDeceased, verify, fillSupportStaff, noReexec);
    }

    /**
     * Returns formatted CLI usage text.
     *
     * @return multi-line help text
     */
    public static String usageText() {
        return """
               MegaBrained HBS BattleTech to MekHQ Campaign Converter (hbs2mekhq)

               Usage:
                 Launch desktop GUI (default when invoked with no arguments or --gui):
                   MegaBrainedConverter.exe [--gui]
                   (or via Gradle: ./gradlew run -PmekhqDir=<mekhq-install-dir>)

                 Run headless CLI conversion:
                   java -cp "<hbs2mekhq.jar;MekHQ.jar>" io.github.megabrained.converter.HbsToMekHqCli \\
                     --input <hbs-export.json> \\
                     --mekhq <mekhq-install-dir> \\
                     --out <output-dir> \\
                     [--user-dir <megamek-user-dir>] \\
                     [--maps-dir <custom-maps-dir>] \\
                     [--include-deceased] \\
                     [--no-fill-support-staff] \\
                     [--no-verify]

               Options:
                 --gui                    Launch the Swing desktop GUI
                 --input, -i <file>       Path to exported hbs-export.json
                 --mekhq, -m <dir>        Path to MekHQ installation directory (defaults to MEKHQ_HOME)
                 --out, -o <dir>          Output directory for .cpnx.gz, userdata/, and reports
                 --user-dir <dir>         Optional MegaMek user data folder for auto-installing portraits and MTFs
                 --maps-dir <dir>         Optional folder containing custom JSON mapping overrides
                 --include-deceased       Import deceased (memorial wall) pilots as KIA personnel
                 --no-fill-support-staff  Disable MekHQ generator fill-in for ship crew and company support staff
                 --no-verify              Skip post-write headless CampaignFactory reload verification
                 --help, -h               Show this help text
               """;
    }

    private static String requireValue(String[] args, int index, String flag) {
        if ((index >= args.length) || args[index].startsWith("-")) {
            throw new IllegalArgumentException("Option " + flag + " requires a value");
        }
        return args[index];
    }
}
