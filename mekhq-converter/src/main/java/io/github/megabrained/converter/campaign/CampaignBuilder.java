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

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.zip.GZIPOutputStream;

import io.github.megabrained.converter.Messages;
import io.github.megabrained.converter.TextHelper;
import io.github.megabrained.converter.mapping.AbilityMapper;
import io.github.megabrained.converter.mapping.FactionMapper;
import io.github.megabrained.converter.mapping.MappingTables;
import io.github.megabrained.converter.mapping.PersonalityMapper;
import io.github.megabrained.converter.mapping.SkillMapper;
import io.github.megabrained.converter.mapping.SystemMapper;
import io.github.megabrained.converter.model.CompanyInfo;
import io.github.megabrained.converter.model.DropPairing;
import io.github.megabrained.converter.model.HbsExport;
import io.github.megabrained.converter.model.HbsExportLoader;
import io.github.megabrained.converter.model.PilotInfo;
import io.github.megabrained.converter.model.ShipInfo;
import io.github.megabrained.converter.model.SourceInfo;
import io.github.megabrained.converter.model.TechRoster;
import io.github.megabrained.converter.model.UnitInfo;
import io.github.megabrained.converter.portrait.PortraitStager;
import io.github.megabrained.converter.report.TranslationReport;
import io.github.megabrained.converter.unit.ArgoArtStager;
import io.github.megabrained.converter.unit.ArgoDropshipBuilder;
import io.github.megabrained.converter.unit.CustomMtfBuilder;
import io.github.megabrained.converter.unit.DamageApplier;
import io.github.megabrained.converter.unit.UnitResolver;
import jakarta.annotation.Nullable;
import megamek.common.enums.Gender;
import megamek.common.loaders.EntityLoadingException;
import megamek.common.loaders.MekSummary;
import megamek.common.options.OptionsConstants;
import megamek.common.units.Entity;
import megamek.common.units.Mek;
import megamek.common.units.Tank;
import megamek.logging.MMLogger;
import mekhq.MHQOptions;
import mekhq.MekHQ;
import mekhq.campaign.Campaign;
import mekhq.campaign.CampaignEventProcessor;
import mekhq.campaign.CampaignFactory;
import mekhq.campaign.Kill;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.finances.Money;
import mekhq.campaign.finances.enums.TransactionType;
import mekhq.campaign.force.Formation;
import mekhq.campaign.force.FormationLevel;
import mekhq.campaign.force.PlayerForce;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.enums.PersonnelRole;
import mekhq.campaign.personnel.enums.PersonnelStatus;
import mekhq.campaign.personnel.ranks.Rank;
import mekhq.campaign.personnel.ranks.RankSystem;
import mekhq.campaign.personnel.ranks.Ranks;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.universe.Faction;
import mekhq.campaign.universe.Factions;
import mekhq.campaign.universe.PlanetarySystem;
import mekhq.campaign.universe.Systems;

/**
 * End-to-end builder that converts an {@code hbs-export/v1} snapshot into a valid MekHQ {@code .cpnx.gz} campaign,
 * staged {@code userdata/} portraits and custom {@code .mtf} files, and Markdown/JSON translation reports.
 */
public final class CampaignBuilder {
    private static final MMLogger LOGGER = MMLogger.create(CampaignBuilder.class);
    private static final int LANCE_SIZE = 4;
    private static final int DEFAULT_AGE = 30;
    private static final int HBS_XP_PER_MEKHQ_XP = 500;
    private static final int COMMANDER_RANK_INDEX = Rank.RO_MIN + 3; // O4 Captain in SSLDF
    // Matches MekHQ's official "1 - New Players Start Here" & "2 - Veteran Experience" presets
    private static final int[] DEFAULT_SPA_BONUS_BY_EXP = { -10, -10, -2, 0, 1, 2, 3 };

    /**
     * Converts an HBS BattleTech export snapshot to a MekHQ campaign save and accompanying reports.
     *
     * @param options conversion options
     *
     * @return conversion result with artifact paths and verification status
     *
     * @throws IOException if input reading, MekHQ initialization, or output writing fails
     */
    public ConversionResult convert(ConversionOptions options) throws IOException {
        Objects.requireNonNull(options, "options");
        Files.createDirectories(options.outputDir());

        MekHqBootstrap.ensureInitialized(options.mekhqDir());
        MappingTables tables = MappingTables.load(options.mapsDir());

        HbsExportLoader.LoadResult loaded = new HbsExportLoader().load(options.inputFile());
        HbsExport export = loaded.export();

        TranslationReport report = new TranslationReport();
        report.getUnknownRootFields().addAll(loaded.unknownRootFields());
        report.getExporterWarnings().addAll(export.warnings());

        CompanyInfo company = export.company();
        String companyName = TextHelper.nonBlank(
              company.name(), Messages.getString("CampaignBuilder.importedMercenaryCompany"));
        String campaignSlug = slugify(companyName);
        LocalDate startDate = parseDate(company.campaignStartDate(), LocalDate.of(3025, 1, 1));
        LocalDate currentDate = parseDate(company.currentDate(), startDate.plusDays(Math.max(0, company.daysPassed())));

        report.setCompanyName(companyName);
        report.setCampaignSlug(campaignSlug);
        report.setCampaignStartDate(startDate.toString());
        report.setCurrentDate(currentDate.toString());
        report.setFunds(company.funds());
        if (export.source() != null) {
            report.setSourceRuntime(export.source().runtimeKind());
            report.setSourceGameVersion(export.source().gameVersion());
            report.setSimGameMode(export.source().simGameMode());
        }

        Campaign campaign = CampaignFactory.createCampaign();
        if (campaign == null) {
            throw new IOException("CampaignFactory.createCampaign() returned null");
        }

        // Register MekHQ's CampaignEventProcessor for the duration of campaign assembly so
        // ForceHumanResources.activePersonnelCache stays invalidated whenever PersonEvents fire
        // (e.g. during SupportPersonnelGenerator's HR-strain administrator top-up loop), then
        // unregister before reload verification so events from the reloaded campaign never cross-talk.
        CampaignEventProcessor eventProcessor = new CampaignEventProcessor(campaign);
        MekHQ.registerHandler(eventProcessor);

        Path outputUserDataDir = options.outputDir().resolve("userdata");
        List<Path> generatedCustomUnitFiles = new ArrayList<>();
        PlanetarySystem startSystem;
        Path campaignFile = unusedCampaignFile(options.outputDir(), campaignSlug);
        int expectedUnitCount;
        int expectedPersonnelCount;

        try {
            // Enable MekHQ SPAs, Edge, Toughness, Personalities and Vessel Blob Crew, as MekHQ's standard presets do
            configureCampaignOptions(campaign);

            // Configure company identity, dates, faction, rank system, and planetary location
            PlayerForce playerForce = campaign.getPlayerForce();
            campaign.setLocalDate(currentDate);
            campaign.setCampaignStartDate(startDate);
            campaign.getGameOptions().getOption(OptionsConstants.ALLOWED_YEAR).setValue(currentDate.getYear());

            Faction mercFaction = Factions.getInstance().getFaction(Faction.MERCENARY_FACTION_CODE);
            playerForce.setFaction(mercFaction);
            RankSystem defaultRanks = Ranks.getRankSystemFromCode(Ranks.DEFAULT_SYSTEM_CODE);
            if (defaultRanks != null) {
                playerForce.setRankSystem(defaultRanks);
            }

            playerForce.setName(companyName);
            Formation rootFormation = playerForce.getFormations();
            rootFormation.setName(companyName);
            rootFormation.setFormationLevel(FormationLevel.COMPANY);

            SystemMapper systemMapper = new SystemMapper(tables.systems());
            startSystem = systemMapper.resolve(
                  export.location(), currentDate, Systems.getInstance(), report);
            campaign.setStartingSystem(startSystem.getPrimaryPlanet());

            // Funds
            if (company.funds() != 0L) {
                playerForce.addFunds(
                      TransactionType.STARTING_CAPITAL,
                      currentDate,
                      Money.of(company.funds()),
                      Messages.getString("CampaignBuilder.startingFundsImportedFromHbsBattletech"));
            }

            // Faction standings
            FactionMapper factionMapper = new FactionMapper(tables.factions());
            factionMapper.applyStandings(
                  playerForce.getFactionStandings(),
                  mercFaction.getShortName(),
                  export.reputation(),
                  currentDate.getYear(),
                  report);

            // Identify pilots paired to ground vehicles so they receive vehicle gunnery/piloting skills
            Map<String, UnitInfo> unitInfoByGuid = new HashMap<>();
            for (UnitInfo u : export.units()) {
                unitInfoByGuid.put(u.guid(), u);
            }
            Set<String> vehiclePilotGuids = new HashSet<>();
            for (DropPairing pairing : export.lastDropPairing()) {
                if ((pairing.pilotGuid() != null) && (pairing.unitGuid() != null)) {
                    UnitInfo pairedUnit = unitInfoByGuid.get(pairing.unitGuid());
                    if ((pairedUnit != null) && pairedUnit.isVehicle()) {
                        vehiclePilotGuids.add(pairing.pilotGuid());
                    }
                }
            }

            Path exportBaseDir = (options.inputFile().getParent() != null)
                  ? options.inputFile().getParent() : Path.of(".");

            SkillMapper skillMapper = new SkillMapper(tables.skills());
            AbilityMapper abilityMapper = new AbilityMapper(tables.abilities());
            PortraitStager portraitStager = new PortraitStager(
                  exportBaseDir, outputUserDataDir, options.userDir(), campaignSlug);

            // Personnel (pilots + commander + optional deceased)
            Map<String, Person> personByGuid = new LinkedHashMap<>();
            Map<String, PilotInfo> pilotInfoByGuid = new LinkedHashMap<>();
            Person commanderPerson = null;

            for (PilotInfo pilot : export.personnel()) {
                if (pilot.isDeceased() && !options.includeDeceased()) {
                    continue;
                }
                boolean isVehicleCrew = vehiclePilotGuids.contains(pilot.guid())
                      || ((pilot.descriptionId() != null) && vehiclePilotGuids.contains(pilot.descriptionId()))
                      || isVehicleOnlyTraitPilot(pilot);
                Person person = buildPilot(
                      campaign,
                      pilot,
                      isVehicleCrew,
                      startDate,
                      currentDate,
                      factionMapper,
                      skillMapper,
                      abilityMapper,
                      portraitStager,
                      report);
                campaign.importPerson(person);
                personByGuid.put(pilot.guid(), person);
                pilotInfoByGuid.put(pilot.guid(), pilot);
                if (pilot.isCommander()) {
                    commanderPerson = person;
                }
            }

            // Exported HBS support techs & medics (missing company staff are filled via MekHQ's generator below)
            addExportedTechPersonnel(campaign, export.techs(), startDate, currentDate, skillMapper, report);

            // Units (Meks, Vehicles, and DropShip)
            UnitResolver unitResolver = new UnitResolver(tables.units());
            CustomMtfBuilder customMtfBuilder = new CustomMtfBuilder(tables.equipment());
            DamageApplier damageApplier = new DamageApplier(customMtfBuilder);

            Map<String, Unit> unitByGuid = new LinkedHashMap<>();
            int activeMekCount = 0;
            int activeVehicleCount = 0;
            int activeBaCount = 0;

            for (UnitInfo unitInfo : export.units()) {
                Unit created = buildCombatUnit(
                      campaign,
                      unitInfo,
                      unitResolver,
                      customMtfBuilder,
                      damageApplier,
                      outputUserDataDir,
                      options.userDir(),
                      currentDate.getYear(),
                      generatedCustomUnitFiles,
                      report);
                if (created != null) {
                    unitByGuid.put(unitInfo.guid(), created);
                    Entity e = created.getEntity();
                    if (created.isBattleArmor()) {
                        activeBaCount++;
                    } else if (e instanceof Tank) {
                        activeVehicleCount++;
                    } else if (e instanceof Mek) {
                        activeMekCount++;
                    }
                }
            }

            int activePilotCount = (int) pilotInfoByGuid.values().stream()
                  .filter(p -> !p.isDeceased()).count();

            // DropShip handling (canonical Leopard/Union or generated construction-legal Argo BLK + retail ship art)
            Unit dropShipUnit = handleShip(
                  campaign,
                  export.ship(),
                  unitResolver,
                  exportBaseDir,
                  activeMekCount,
                  activeVehicleCount,
                  activeBaCount,
                  activePilotCount,
                  outputUserDataDir,
                  options.userDir(),
                  generatedCustomUnitFiles,
                  report);

            // Reconstruct lance formations and assign paired pilots
            buildFormationsAndAssignments(
                  campaign,
                  export,
                  unitByGuid,
                  personByGuid,
                  pilotInfoByGuid,
                  dropShipUnit,
                  commanderPerson,
                  report);

            // Fill in missing ship/vehicle crew and company support staff via MekHQ's built-in generators
            if (options.fillSupportStaff()) {
                SupportStaffFiller.fillBlanks(campaign, report);
            } else {
                report.setGeneratedSupport(new TranslationReport.GeneratedSupportSummary(
                      false, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, List.of()));
            }

            // Preserve non-MekHQ campaign context (Argo upgrades, source runtime, mods) in root formation description
            rootFormation.setDescription(buildCampaignNotes(export, report));

            writeCampaignGzipXml(campaign, campaignFile);
            report.setOutputCampaignFile(campaignFile.toString());

            expectedUnitCount = campaign.getUnits().size();
            expectedPersonnelCount = campaign.getPlayerForce().getHumanResources().getPersonnel().size();
        } finally {
            MekHQ.unregisterHandler(eventProcessor);
        }

        // Verification via headless CampaignFactory reload
        boolean verifiedOk = true;
        if (options.verify()) {
            String previousUserDir = null;
            boolean updatedUserDir = !generatedCustomUnitFiles.isEmpty();
            if (updatedUserDir) {
                previousUserDir = MekHqBootstrap.refreshCustomUnits(outputUserDataDir);
            }
            try {
                TranslationReport.VerificationSummary summary = CampaignVerifier.verify(
                      campaignFile,
                      companyName,
                      currentDate,
                      startSystem.getId(),
                      company.funds(),
                      expectedUnitCount,
                      expectedPersonnelCount);
                report.setVerification(summary);
                verifiedOk = summary.passed();
            } finally {
                if (updatedUserDir) {
                    MekHqBootstrap.restoreUserDir(previousUserDir);
                }
            }
        } else {
            report.setVerification(new TranslationReport.VerificationSummary(
                  false, true, "RESULT=UNVERIFIED", 0, 0, null, null, null));
        }

        Path reportJsonFile = options.outputDir().resolve("translation-report.json");
        Path reportMarkdownFile = options.outputDir().resolve("translation-report.md");
        report.writeJson(reportJsonFile);
        report.writeMarkdown(reportMarkdownFile);

        LOGGER.info("Finished converting '{}' -> {} (verifiedOk={})", companyName, campaignFile, verifiedOk);
        return new ConversionResult(campaignFile, reportMarkdownFile, reportJsonFile, report, verifiedOk);
    }

    private Person buildPilot(
          Campaign campaign,
          PilotInfo pilot,
          boolean isVehicleCrew,
          LocalDate startDate,
          LocalDate currentDate,
          FactionMapper factionMapper,
          SkillMapper skillMapper,
          AbilityMapper abilityMapper,
          PortraitStager portraitStager,
          TranslationReport report) {
        String givenName = TextHelper.nonBlank(pilot.firstName(), pilot.callsign());
        String surname = (pilot.lastName() == null) ? "" : pilot.lastName().trim();
        Faction origin = factionMapper.resolveOriginFaction(pilot.factionId());

        Person person = new Person(givenName, surname, campaign, origin.getShortName());
        person.setOriginFaction(origin);
        person.setCallsign(TextHelper.nonBlank(pilot.callsign(), givenName));
        person.setGender(parseGender(pilot.gender()));

        PersonnelRole role = isVehicleCrew ? PersonnelRole.VEHICLE_CREW_GROUND : PersonnelRole.MEKWARRIOR;
        person.setPrimaryRoleDirect(role);

        boolean isPlausibleAge = (pilot.age() != null) && (pilot.age() >= 16) && (pilot.age() <= 90);
        int age = isPlausibleAge ? pilot.age() : DEFAULT_AGE;
        person.setDateOfBirth(currentDate.minusYears(age));

        int hireDay = (pilot.dateOfHireDay() != null) ? Math.max(0, pilot.dateOfHireDay()) : 0;
        LocalDate hireDate = startDate.plusDays(hireDay);
        if (hireDate.isAfter(currentDate)) {
            hireDate = currentDate;
        }
        person.setRecruitment(hireDate);
        person.setJoinedCampaign(hireDate);

        if (pilot.experienceUnspent() > 0) {
            int mekhqXp = Math.max(1, pilot.experienceUnspent() / HBS_XP_PER_MEKHQ_XP);
            person.setXPDirect(mekhqXp);
        }

        if (pilot.injuries() > 0) {
            person.setHits(Math.clamp(pilot.injuries(), 0, 5));
        }

        if (pilot.isCommander()) {
            person.setCommander(true);
            person.setFounder(true);
            person.setRank(COMMANDER_RANK_INDEX);
        }

        if (pilot.isDeceased()) {
            person.setStatus(PersonnelStatus.KIA);
            person.setDateOfDeath(currentDate);
        }

        person.setBiography(buildPilotBiography(pilot));

        skillMapper.applyPilotSkills(person, pilot, isVehicleCrew, report);
        PersonalityMapper.applyPersonality(person, pilot, report);
        int mappedSpas = abilityMapper.applyAbilities(person, pilot, report);
        if ((mappedSpas == 0) && !pilot.isDeceased()) {
            abilityMapper.applyMekHqFallbackSpas(campaign, person, pilot, report);
        }
        portraitStager.stagePortrait(person, pilot, report);

        addKills(campaign, person, pilot.meksKilled(),
              Messages.getString("CampaignBuilder.battleMek"), Entity.ETYPE_MEK);
        addKills(campaign, person, pilot.othersKilled(),
              Messages.getString("CampaignBuilder.vehicleOrTurret"), Entity.ETYPE_TANK);

        return person;
    }

    /**
     * Adds one kill record per HBS kill, because MekHQ counts a pilot's kills by counting records.
     */
    private static void addKills(Campaign campaign, Person person, int count, String killed, long unitType) {
        for (int i = 0; i < count; i++) {
            campaign.addKill(new Kill(
                  person.getId(),
                  Messages.getString("CampaignBuilder.killedUnit", killed),
                  person.getCallsign(),
                  campaign.getLocalDate(),
                  null,
                  0,
                  0,
                  unitType));
        }
    }

    private void addExportedTechPersonnel(
          Campaign campaign,
          TechRoster techs,
          LocalDate startDate,
          LocalDate currentDate,
          SkillMapper skillMapper,
          TranslationReport report) {
        String mercCode = campaign.getPlayerForce().getFaction().getShortName();

        for (TechRoster.TechEntry tech : techs.mekTechs()) {
            Person p = createSupportPerson(campaign, tech.name(), tech.details(), mercCode,
                  PersonnelRole.MEK_TECH, startDate, currentDate);
            int level = skillMapper.applyMekTechSkill(p, tech.skill());
            campaign.importPerson(p);
            report.addTech(new TranslationReport.TechDecision(
                  tech.name(),
                  PersonnelRole.MEK_TECH.name(),
                  Messages.getString("CampaignBuilder.techSkill", level, tech.skill()),
                  tech.details() == null ? "" : tech.details()));
        }

        for (TechRoster.TechEntry med : techs.medTechs()) {
            boolean isDoctor = med.skill() >= 4;
            PersonnelRole role = isDoctor ? PersonnelRole.DOCTOR : PersonnelRole.MEDIC;
            Person p = createSupportPerson(campaign, med.name(), med.details(), mercCode,
                  role, startDate, currentDate);
            int level = skillMapper.applyMedTechSkill(p, med.skill(), isDoctor);
            campaign.importPerson(p);
            String skillSummary = isDoctor
                  ? Messages.getString("CampaignBuilder.surgeryAnyMedtechAny", level, level) : "MedTech/Any=" + level;
            report.addTech(new TranslationReport.TechDecision(
                  med.name(),
                  role.name(),
                  Messages.getString("CampaignBuilder.medicalSkills", skillSummary, med.skill()),
                  med.details() == null ? "" : med.details()));
        }
    }

    private static Person createSupportPerson(
          Campaign campaign,
          String fullName,
          @Nullable String details,
          String factionCode,
          PersonnelRole role,
          LocalDate startDate,
          LocalDate currentDate) {
        String trimmed = TextHelper.nonBlank(fullName, Messages.getString("CampaignBuilder.supportCrew"));
        int space = trimmed.indexOf(' ');
        String given = (space > 0) ? trimmed.substring(0, space) : trimmed;
        String surname = (space > 0) ? trimmed.substring(space + 1).trim() : "";
        Person person = new Person(given, surname, campaign, factionCode);
        person.setPrimaryRoleDirect(role);
        person.setDateOfBirth(currentDate.minusYears(34));
        person.setRecruitment(startDate);
        person.setJoinedCampaign(startDate);
        if ((details != null) && !details.isBlank()) {
            person.setBiography(details);
        }
        return person;
    }

    private @Nullable Unit buildCombatUnit(
          Campaign campaign,
          UnitInfo unitInfo,
          UnitResolver unitResolver,
          CustomMtfBuilder customMtfBuilder,
          DamageApplier damageApplier,
          Path outputUserDataDir,
          @Nullable Path externalUserDir,
          int campaignYear,
          List<Path> generatedCustomMtfs,
          TranslationReport report) {
        MekSummary stockSummary = unitResolver.resolveSummary(unitInfo);
        Entity stockEntity = null;
        if (stockSummary != null) {
            try {
                stockEntity = unitResolver.loadEntity(stockSummary);
            } catch (EntityLoadingException ex) {
                LOGGER.warn("Failed to instantiate stock entity '{}' for {}: {}",
                      stockSummary.getName(), unitInfo.displayLabel(), ex.getMessage());
            }
        }

        boolean wantsCustomMtf = unitInfo.isMek()
              && ("modified".equalsIgnoreCase(unitInfo.stockDiffStatus()) || (stockEntity == null));

        Entity chosenEntity = null;
        String resolutionMode;
        String customMtfFileName = null;
        List<String> unitNotes = new ArrayList<>();

        if (wantsCustomMtf) {
            Mek stockMek = (stockEntity instanceof Mek m) ? m : null;
            CustomMtfBuilder.BuildResult buildResult = customMtfBuilder.buildAndValidate(
                  unitInfo, stockMek, outputUserDataDir, externalUserDir, campaignYear);
            unitNotes.addAll(buildResult.notes());
            for (String warning : buildResult.warnings()) {
                unitNotes.add(warning);
                report.addWarning(unitInfo.displayLabel() + ": " + warning);
            }

            if (buildResult.success() && (buildResult.mek() != null)) {
                chosenEntity = buildResult.mek();
                resolutionMode = "custom_mtf";
                customMtfFileName = buildResult.fileName();
                if (buildResult.mtfFile() != null) {
                    generatedCustomMtfs.add(buildResult.mtfFile());
                }
            } else if (stockEntity != null) {
                chosenEntity = stockEntity;
                resolutionMode = "fallback_stock";
                String reason = Messages.getString("CampaignBuilder.customMtfFailedFellBackTo",
                      buildResult.errorMessage(), stockSummary.getName());
                unitNotes.add(reason);
                report.addWarning(unitInfo.displayLabel() + ": " + reason);
            } else {
                String msg = Messages.getString("CampaignBuilder.couldNotResolveOrBuildCustom",
                      unitInfo.displayLabel(), buildResult.errorMessage());
                report.addWarning(msg);
                report.addUnit(new TranslationReport.UnitDecision(
                      unitInfo.guid(),
                      unitInfo.displayLabel(),
                      unitInfo.unitKind(),
                      "unmapped",
                      null,
                      null,
                      "",
                      msg));
                return null;
            }
        } else if (stockEntity != null) {
            chosenEntity = stockEntity;
            resolutionMode = "stock";
        } else {
            String msg = Messages.getString("CampaignBuilder.noMatchingMegamekUnitFoundFor",
                  unitInfo.displayLabel(), unitInfo.defId(), unitInfo.chassisId());
            report.addWarning(msg);
            report.addUnit(new TranslationReport.UnitDecision(
                  unitInfo.guid(),
                  unitInfo.displayLabel(),
                  unitInfo.unitKind(),
                  "unmapped",
                  null,
                  null,
                  "",
                  msg));
            return null;
        }

        if ("readying".equalsIgnoreCase(unitInfo.readyState())) {
            unitNotes.add(Messages.getString("CampaignBuilder.wasReadyingInHbsBay"));
        }

        String damageNotes = damageApplier.applyDamage(chosenEntity, unitInfo);
        Unit mekhqUnit = campaign.addNewUnit(chosenEntity, false, 0);
        if (mekhqUnit == null) {
            String msg = Messages.getString("CampaignBuilder.campaignAddnewunitReturnedNullFor",
                  chosenEntity.getShortNameRaw());
            report.addWarning(msg);
            return null;
        }

        report.addUnit(new TranslationReport.UnitDecision(
              unitInfo.guid(),
              unitInfo.displayLabel(),
              unitInfo.unitKind(),
              resolutionMode,
              chosenEntity.getShortNameRaw(),
              customMtfFileName,
              damageNotes,
              String.join("; ", unitNotes)));
        return mekhqUnit;
    }

    private static void configureCampaignOptions(Campaign campaign) {
        CampaignOptions opts = campaign.getCampaignOptions();
        opts.set(CampaignOption.USE_ABILITIES, true);
        opts.set(CampaignOption.USE_TOUGHNESS, true);
        opts.set(CampaignOption.USE_EDGE, true);
        opts.set(CampaignOption.USE_RANDOM_PERSONALITIES, true);
        opts.set(CampaignOption.USE_BLOB_VESSEL_PILOT, true);
        opts.set(CampaignOption.USE_BLOB_VESSEL_GUNNER, true);
        opts.set(CampaignOption.USE_BLOB_VESSEL_CREW, true);
        for (int expLevel = 0; expLevel < DEFAULT_SPA_BONUS_BY_EXP.length; expLevel++) {
            campaign.getRandomSkillPreferences().setSpecialAbilityBonus(expLevel, DEFAULT_SPA_BONUS_BY_EXP[expLevel]);
        }
    }

    private @Nullable Unit handleShip(
          Campaign campaign,
          ShipInfo ship,
          UnitResolver unitResolver,
          Path exportBaseDir,
          int activeMekCount,
          int activeVehicleCount,
          int activeBaCount,
          int activePilotCount,
          Path outputUserDataDir,
          @Nullable Path externalUserDir,
          List<Path> generatedCustomUnitFiles,
          TranslationReport report) {
        if (((ship.curDropship() == null) || ship.curDropship().isBlank())
              && ((ship.curDropshipName() == null) || ship.curDropshipName().isBlank())) {
            report.setShip(new TranslationReport.ShipDecision(
                  null, null, "none", null, null, ship.purchasedUpgrades(),
                  Messages.getString("CampaignBuilder.noDropshipSpecifiedInExport")));
            return null;
        }

        MekSummary dropShipSummary = unitResolver.resolveDropShip(ship.curDropship(), ship.curDropshipName());
        if (dropShipSummary != null) {
            try {
                Entity entity = unitResolver.loadEntity(dropShipSummary);
                Unit unit = campaign.addNewUnit(entity, false, 0);
                String note = ship.purchasedUpgrades().isEmpty()
                      ? Messages.getString("CampaignBuilder.importedAsMegamekDropshipUnit")
                      : Messages.getString("CampaignBuilder.importedAsMegamekDropshipUnitHbs");
                report.setShip(new TranslationReport.ShipDecision(
                      ship.curDropship(),
                      ship.curDropshipName(),
                      "dropship_unit",
                      dropShipSummary.getName(),
                      null,
                      ship.purchasedUpgrades(),
                      note));
                report.addUnit(new TranslationReport.UnitDecision(
                      "ship-" + slugify(TextHelper.nonBlank(ship.curDropship(), "dropship")),
                      TextHelper.nonBlank(ship.curDropshipName(), TextHelper.nonBlank(ship.curDropship(), "DropShip")),
                      "dropship",
                      "dropship",
                      dropShipSummary.getName(),
                      null,
                      "",
                      note));
                return unit;
            } catch (EntityLoadingException ex) {
                String warn = Messages.getString("CampaignBuilder.failedToLoadDropship",
                      dropShipSummary.getName(), ex.getMessage());
                LOGGER.warn(warn, ex);
                report.addWarning(warn);
            }
        }

        if (ArgoDropshipBuilder.isArgo(ship)) {
            ArgoDropshipBuilder.BuildResult argoResult = ArgoDropshipBuilder.buildAndValidate(
                  ship,
                  activeMekCount,
                  activeVehicleCount,
                  activeBaCount,
                  activePilotCount,
                  outputUserDataDir,
                  externalUserDir);
            if (argoResult.success() && (argoResult.dropship() != null)) {
                Unit unit = campaign.addNewUnit(argoResult.dropship(), false, 0);
                if (argoResult.blkFile() != null) {
                    generatedCustomUnitFiles.add(argoResult.blkFile());
                }
                ArgoArtStager.ArtStageResult artResult = ArgoArtStager.stageArgoArt(
                      ship, exportBaseDir, outputUserDataDir, externalUserDir);
                List<String> combinedNotes = new ArrayList<>(argoResult.notes());
                combinedNotes.addAll(artResult.notes());
                String unitName = argoResult.dropship().getShortNameRaw();
                String note = String.join("; ", combinedNotes);
                report.setShip(new TranslationReport.ShipDecision(
                      ship.curDropship(),
                      ship.curDropshipName(),
                      "custom_argo_blk",
                      unitName,
                      argoResult.fileName(),
                      ship.purchasedUpgrades(),
                      note));
                report.addUnit(new TranslationReport.UnitDecision(
                      "ship-argo",
                      TextHelper.nonBlank(ship.curDropshipName(), "Argo"),
                      "dropship",
                      "custom_blk",
                      unitName,
                      argoResult.fileName(),
                      "",
                      note));
                return unit;
            }
            String warn = Messages.getString("CampaignBuilder.failedToGenerateCustomArgoBlk",
                  argoResult.errorMessage());
            LOGGER.warn(warn);
            report.addWarning(warn);
        }

        String note = Messages.getString("CampaignBuilder.shipHasNoCanonicalMegamekUnit",
              TextHelper.nonBlank(ship.curDropship(), ship.curDropshipName()));
        report.setShip(new TranslationReport.ShipDecision(
              ship.curDropship(),
              ship.curDropshipName(),
              "notes_only",
              null,
              null,
              ship.purchasedUpgrades(),
              note));
        return null;
    }

    private void buildFormationsAndAssignments(
          Campaign campaign,
          HbsExport export,
          Map<String, Unit> unitByGuid,
          Map<String, Person> personByGuid,
          Map<String, PilotInfo> pilotInfoByGuid,
          @Nullable Unit dropShipUnit,
          @Nullable Person commanderPerson,
          TranslationReport report) {
        PlayerForce playerForce = campaign.getPlayerForce();
        Formation root = playerForce.getFormations();

        List<DropPairing> sortedPairings = new ArrayList<>(export.lastDropPairing());
        sortedPairings.sort(Comparator.comparingInt(DropPairing::slotIndex));

        List<DropPairing> validPairings = new ArrayList<>();
        Set<String> assignedUnitGuids = new HashSet<>();
        Set<String> assignedPilotGuids = new HashSet<>();

        for (DropPairing pairing : sortedPairings) {
            if ((pairing.unitGuid() != null) && unitByGuid.containsKey(pairing.unitGuid())
                  && assignedUnitGuids.add(pairing.unitGuid())) {
                validPairings.add(pairing);
            }
        }

        Map<String, String> pilotAliasToGuid = new HashMap<>();
        for (PilotInfo pilotInfo : pilotInfoByGuid.values()) {
            pilotAliasToGuid.put(pilotInfo.guid(), pilotInfo.guid());
            if ((pilotInfo.descriptionId() != null) && !pilotInfo.descriptionId().isBlank()) {
                pilotAliasToGuid.putIfAbsent(pilotInfo.descriptionId(), pilotInfo.guid());
            }
        }

        int lanceNumber = 1;
        for (int i = 0; i < validPairings.size(); i += LANCE_SIZE) {
            List<DropPairing> chunk = validPairings.subList(i, Math.min(validPairings.size(), i + LANCE_SIZE));
            String lanceName = (lanceNumber == 1)
                  ? Messages.getString("CampaignBuilder.commandLance")
                  : Messages.getString("CampaignBuilder.battleLance", lanceNumber);
            Formation lance = new Formation(lanceName);
            lance.setFormationLevel(FormationLevel.LANCE);
            playerForce.addFormation(lance, root, campaign);

            List<String> assignmentSummary = new ArrayList<>();
            for (DropPairing pairing : chunk) {
                Unit unit = unitByGuid.get(pairing.unitGuid());
                playerForce.addUnitToFormation(unit, lance, campaign);

                String pilotLabel = "uncrewed";
                String resolvedPilotGuid = (pairing.pilotGuid() != null)
                      ? pilotAliasToGuid.get(pairing.pilotGuid()) : null;
                if ((resolvedPilotGuid != null)
                      && personByGuid.containsKey(resolvedPilotGuid)
                      && assignedPilotGuids.add(resolvedPilotGuid)) {
                    Person pilot = personByGuid.get(resolvedPilotGuid);
                    assignCrewToUnit(unit, pilot);
                    pilotLabel = pilot.getCallsign();
                }
                assignmentSummary.add(unit.getName() + " [" + pilotLabel + "]");
            }

            lance.updateCommander(campaign);
            report.addFormation(new TranslationReport.FormationDecision(lanceName, assignmentSummary));
            lanceNumber++;
        }

        // Reserve lance for active combat units not in lastDropPairing
        List<Unit> reserveUnits = new ArrayList<>();
        for (Map.Entry<String, Unit> entry : unitByGuid.entrySet()) {
            if (!assignedUnitGuids.contains(entry.getKey())) {
                reserveUnits.add(entry.getValue());
            }
        }
        if (!reserveUnits.isEmpty()) {
            Formation reserve = new Formation(Messages.getString("CampaignBuilder.reserveLance"));
            reserve.setFormationLevel(FormationLevel.LANCE);
            playerForce.addFormation(reserve, root, campaign);
            List<String> reserveAssignments = new ArrayList<>();
            for (Unit unit : reserveUnits) {
                playerForce.addUnitToFormation(unit, reserve, campaign);
                reserveAssignments.add(Messages.getString("CampaignBuilder.uncrewed", unit.getName()));
            }
            reserve.updateCommander(campaign);
            report.addFormation(new TranslationReport.FormationDecision(
                  Messages.getString("CampaignBuilder.reserveLance"), reserveAssignments));
        }

        // Dedicated transport formation for DropShip
        if (dropShipUnit != null) {
            Formation transport = new Formation(Messages.getString("CampaignBuilder.transportWing"));
            transport.setFormationLevel(FormationLevel.TEAM);
            playerForce.addFormation(transport, root, campaign);
            playerForce.addUnitToFormation(dropShipUnit, transport, campaign);
            report.addFormation(new TranslationReport.FormationDecision(
                  Messages.getString("CampaignBuilder.transportWing"), List.of(dropShipUnit.getName())));
        }

        // Record unpaired living pilots
        for (Map.Entry<String, Person> entry : personByGuid.entrySet()) {
            PilotInfo info = pilotInfoByGuid.get(entry.getKey());
            if ((info != null) && !info.isDeceased() && !assignedPilotGuids.contains(entry.getKey())) {
                report.addUnpairedPilot(entry.getValue().getCallsign());
            }
        }

        if (commanderPerson != null) {
            root.setOverrideFormationCommanderID(commanderPerson.getId());
        }
        root.updateCommander(campaign);
    }

    private static void assignCrewToUnit(Unit unit, Person pilot) {
        unit.addPilotOrSoldier(pilot);
        if ((unit.getEntity() instanceof Tank) && !unit.getGunners().contains(pilot)) {
            unit.addGunner(pilot);
        }
        unit.resetPilotAndEntity();
    }

    /**
     * Picks a save name that is not taken, so converting a company again never replaces a campaign the player may have
     * played since.
     */
    private static Path unusedCampaignFile(Path outputDir, String campaignSlug) {
        Path candidate = outputDir.resolve(campaignSlug + ".cpnx.gz");
        for (int copy = 2; Files.exists(candidate); copy++) {
            candidate = outputDir.resolve(campaignSlug + "-" + copy + ".cpnx.gz");
        }
        return candidate;
    }

    /**
     * Writes the campaign without embedding the custom units, which are staged as files in {@code userdata/}. MekHQ
     * reads that choice from the player's stored preferences, so their own values are put back afterwards.
     */
    private static void writeCampaignGzipXml(Campaign campaign, Path outputFile) throws IOException {
        MHQOptions mekhqOptions = MekHQ.getMHQOptions();
        boolean writeCustoms = mekhqOptions.getWriteCustomsToXML();
        boolean writeAllUnits = mekhqOptions.getWriteAllUnitsToXML();
        try (PrintWriter writer = new PrintWriter(new OutputStreamWriter(
              new GZIPOutputStream(new BufferedOutputStream(Files.newOutputStream(outputFile))),
              StandardCharsets.UTF_8))) {
            mekhqOptions.setWriteCustomsToXML(false);
            mekhqOptions.setWriteAllUnitsToXML(false);
            campaign.writeToXML(writer, false);
            writer.close();
            if (writer.checkError()) {
                throw new IOException("Could not write the whole campaign file: " + outputFile);
            }
        } finally {
            mekhqOptions.setWriteCustomsToXML(writeCustoms);
            mekhqOptions.setWriteAllUnitsToXML(writeAllUnits);
        }
    }

    private static String buildPilotBiography(PilotInfo pilot) {
        StringBuilder sb = new StringBuilder();
        if ((pilot.biography() != null) && !pilot.biography().isBlank()) {
            sb.append(pilot.biography().trim());
        }
        if ((pilot.meksKilled() > 0) || (pilot.othersKilled() > 0)) {
            if (!sb.isEmpty()) {
                sb.append("\n\n");
            }
            sb.append(Messages.getString("CampaignBuilder.hbsCombatRecordBattlemekKillsOther",
                  pilot.meksKilled(), pilot.othersKilled()));
        }
        if (!pilot.pilotTags().isEmpty()) {
            if (!sb.isEmpty()) {
                sb.append('\n');
            }
            sb.append(Messages.getString("CampaignBuilder.hbsTags", String.join(", ", pilot.pilotTags())));
        }
        return sb.toString();
    }

    private static String buildCampaignNotes(HbsExport export, TranslationReport report) {
        StringBuilder sb = new StringBuilder();
        sb.append(Messages.getString("CampaignBuilder.importedFromHbsBattletechViaMegabrained"));
        if (export.source() != null) {
            sb.append(Messages.getString("CampaignBuilder.source",
                  TextHelper.nonBlank(export.source().runtimeKind(), "unknown"),
                  TextHelper.nonBlank(export.source().gameVersion(), "unknown"),
                  TextHelper.nonBlank(export.source().simGameMode(), "unknown")));
            if (!export.source().mods().isEmpty()) {
                List<String> modNames = export.source().mods().stream()
                      .map(SourceInfo.ModEntry::name)
                      .toList();
                sb.append(Messages.getString("CampaignBuilder.activeMods", String.join(", ", modNames)));
            }
        }
        ShipInfo ship = export.ship();
        if (ship != null) {
            sb.append(Messages.getString("CampaignBuilder.ship",
                  TextHelper.nonBlank(ship.curDropshipName(), TextHelper.nonBlank(ship.curDropship(), "None")),
                  TextHelper.nonBlank(ship.curDropship(), "unknown")));
            if (!ship.purchasedUpgrades().isEmpty()) {
                sb.append(Messages.getString("CampaignBuilder.shipUpgrades",
                      String.join(", ", ship.purchasedUpgrades())));
            }
        }
        if (!report.getConverterWarnings().isEmpty()) {
            sb.append(Messages.getString("CampaignBuilder.conversionWarnings",
                  report.getConverterWarnings().size()));
        }
        return sb.toString().trim();
    }

    private static Gender parseGender(@Nullable String gender) {
        if (gender == null) {
            return Gender.MALE;
        }
        return switch (gender.trim().toLowerCase(Locale.ROOT)) {
            case "female", "f" -> Gender.FEMALE;
            case "nonbinary", "non-binary", "other", "nb" -> Gender.OTHER_FEMALE;
            default -> Gender.MALE;
        };
    }

    private static LocalDate parseDate(@Nullable String raw, LocalDate fallback) {
        if ((raw == null) || raw.isBlank()) {
            return fallback;
        }
        try {
            String trimmed = raw.trim();
            int tIdx = trimmed.indexOf('T');
            if (tIdx > 0) {
                trimmed = trimmed.substring(0, tIdx);
            }
            return LocalDate.parse(trimmed);
        } catch (DateTimeParseException ex) {
            LOGGER.warn("Unable to parse date '{}'; using fallback {}", raw, fallback);
            return fallback;
        }
    }

    /**
     * Produces a filesystem-safe lowercase slug for filenames and portrait directories.
     *
     * @param raw company or campaign display name
     *
     * @return sanitized slug
     */
    public static String slugify(@Nullable String raw) {
        if ((raw == null) || raw.isBlank()) {
            return "hbs-campaign";
        }
        String slug = raw.toLowerCase(Locale.ROOT)
              .replaceAll("[^a-z0-9]+", "-")
              .replaceAll("^-+|-+$", "");
        return slug.isBlank() ? "hbs-campaign" : slug;
    }

    private static boolean isVehicleOnlyTraitPilot(PilotInfo pilot) {
        boolean hasTankTrait = pilot.abilityDefNames().contains("TraitDefIAmTank");
        // CHECKSTYLE IGNORE ForbiddenWords FOR 1 LINES
        boolean hasMekTrait = pilot.abilityDefNames().contains("TraitDefIAmMech");
        return hasTankTrait && !hasMekTrait;
    }
}
