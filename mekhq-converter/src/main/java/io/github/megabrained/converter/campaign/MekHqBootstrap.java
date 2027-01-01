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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Objects;

import jakarta.annotation.Nullable;
import megamek.client.generator.RandomCallsignGenerator;
import megamek.client.generator.RandomNameGenerator;
import megamek.common.Configuration;
import megamek.common.equipment.EquipmentType;
import megamek.common.loaders.MekSummaryCache;
import megamek.common.preference.ClientPreferences;
import megamek.logging.MMLogger;
import mekhq.campaign.finances.CurrencyManager;
import mekhq.campaign.finances.financialInstitutions.FinancialInstitutions;
import mekhq.campaign.mission.scenarios.atb.AtBScenarioModifier;
import mekhq.campaign.personnel.Bloodname;
import mekhq.campaign.personnel.SpecialAbility;
import mekhq.campaign.personnel.backgrounds.RandomCompanyNameGenerator;
import mekhq.campaign.personnel.medical.advancedMedical.InjuryTypes;
import mekhq.campaign.personnel.ranks.Ranks;
import mekhq.campaign.personnel.skills.SkillType;
import mekhq.campaign.universe.Factions;
import mekhq.campaign.universe.Systems;
import mekhq.campaign.universe.eras.Eras;

/**
 * Headless bootstrapper for MekHQ {@code 0.51.01} and MegaMek static registries (currencies, eras, ranks, skills,
 * SPAs, factions, planetary systems, equipment types, and {@link MekSummaryCache}).
 */
public final class MekHqBootstrap {
    private static final MMLogger LOGGER = MMLogger.create(MekHqBootstrap.class);

    private static boolean initialized = false;
    private static @Nullable Path initializedMekHqDir = null;

    private MekHqBootstrap() {
    }

    /**
     * Initializes MegaMek and MekHQ static data registries against {@code mekhqDir}. Subsequent calls in the same JVM
     * are no-ops once initialized.
     *
     * <p>MekHQ loads several universe XML/YAML files relative to the process working directory ({@code data/...}), so
     * callers should run with working directory equal to {@code mekhqDir} (see
     * {@link ConverterProcessLauncher}).</p>
     *
     * @param mekhqDir path to the MekHQ installation directory
     *
     * @throws IOException if MekHQ data files are missing or fail to load
     */
    public static synchronized void ensureInitialized(Path mekhqDir) throws IOException {
        Objects.requireNonNull(mekhqDir, "mekhqDir");
        Path normalized = mekhqDir.toAbsolutePath().normalize();
        if (initialized && normalized.equals(initializedMekHqDir)) {
            return;
        }

        Path dataDir = normalized.resolve("data");
        if (!Files.isDirectory(dataDir)) {
            throw new IOException("MekHQ data directory not found: " + dataDir);
        }

        Configuration.setDataDir(dataDir.toFile());
        Configuration.setConfigDir(normalized.resolve("mmconf").toFile());
        Configuration.setDocsDir(normalized.resolve("docs").toFile());

        LOGGER.info("Bootstrapping MekHQ headless registries from {}", normalized);

        try {
            CurrencyManager.getInstance().loadCurrencies();
            Eras.initializeEras();
            FinancialInstitutions.initializeFinancialInstitutions();
            InjuryTypes.registerAll();
            Ranks.initializeRankSystems();
            SkillType.initializeTypes();
            Arrays.sort(SkillType.getSkillList());
            SpecialAbility.initializeSPA(false);
            AtBScenarioModifier.initializeScenarioModifiers(false);
            Factions.setInstance(Factions.loadDefault(false));
            RandomNameGenerator.getInstance();
            RandomCallsignGenerator.getInstance();
            RandomCompanyNameGenerator.getInstance();
            Bloodname.loadBloodnameData();
            Systems.initializeDefaultSystems();
            EquipmentType.initializeTypes();
        } catch (IOException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IOException("Failed to bootstrap MekHQ registries from " + normalized, ex);
        }

        // Trigger MekSummaryCache loading and block cleanly until ready
        MekSummaryCache cache = MekSummaryCache.getInstance();
        cache.getAllMeks();

        initialized = true;
        initializedMekHqDir = normalized;
        LOGGER.info("MekHQ bootstrap complete ({} planetary systems, {} factions, {} units)",
              Systems.getInstance().getSystems().size(),
              Factions.getInstance().getFactions().size(),
              cache.getAllMeks().length);
    }

    /**
     * Points MegaMek's transient {@code megamek.userDir} override at {@code userDataDir} without modifying saved
     * preferences on disk, and refreshes {@link MekSummaryCache} so newly generated custom {@code .mtf} files can be
     * resolved during headless reload verification.
     *
     * @param userDataDir staged {@code <out>/userdata} directory containing {@code data/mekfiles/*.mtf}
     *
     * @return the previous value of {@code megamek.userDir} (or {@code null} if unset) for restoration via
     *         {@link #restoreUserDir(String)}
     */
    public static synchronized @Nullable String refreshCustomUnits(Path userDataDir) {
        Objects.requireNonNull(userDataDir, "userDataDir");
        String previous = System.getProperty(ClientPreferences.USER_DIR_PROPERTY);
        System.setProperty(ClientPreferences.USER_DIR_PROPERTY, userDataDir.toAbsolutePath().normalize().toString());
        LOGGER.info("Refreshing MekSummaryCache with megamek.userDir={}", userDataDir);
        MekSummaryCache.refreshUnitData(false);
        MekSummaryCache.getInstance().getAllMeks();
        return previous;
    }

    /**
     * Restores the transient {@code megamek.userDir} system property after reload verification so subsequent runs in
     * the same JVM do not inherit a prior run's staged directory.
     *
     * @param previousUserDir previous value returned by {@link #refreshCustomUnits(Path)}, or {@code null} to clear
     */
    public static synchronized void restoreUserDir(@Nullable String previousUserDir) {
        if (previousUserDir == null) {
            System.clearProperty(ClientPreferences.USER_DIR_PROPERTY);
        } else {
            System.setProperty(ClientPreferences.USER_DIR_PROPERTY, previousUserDir);
        }
    }

    /**
     * Returns whether MekHQ registries have been initialized in this JVM.
     *
     * @return {@code true} if initialized
     */
    public static synchronized boolean isInitialized() {
        return initialized;
    }
}
