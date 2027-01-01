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
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import io.github.megabrained.converter.HbsToMekHqCli;
import jakarta.annotation.Nullable;

/**
 * Builds child JVM commands for running {@link HbsToMekHqCli} with working directory set to the target MekHQ
 * installation folder so MekHQ's relative {@code data/} lookups always resolve cleanly regardless of the caller's
 * current working directory.
 */
public final class ConverterProcessLauncher {
    private static final Logger LOGGER = Logger.getLogger(ConverterProcessLauncher.class.getName());
    private static final Pattern VERSIONED_JAR = Pattern.compile("^(.+?)-\\d[\\w.-]*\\.jar$");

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
            return "MekHQ folder does not exist.";
        }
        for (String requiredJar : List.of("MekHQ.jar", "MegaMek.jar", "MegaMekLab.jar")) {
            if (!Files.isRegularFile(mekhqDir.resolve(requiredJar))) {
                return "Missing " + requiredJar + " in " + mekhqDir;
            }
        }
        if (!Files.isDirectory(mekhqDir.resolve("data"))) {
            return "Missing data/ folder in " + mekhqDir;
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
     *
     * @throws IOException if the MekHQ classpath cannot be enumerated
     */
    public static ProcessBuilder buildChildProcess(ConversionOptions options) throws IOException {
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
     * Builds a deduplicated classpath string combining this converter's JAR/classes location with the selected
     * MekHQ installation's core JARs and {@code lib/*.jar}.
     *
     * @param mekhqDir MekHQ installation directory
     *
     * @return OS-appropriate classpath string
     *
     * @throws IOException if {@code lib/} cannot be listed
     */
    public static String buildClasspath(Path mekhqDir) throws IOException {
        List<String> entries = new ArrayList<>();

        // Include converter classes/resources (either built hbs2mekhq.jar or Gradle build/classes + build/resources)
        Path codeSource = locateConverterCodeSource();
        if (codeSource != null) {
            entries.add(codeSource.toString());
            if (Files.isDirectory(codeSource)) {
                Path ancestor = codeSource;
                for (int depth = 0; (depth < 4) && (ancestor != null); depth++) {
                    Path resourcesMain = ancestor.resolve("resources").resolve("main");
                    if (Files.isDirectory(resourcesMain)) {
                        entries.add(resourcesMain.toString());
                        break;
                    }
                    ancestor = ancestor.getParent();
                }
            }
        }

        for (String coreJar : List.of("MekHQ.jar", "MegaMek.jar", "MegaMekLab.jar")) {
            Path jarPath = mekhqDir.resolve(coreJar);
            if (Files.isRegularFile(jarPath)) {
                entries.add(jarPath.toString());
            }
        }

        Path libDir = mekhqDir.resolve("lib");
        if (Files.isDirectory(libDir)) {
            Map<String, Path> latestByArtifact = new LinkedHashMap<>();
            List<Path> sortedJars;
            try (Stream<Path> stream = Files.list(libDir)) {
                sortedJars = stream
                      .filter(Files::isRegularFile)
                      .filter(p -> p.getFileName().toString().endsWith(".jar"))
                      .sorted(Comparator.comparing(p -> p.getFileName().toString()))
                      .toList();
            }
            for (Path jar : sortedJars) {
                String name = jar.getFileName().toString();
                if ("MekHQ.jar".equals(name) || "MegaMek.jar".equals(name) || "MegaMekLab.jar".equals(name)) {
                    continue;
                }
                Matcher m = VERSIONED_JAR.matcher(name);
                String key = m.matches() ? m.group(1) : name;
                latestByArtifact.put(key, jar);
            }
            for (Path jar : latestByArtifact.values()) {
                entries.add(jar.toString());
            }
        }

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
        String bundled = findJavaInHome(System.getProperty("java.home"));
        if (bundled != null) {
            return bundled;
        }
        String envHome = findJavaInHome(System.getenv("JAVA_HOME"));
        if (envHome != null) {
            return envHome;
        }
        return "java";
    }

    private static @Nullable String findJavaInHome(@Nullable String home) {
        if ((home == null) || home.isBlank()) {
            return null;
        }
        Path homePath = Path.of(home.trim());
        Path windowsJava = homePath.resolve("bin").resolve("java.exe");
        if (Files.isRegularFile(windowsJava)) {
            return windowsJava.toString();
        }
        Path unixJava = homePath.resolve("bin").resolve("java");
        if (Files.isRegularFile(unixJava)) {
            return unixJava.toString();
        }
        return null;
    }
}
