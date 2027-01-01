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

import java.awt.GraphicsEnvironment;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.logging.Level;
import java.util.logging.Logger;

import io.github.megabrained.converter.campaign.CampaignBuilder;
import io.github.megabrained.converter.campaign.ConversionOptions;
import io.github.megabrained.converter.campaign.ConversionResult;
import io.github.megabrained.converter.campaign.ConverterProcessLauncher;
import io.github.megabrained.converter.gui.ConverterGui;
import io.github.megabrained.converter.report.TranslationReport;

/**
 * Main entry point for MegaBrained's HBS BattleTech to MekHQ converter ({@code hbs2mekhq}).
 *
 * <p>When invoked with no arguments or with {@code --gui}, launches the Swing desktop GUI. When invoked with CLI
 * flags ({@code --input}, {@code --mekhq}, {@code --out}, etc.), executes headlessly and prints a concise summary
 * ending in {@code RESULT=OK}, {@code RESULT=FAILED}, or {@code RESULT=UNVERIFIED} (with {@code --no-verify}).</p>
 */
public final class HbsToMekHqCli {
    private static final Logger LOGGER = Logger.getLogger(HbsToMekHqCli.class.getName());

    private HbsToMekHqCli() {
    }

    /**
     * Application entry point.
     *
     * @param args command-line arguments
     */
    public static void main(String[] args) {
        if (System.getProperty("log4j2.configurationFile") == null) {
            System.setProperty("log4j2.configurationFile", "log4j2-megabrained.xml");
        }
        CliArgs parsed;
        try {
            parsed = CliArgs.parse(args);
        } catch (IllegalArgumentException ex) {
            System.err.println(Messages.getString("HbsToMekHqCli.error", ex.getMessage()));
            System.err.println();
            System.err.print(CliArgs.usageText());
            System.exit(2);
            return;
        }

        if (parsed.mode() == CliArgs.Mode.HELP) {
            System.out.print(CliArgs.usageText());
            System.exit(0);
            return;
        }

        if (parsed.mode() == CliArgs.Mode.GUI) {
            if (GraphicsEnvironment.isHeadless()) {
                System.err.println(Messages.getString("HbsToMekHqCli.cannotLaunchGuiInAHeadless"));
                System.err.print(CliArgs.usageText());
                System.exit(1);
                return;
            }
            ConverterGui.launch(parsed);
            return;
        }

        int exitCode = runCli(parsed);
        System.exit(exitCode);
    }

    /**
     * Runs headless CLI conversion and returns the process exit code ({@code 0} on success, non-zero on failure).
     *
     * @param parsed parsed CLI arguments in {@link CliArgs.Mode#CLI}
     *
     * @return exit code
     */
    static int runCli(CliArgs parsed) {
        ConversionOptions options = parsed.options();
        if (options == null) {
            System.err.println(Messages.getString("HbsToMekHqCli.internalErrorMissingConversionoptionsForCli"));
            return 2;
        }

        String mekhqError = ConverterProcessLauncher.validateMekHqDir(options.mekhqDir());
        if (mekhqError != null) {
            System.err.println(Messages.getString("HbsToMekHqCli.invalidMekhqDirectory", mekhqError));
            System.out.println("RESULT=FAILED");
            return 2;
        }

        // MekHQ's static XML/YAML loaders read relative data/ paths from the process working directory, and
        // standalone GUI/EXE launches intentionally omit MekHQ.jar from the initial classpath. Re-exec seamlessly
        // inside mekhqDir with the MekHQ classpath whenever either condition is missing.
        if (!parsed.noReexec()
              && (!ConverterProcessLauncher.isRunningInMekHqDir(options.mekhqDir()) || !isMekHqOnClasspath())) {
            return runInMekHqWorkingDir(options);
        }

        try {
            System.out.println(Messages.getString("HbsToMekHqCli.megabrainedHbs2mekhqConverting",
                  options.inputFile()));
            System.out.println(Messages.getString("HbsToMekHqCli.mekhqDirectory", options.mekhqDir()));
            System.out.println(Messages.getString("HbsToMekHqCli.outputDirectory", options.outputDir()));

            ConversionResult result = new CampaignBuilder().convert(options);
            printSummary(result);
            return result.verifiedOk() ? 0 : 1;
        } catch (Exception ex) {
            LOGGER.log(Level.SEVERE, "Campaign conversion failed", ex);
            System.err.println(Messages.getString("HbsToMekHqCli.conversionFailed",
                  ex.getClass().getSimpleName(), ex.getMessage()));
            System.out.println("RESULT=FAILED");
            return 1;
        }
    }

    private static boolean isMekHqOnClasspath() {
        try {
            Class.forName("mekhq.campaign.Campaign", false, HbsToMekHqCli.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException ex) {
            return false;
        }
    }

    private static int runInMekHqWorkingDir(ConversionOptions options) {
        try {
            ProcessBuilder pb = ConverterProcessLauncher.buildChildProcess(options);
            Process process = pb.start();
            try (BufferedReader reader = new BufferedReader(
                  new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    System.out.println(line);
                }
            }
            return process.waitFor();
        } catch (IOException ex) {
            LOGGER.log(Level.SEVERE, "Failed to launch MekHQ conversion subprocess", ex);
            System.err.println(Messages.getString("HbsToMekHqCli.failedToLaunchConverterSubprocess", ex.getMessage()));
            System.out.println("RESULT=FAILED");
            return 1;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            System.err.println(Messages.getString("HbsToMekHqCli.conversionInterrupted"));
            System.out.println("RESULT=FAILED");
            return 1;
        }
    }

    private static void printSummary(ConversionResult result) {
        TranslationReport report = result.report();
        System.out.println(Messages.getString("HbsToMekHqCli.company", report.getCompanyName()));
        System.out.println(Messages.getString("HbsToMekHqCli.campaignSave", result.campaignFile()));
        System.out.println(Messages.getString("HbsToMekHqCli.unitsImported", report.getUnits().size()));
        System.out.println(Messages.getString("HbsToMekHqCli.hbsPilotsImported", report.getSkills().size()));
        if ((report.getGeneratedSupport() != null) && report.getGeneratedSupport().enabled()) {
            System.out.println(Messages.getString("HbsToMekHqCli.mekhqGeneratedFillInPersonnelAstech",
                  report.getGeneratedSupport().persons().size(), report.getGeneratedSupport().astechPoolAdded(),
                  report.getGeneratedSupport().medicPoolAdded()));
        }
        System.out.println(Messages.getString("HbsToMekHqCli.warnings", report.getConverterWarnings().size()));
        System.out.println(Messages.getString("HbsToMekHqCli.translationReportMd", result.reportMarkdownFile()));
        System.out.println(Messages.getString("HbsToMekHqCli.translationReportJson", result.reportJsonFile()));
        if (report.getVerification().error() != null) {
            System.err.println(Messages.getString("HbsToMekHqCli.verificationDetail",
                  report.getVerification().error()));
        }
        System.out.println(report.getVerification().statusText());
    }
}
