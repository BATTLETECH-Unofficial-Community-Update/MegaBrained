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
package io.github.megabrained.converter.campaign;

import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.CodeSource;
import java.security.ProtectionDomain;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

import io.github.megabrained.converter.HbsToMekHqCli;
import io.github.megabrained.converter.Messages;
import jakarta.annotation.Nullable;

/**
 * Builds child JVM commands for running {@link HbsToMekHqCli} with working directory set to the target MekHQ
 * installation folder so MekHQ's relative {@code data/} lookups always resolve cleanly regardless of the caller's
 * current working directory.
 */
public final class ConverterProcessLauncher {
    private static final Logger LOGGER = Logger.getLogger(ConverterProcessLauncher.class.getName());

    private ConverterProcessLauncher() {
    }

    /**
     * Checks whether the current process working directory already matches {@code mekhqDir}.
     *
     * @param mekhqDir target MekHQ installation directory
     *
     * @return {@code true} if current working directory resolves to the same path as {@code mekhqDir}
     */
    public static boolean isRunningInMekHqDir(Path mekhqDir) {
        Path cwd = Path.of("").toAbsolutePath().normalize();
        Path target = mekhqDir.toAbsolutePath().normalize();
        if (!Files.exists(target)) {
            return false;
        }
        try {
            return Files.isSameFile(cwd, target);
        } catch (IOException ex) {
            LOGGER.log(Level.FINE, "Unable to compare working directory " + cwd + " with " + target, ex);
            return cwd.equals(target);
        }
    }

    /**
     * Validates that {@code mekhqDir} contains the required MekHQ installation files ({@code MekHQ.jar},
     * {@code MegaMek.jar}, {@code MegaMekLab.jar}, and {@code data/}).
     *
     * @param mekhqDir candidate MekHQ installation directory
     *
     * @return {@code null} if valid, or a descriptive validation error message
     */
    public static @Nullable String validateMekHqDir(@Nullable Path mekhqDir) {
        if ((mekhqDir == null) || !Files.isDirectory(mekhqDir)) {
            return Messages.getString("ConverterProcessLauncher.mekhqFolderDoesNotExist");
        }
        for (String requiredJar : List.of("MekHQ.jar", "MegaMek.jar", "MegaMekLab.jar")) {
            if (!Files.isRegularFile(mekhqDir.resolve(requiredJar))) {
                return Messages.getString("ConverterProcessLauncher.missingIn", requiredJar, mekhqDir);
            }
        }
        if (!Files.isDirectory(mekhqDir.resolve("data"))) {
            return Messages.getString("ConverterProcessLauncher.missingDataFolderIn", mekhqDir);
        }
        return null;
    }

    /**
     * Constructs a {@link ProcessBuilder} that executes {@link HbsToMekHqCli} headlessly with working directory set
     * to {@code options.mekhqDir()} and classpath assembled from the converter's code source plus the selected
     * MekHQ installation's jars.
     *
     * @param options conversion options (all paths already normalized)
     *
     * @return configured {@link ProcessBuilder}
     */
    public static ProcessBuilder buildChildProcess(ConversionOptions options) {
        Objects.requireNonNull(options, "options");
        String javaBin = resolveJavaExecutable();
        String classpath = buildClasspath(options.mekhqDir());

        List<String> cmd = new ArrayList<>();
        cmd.add(javaBin);
        cmd.add("-Xmx2g");
        cmd.add("--add-opens");
        cmd.add("java.base/java.util=ALL-UNNAMED");
        cmd.add("--add-opens");
        cmd.add("java.base/java.util.concurrent=ALL-UNNAMED");
        cmd.add("-Djava.awt.headless=true");
        cmd.add("-Dlog4j2.configurationFile=log4j2-megabrained.xml");
        cmd.add("-XX:-UseBASE64Intrinsics");
        cmd.add("-cp");
        cmd.add(classpath);
        cmd.add(HbsToMekHqCli.class.getName());
        cmd.add("--input");
        cmd.add(options.inputFile().toString());
        cmd.add("--mekhq");
        cmd.add(options.mekhqDir().toString());
        cmd.add("--out");
        cmd.add(options.outputDir().toString());
        if (options.userDir() != null) {
            cmd.add("--user-dir");
            cmd.add(options.userDir().toString());
        }
        if (options.mapsDir() != null) {
            cmd.add("--maps-dir");
            cmd.add(options.mapsDir().toString());
        }
        if (options.includeDeceased()) {
            cmd.add("--include-deceased");
        }
        if (!options.verify()) {
            cmd.add("--no-verify");
        }
        if (!options.fillSupportStaff()) {
            cmd.add("--no-fill-support-staff");
        }
        cmd.add("--no-reexec");

        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.directory(options.mekhqDir().toFile());
        pb.redirectErrorStream(true);
        return pb;
    }

    /**
     * Builds the child's classpath from this converter and {@code MekHQ.jar}, whose manifest names MegaMek, MegaMekLab
     * and the library versions that MekHQ itself runs with.
     */
    private static String buildClasspath(Path mekhqDir) {
        List<String> entries = new ArrayList<>();
        Path codeSource = locateConverterCodeSource();
        if (codeSource != null) {
            entries.add(codeSource.toString());
            // A Gradle build keeps build/resources/main apart from build/classes/java/main
            Path resources = codeSource.resolve("../../../resources/main").normalize();
            if (Files.isDirectory(resources)) {
                entries.add(resources.toString());
            }
        }
        entries.add(mekhqDir.resolve("MekHQ.jar").toString());
        return String.join(File.pathSeparator, entries);
    }

    /**
     * Returns the directory containing the running converter JAR or wrapped executable, or {@code null} if unknown.
     *
     * @return parent directory of the converter code source, or {@code null}
     */
    public static @Nullable Path locateConverterDir() {
        Path codeSource = locateConverterCodeSource();
        if (codeSource == null) {
            return null;
        }
        Path normalized = codeSource.toAbsolutePath().normalize();
        return Files.isDirectory(normalized) ? normalized : normalized.getParent();
    }

    private static @Nullable Path locateConverterCodeSource() {
        ProtectionDomain domain = HbsToMekHqCli.class.getProtectionDomain();
        if (domain == null) {
            return null;
        }
        CodeSource source = domain.getCodeSource();
        if (source == null) {
            return null;
        }
        URL location = source.getLocation();
        if (location == null) {
            return null;
        }
        try {
            return Path.of(location.toURI());
        } catch (URISyntaxException ex) {
            LOGGER.log(Level.WARNING, "Unable to resolve converter code source URI " + location, ex);
            return null;
        }
    }

    private static String resolveJavaExecutable() {
        Path javaHome = Path.of(System.getProperty("java.home"), "bin");
        for (String name : List.of("java.exe", "java")) {
            Path launcher = javaHome.resolve(name);
            if (Files.isRegularFile(launcher)) {
                return launcher.toString();
            }
        }
        return "java";
    }
}
