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
package io.github.megabrained.converter.report;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import io.github.megabrained.converter.Messages;
import io.github.megabrained.converter.TextHelper;
import jakarta.annotation.Nullable;

/**
 * Structured translation report summarizing every conversion decision, fallback, unmapped item, and headless
 * verification outcome.
 */
public final class TranslationReport {
    private String companyName = "";
    private String campaignSlug = "";
    private @Nullable String sourceRuntime;
    private @Nullable String sourceGameVersion;
    private @Nullable String simGameMode;
    private String campaignStartDate = "";
    private String currentDate = "";
    private long funds;
    private @Nullable String outputCampaignFile;
    private @Nullable SystemDecision system;
    private @Nullable ShipDecision ship;
    private @Nullable GeneratedSupportSummary generatedSupport;
    private @Nullable VerificationSummary verification;
    private int skippedNeutralUnmappedFactions;

    private final List<SkillDecision> skills = new ArrayList<>();
    private final List<PersonalityDecision> personalities = new ArrayList<>();
    private final List<AbilityDecision> abilities = new ArrayList<>();
    private final Map<String, SkippedPassiveAccumulator> skippedPassiveMap = new LinkedHashMap<>();
    private final List<TechDecision> techs = new ArrayList<>();
    private final List<FactionDecision> factions = new ArrayList<>();
    private final List<UnitDecision> units = new ArrayList<>();
    private final List<FormationDecision> formations = new ArrayList<>();
    private final List<String> unpairedPilots = new ArrayList<>();
    private final List<PortraitDecision> portraits = new ArrayList<>();
    private final List<String> unknownRootFields = new ArrayList<>();
    private final List<String> exporterWarnings = new ArrayList<>();
    private final List<String> converterWarnings = new ArrayList<>();

    public String getCompanyName() {
        return companyName;
    }

    public void setCompanyName(String companyName) {
        this.companyName = companyName;
    }

    public String getCampaignSlug() {
        return campaignSlug;
    }

    public void setCampaignSlug(String campaignSlug) {
        this.campaignSlug = campaignSlug;
    }

    public @Nullable String getSourceRuntime() {
        return sourceRuntime;
    }

    public void setSourceRuntime(@Nullable String sourceRuntime) {
        this.sourceRuntime = sourceRuntime;
    }

    public @Nullable String getSourceGameVersion() {
        return sourceGameVersion;
    }

    public void setSourceGameVersion(@Nullable String sourceGameVersion) {
        this.sourceGameVersion = sourceGameVersion;
    }

    public @Nullable String getSimGameMode() {
        return simGameMode;
    }

    public void setSimGameMode(@Nullable String simGameMode) {
        this.simGameMode = simGameMode;
    }

    public String getCampaignStartDate() {
        return campaignStartDate;
    }

    public void setCampaignStartDate(String campaignStartDate) {
        this.campaignStartDate = campaignStartDate;
    }

    public String getCurrentDate() {
        return currentDate;
    }

    public void setCurrentDate(String currentDate) {
        this.currentDate = currentDate;
    }

    public long getFunds() {
        return funds;
    }

    public void setFunds(long funds) {
        this.funds = funds;
    }

    public @Nullable String getOutputCampaignFile() {
        return outputCampaignFile;
    }

    public void setOutputCampaignFile(@Nullable String outputCampaignFile) {
        this.outputCampaignFile = outputCampaignFile;
    }

    public @Nullable SystemDecision getSystem() {
        return system;
    }

    public void setSystem(@Nullable SystemDecision system) {
        this.system = system;
    }

    public @Nullable ShipDecision getShip() {
        return ship;
    }

    public void setShip(@Nullable ShipDecision ship) {
        this.ship = ship;
    }

    public @Nullable GeneratedSupportSummary getGeneratedSupport() {
        return generatedSupport;
    }

    public void setGeneratedSupport(@Nullable GeneratedSupportSummary generatedSupport) {
        this.generatedSupport = generatedSupport;
    }

    public @Nullable VerificationSummary getVerification() {
        return verification;
    }

    public void setVerification(@Nullable VerificationSummary verification) {
        this.verification = verification;
    }

    public int getSkippedNeutralUnmappedFactions() {
        return skippedNeutralUnmappedFactions;
    }

    /**
     * Counts a faction left out because MekHQ has no match and its reputation is neutral.
     */
    public void incrementSkippedNeutralUnmappedFactions() {
        skippedNeutralUnmappedFactions++;
    }

    public List<SkillDecision> getSkills() {
        return skills;
    }

    public List<PersonalityDecision> getPersonalities() {
        return personalities;
    }

    public List<AbilityDecision> getAbilities() {
        return abilities;
    }

    public List<SkippedPassiveTrait> getSkippedPassiveTraits() {
        List<SkippedPassiveTrait> result = new ArrayList<>(skippedPassiveMap.size());
        for (SkippedPassiveAccumulator acc : skippedPassiveMap.values()) {
            result.add(new SkippedPassiveTrait(acc.hbsId, acc.pilots.size(), acc.rationale));
        }
        return result;
    }

    public List<TechDecision> getTechs() {
        return techs;
    }

    public List<FactionDecision> getFactions() {
        return factions;
    }

    public List<UnitDecision> getUnits() {
        return units;
    }

    public List<FormationDecision> getFormations() {
        return formations;
    }

    public List<String> getUnpairedPilots() {
        return unpairedPilots;
    }

    public List<PortraitDecision> getPortraits() {
        return portraits;
    }

    public List<String> getUnknownRootFields() {
        return unknownRootFields;
    }

    public List<String> getExporterWarnings() {
        return exporterWarnings;
    }

    public List<String> getConverterWarnings() {
        return converterWarnings;
    }

    /**
     * Adds how one pilot's skills and attributes were converted.
     *
     * @param decision decision to list
     */
    public void addSkill(SkillDecision decision) {
        skills.add(decision);
    }

    /**
     * Adds the personality one pilot was given.
     *
     * @param decision decision to list
     */
    public void addPersonality(PersonalityDecision decision) {
        personalities.add(decision);
    }

    /**
     * Adds the outcome for one HBS ability or trait.
     *
     * @param decision decision to list
     */
    public void addAbility(AbilityDecision decision) {
        abilities.add(decision);
    }

    /**
     * Records an occurrence of a stat-scaling or universal passive trait skipped during ability translation so it is
     * reported once with a pilot count rather than once per pilot.
     *
     * @param hbsId     HBS trait or helper ability ID
     * @param callsign  pilot callsign
     * @param rationale explanation for skipping
     */
    public void recordSkippedPassiveTrait(String hbsId, String callsign, String rationale) {
        SkippedPassiveAccumulator acc = skippedPassiveMap.computeIfAbsent(
              hbsId, key -> new SkippedPassiveAccumulator(key, rationale));
        acc.pilots.add(callsign);
    }

    /**
     * Adds one imported technician or doctor.
     *
     * @param decision decision to list
     */
    public void addTech(TechDecision decision) {
        techs.add(decision);
    }

    /**
     * Adds how one faction's reputation was converted.
     *
     * @param decision decision to list
     */
    public void addFaction(FactionDecision decision) {
        factions.add(decision);
    }

    /**
     * Adds how one unit was resolved.
     *
     * @param decision decision to list
     */
    public void addUnit(UnitDecision decision) {
        units.add(decision);
    }

    /**
     * Adds one lance and its pilot assignments.
     *
     * @param decision decision to list
     */
    public void addFormation(FormationDecision decision) {
        formations.add(decision);
    }

    /**
     * Adds an active pilot who has no unit.
     *
     * @param callsign pilot callsign
     */
    public void addUnpairedPilot(String callsign) {
        unpairedPilots.add(callsign);
    }

    /**
     * Adds the outcome for one pilot portrait.
     *
     * @param decision decision to list
     */
    public void addPortrait(PortraitDecision decision) {
        portraits.add(decision);
    }

    /**
     * Adds a warning the player should read.
     *
     * @param warning warning text
     */
    public void addWarning(String warning) {
        converterWarnings.add(warning);
    }

    /**
     * Writes this report as formatted JSON.
     *
     * @param outputFile target JSON file path
     *
     * @throws IOException if writing fails
     */
    public void writeJson(Path outputFile) throws IOException {
        ObjectMapper mapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
        Files.createDirectories(outputFile.getParent());
        mapper.writeValue(outputFile.toFile(), this);
    }

    /**
     * Writes this report as human-readable Markdown.
     *
     * @param outputFile target Markdown file path
     *
     * @throws IOException if writing fails
     */
    public void writeMarkdown(Path outputFile) throws IOException {
        Files.createDirectories(outputFile.getParent());
        Files.writeString(outputFile, renderMarkdown(), StandardCharsets.UTF_8);
    }

    /**
     * Renders this report as Markdown text suitable for saving or displaying in the GUI.
     *
     * @return Markdown report content
     */
    public String renderMarkdown() {
        StringBuilder sb = new StringBuilder();
        sb.append(Messages.getString("TranslationReport.megabrainedCampaignTranslationReport"));
        sb.append(Messages.getString("TranslationReport.campaignSummary"));
        sb.append(Messages.getString("TranslationReport.company", companyName));
        sb.append(Messages.getString("TranslationReport.campaignSlug", campaignSlug));
        sb.append(Messages.getString("TranslationReport.source",
              TextHelper.nonBlank(sourceRuntime, "-"), TextHelper.nonBlank(sourceGameVersion, "-"),
              TextHelper.nonBlank(simGameMode, "-")));
        sb.append(Messages.getString("TranslationReport.datesStartCurrent", campaignStartDate, currentDate));
        sb.append(Messages.getString("TranslationReport.funds", String.format(Locale.ROOT, "%,d C-Bills", funds)));
        if (system != null) {
            sb.append(Messages.getString("TranslationReport.location",
                  TextHelper.nonBlank(system.hbsSystemName(), "-"), system.mekhqSystemName(), system.mekhqSystemId(),
                  Messages.getString(system.fallback() ? "TranslationReport.fallback" : "TranslationReport.matched")));
        }
        if (outputCampaignFile != null) {
            sb.append(Messages.getString("TranslationReport.outputSave", outputCampaignFile));
        }
        if (verification != null) {
            sb.append(Messages.getString("TranslationReport.headlessReloadVerification", verification.statusText()));
            if (verification.enabled() && verification.passed()) {
                sb.append(Messages.getString("TranslationReport.unitsPersonnelLocationFunds",
                      verification.reloadedUnits(), verification.reloadedPersonnel(),
                      TextHelper.nonBlank(verification.reloadedLocation(), "-"),
                      TextHelper.nonBlank(verification.reloadedFunds(), "-")));
            } else if (verification.error() != null) {
                sb.append(" — ").append(verification.error());
            }
            sb.append('\n');
        }
        sb.append('\n');

        sb.append(Messages.getString("TranslationReport.personnelSkills", skills.size()));
        if (!skills.isEmpty()) {
            sb.append(Messages.getString("TranslationReport.callsignRoleHbsGPGu"));
            sb.append("|---|---|---|---|---|---|\n");
            for (SkillDecision s : skills) {
                sb.append("| ").append(esc(s.callsign()))
                      .append(" | ").append(esc(s.role()))
                      .append(" | ").append(s.hbsGunnery()).append('/').append(s.hbsPiloting())
                      .append('/').append(s.hbsGuts()).append('/').append(s.hbsTactics())
                      .append(" | ").append(esc(s.mekhqSkillsSummary()))
                      .append(" | ").append(esc(s.attributesSummary()))
                      .append(" | ").append(esc(s.notes())).append(" |\n");
            }
            sb.append('\n');
        }

        if (!personalities.isEmpty()) {
            sb.append(Messages.getString("TranslationReport.pilotPersonalities", personalities.size()));
            sb.append(Messages.getString("TranslationReport.callsignMekhqPersonalityTraitsFromHbs"));
            sb.append("|---|---|---|---|---|\n");
            for (PersonalityDecision p : personalities) {
                sb.append("| ").append(esc(p.callsign()))
                      .append(" | ").append(esc(p.personalityLabels()))
                      .append(" | ").append(p.fromHbsTags().isEmpty() ? "-" : esc(String.join(", ", p.fromHbsTags())))
                      .append(" | ").append(p.generatedFillIn().isEmpty()
                            ? "-" : esc(String.join(", ", p.generatedFillIn())))
                      .append(" | ").append(esc(TextHelper.nonBlank(p.atowBackgroundNotes(), "-"))).append(" |\n");
            }
            sb.append('\n');
        }

        if (!techs.isEmpty()) {
            sb.append(Messages.getString("TranslationReport.hbsExportedSupportTechsMedics", techs.size()));
            sb.append(Messages.getString("TranslationReport.nameRoleSkillNotes"));
            sb.append("|---|---|---|---|\n");
            for (TechDecision t : techs) {
                sb.append("| ").append(esc(t.name()))
                      .append(" | ").append(esc(t.role()))
                      .append(" | ").append(esc(t.skillSummary()))
                      .append(" | ").append(esc(t.notes())).append(" |\n");
            }
            sb.append('\n');
        }

        if (generatedSupport != null) {
            sb.append(Messages.getString("TranslationReport.mekhqGeneratedFillInCrewSupport"));
            if (!generatedSupport.enabled()) {
                sb.append(Messages.getString("TranslationReport.disabledViaNoFillSupportStaff"));
            } else {
                sb.append(Messages.getString("TranslationReport.generatedNamedPersonnelMektechsMechanicsAeroteks",
                      generatedSupport.persons().size(), generatedSupport.mekTechsGenerated(),
                      generatedSupport.mechanicsGenerated(), generatedSupport.aeroTeksGenerated(),
                      generatedSupport.baTechsGenerated(), generatedSupport.doctorsGenerated(),
                      generatedSupport.administratorsGenerated(), generatedSupport.unitCrewGenerated()));
                sb.append(Messages.getString("TranslationReport.assistantPoolsAddedAstechsMedics",
                      generatedSupport.astechPoolAdded(), generatedSupport.medicPoolAdded()));
                sb.append(Messages.getString("TranslationReport.unitsAssignedMaintenanceTechs",
                      generatedSupport.unitsAssignedTech()));
                if (!generatedSupport.persons().isEmpty()) {
                    sb.append(Messages.getString("TranslationReport.generatedNameRoleAssignmentSource"));
                    sb.append("|---|---|---|---|\n");
                    for (GeneratedPersonEntry gp : generatedSupport.persons()) {
                        sb.append("| ").append(esc(gp.name()))
                              .append(" | ").append(esc(gp.role()))
                              .append(" | ").append(esc(TextHelper.nonBlank(gp.assignment(), "-")))
                              .append(" | ").append(esc(gp.generatorSource())).append(" |\n");
                    }
                    sb.append('\n');
                }
            }
        }

        sb.append(Messages.getString("TranslationReport.abilitiesSpas", abilities.size()));
        if (abilities.isEmpty()) {
            sb.append(Messages.getString("TranslationReport.noIndividualPilotSpasWereMapped"));
        } else {
            sb.append(Messages.getString("TranslationReport.pilotHbsAbilityTraitStatusMekhq"));
            sb.append("|---|---|---|---|---|\n");
            for (AbilityDecision a : abilities) {
                sb.append("| ").append(esc(a.callsign()))
                      .append(" | `").append(esc(a.hbsId())).append('`')
                      .append(" | ").append(esc(a.status()))
                      .append(" | ").append(a.spaKey() == null ? "-" : '`' + esc(a.spaKey()) + '`')
                      .append(" | ").append(esc(a.rationale())).append(" |\n");
            }
            sb.append('\n');
        }

        List<SkippedPassiveTrait> skippedPassives = getSkippedPassiveTraits();
        if (!skippedPassives.isEmpty()) {
            sb.append(Messages.getString("TranslationReport.skippedStatScalingUniversalPassiveTraits",
                  skippedPassives.size()));
            sb.append(Messages.getString("TranslationReport.hbsTraitHelperPilotsRationale"));
            sb.append("|---|---|---|\n");
            for (SkippedPassiveTrait sp : skippedPassives) {
                sb.append("| `").append(esc(sp.hbsId())).append('`')
                      .append(" | ").append(sp.pilotCount())
                      .append(" | ").append(esc(sp.rationale())).append(" |\n");
            }
            sb.append('\n');
        }

        sb.append(Messages.getString("TranslationReport.unitsCustomUnitFiles", units.size()));
        if (!units.isEmpty()) {
            sb.append(Messages.getString("TranslationReport.hbsUnitKindResolutionMekhqUnit"));
            sb.append("|---|---|---|---|---|---|\n");
            for (UnitDecision u : units) {
                String details = joinNonBlank(u.damageNotes(), u.notes());
                sb.append("| ").append(esc(u.displayLabel()))
                      .append(" | ").append(esc(u.unitKind()))
                      .append(" | ").append(esc(u.resolutionMode()))
                      .append(" | ").append(esc(TextHelper.nonBlank(u.mekhqUnitName(), "-")))
                      .append(" | ").append(u.customMtfFile() == null ? "-" : '`' + esc(u.customMtfFile()) + '`')
                      .append(" | ").append(esc(details)).append(" |\n");
            }
            sb.append('\n');
        }

        if (ship != null) {
            sb.append(Messages.getString("TranslationReport.dropshipUpgrades"));
            sb.append(Messages.getString("TranslationReport.hbsShip",
                  TextHelper.nonBlank(ship.curDropship(), "-"), TextHelper.nonBlank(ship.shipName(), "-")));
            sb.append(Messages.getString("TranslationReport.status", ship.status()));
            if (ship.mekhqUnitName() != null) {
                sb.append(" -> **").append(ship.mekhqUnitName()).append("**");
            }
            if ((ship.customBlkFile() != null) && !ship.customBlkFile().isBlank()) {
                sb.append(" (`").append(ship.customBlkFile()).append("`)");
            }
            sb.append('\n');
            if (!ship.upgrades().isEmpty()) {
                sb.append(Messages.getString("TranslationReport.purchasedUpgradesPreservedInNotes",
                      String.join(", ", ship.upgrades())));
            }
            if ((ship.notes() != null) && !ship.notes().isBlank()) {
                sb.append(Messages.getString("TranslationReport.notes", ship.notes()));
            }
            sb.append('\n');
        }

        sb.append(Messages.getString("TranslationReport.formationsPilotAssignments"));
        for (FormationDecision f : formations) {
            sb.append("- **").append(f.formationName()).append("**: ")
                  .append(f.assignments().isEmpty()
                        ? Messages.getString("TranslationReport.empty") : String.join("; ", f.assignments()))
                  .append('\n');
        }
        if (!unpairedPilots.isEmpty()) {
            sb.append(Messages.getString("TranslationReport.unpairedActivePilots",
                  String.join(", ", unpairedPilots)));
        }
        sb.append('\n');

        sb.append(Messages.getString("TranslationReport.factionStandings", factions.size()));
        if (skippedNeutralUnmappedFactions > 0) {
            sb.append(Messages.getString("TranslationReport.skippedUnmappedMinorModFactionS",
                  skippedNeutralUnmappedFactions));
        }
        if (!factions.isEmpty()) {
            sb.append(Messages.getString("TranslationReport.hbsFactionStatusMekhqCodeHbs"));
            sb.append("|---|---|---|---|---|---|\n");
            for (FactionDecision f : factions) {
                sb.append("| ").append(esc(f.hbsFactionId()))
                      .append(" | ").append(esc(f.status()))
                      .append(" | ").append(f.mekhqFactionCode() == null ? "-" : '`' + esc(f.mekhqFactionCode()) + '`')
                      .append(" | ").append(f.hbsRawValue())
                      .append(" | ").append(f.mekhqRegard() == null
                            ? "-" : String.format(Locale.ROOT, "%.1f", f.mekhqRegard()))
                      .append(" | ").append(esc(f.notes())).append(" |\n");
            }
            sb.append('\n');
        }

        sb.append(Messages.getString("TranslationReport.portraits", portraits.size()));
        if (!portraits.isEmpty()) {
            sb.append(Messages.getString("TranslationReport.pilotStatusMekhqCategoryFilenameNotes"));
            sb.append("|---|---|---|---|---|\n");
            for (PortraitDecision p : portraits) {
                sb.append("| ").append(esc(p.callsign()))
                      .append(" | ").append(esc(p.status()))
                      .append(" | ").append(p.portraitCategory() == null ? "-" : '`' + esc(p.portraitCategory()) + '`')
                      .append(" | ").append(p.portraitFilename() == null ? "-" : '`' + esc(p.portraitFilename()) + '`')
                      .append(" | ").append(esc(p.notes())).append(" |\n");
            }
            sb.append('\n');
        }

        if (!converterWarnings.isEmpty() || !exporterWarnings.isEmpty() || !unknownRootFields.isEmpty()) {
            sb.append(Messages.getString("TranslationReport.warningsHeading")).append("\n\n");
            for (String w : converterWarnings) {
                sb.append(Messages.getString("TranslationReport.converter", w));
            }
            for (String w : exporterWarnings) {
                sb.append(Messages.getString("TranslationReport.exporter", w));
            }
            for (String f : unknownRootFields) {
                sb.append(Messages.getString("TranslationReport.schemaIgnoredUnknownRootField", f));
            }
            sb.append('\n');
        }

        return sb.toString();
    }

    private static String esc(@Nullable String value) {
        if (value == null) {
            return "";
        }
        return value.replace("|", "\\|").replace("\r", "").replace("\n", " ");
    }

    private static String joinNonBlank(@Nullable String a, @Nullable String b) {
        String first = TextHelper.nonBlank(a, "");
        String second = TextHelper.nonBlank(b, "");
        return (first.isEmpty() || second.isEmpty()) ? (first + second) : (first + "; " + second);
    }

    /**
     * Star system the campaign starts in.
     *
     * @param hbsSystemId     HBS system ID, or {@code null}
     * @param hbsSystemName   HBS system name, or {@code null}
     * @param mekhqSystemId   MekHQ system ID
     * @param mekhqSystemName MekHQ system name on the campaign date
     * @param fallback        whether the HBS system was not found
     * @param notes           how the system was matched
     */
    public record SystemDecision(
          @Nullable String hbsSystemId,
          @Nullable String hbsSystemName,
          String mekhqSystemId,
          String mekhqSystemName,
          boolean fallback,
          String notes) {
    }

    /**
     * Converted skills and attributes of one pilot.
     *
     * @param callsign           pilot callsign
     * @param role               MekHQ personnel role
     * @param hbsGunnery         HBS Gunnery
     * @param hbsPiloting        HBS Piloting
     * @param hbsGuts            HBS Guts
     * @param hbsTactics         HBS Tactics
     * @param mekhqSkillsSummary resulting MekHQ skills
     * @param attributesSummary  resulting attributes, Edge and Toughness
     * @param notes              further remarks
     */
    public record SkillDecision(
          String callsign,
          String role,
          int hbsGunnery,
          int hbsPiloting,
          int hbsGuts,
          int hbsTactics,
          String mekhqSkillsSummary,
          String attributesSummary,
          String notes) {
    }

    /**
     * Imported technician or doctor.
     *
     * @param name         full name
     * @param role         MekHQ personnel role
     * @param skillSummary resulting MekHQ skills
     * @param notes        biography from HBS
     */
    public record TechDecision(
          String name,
          String role,
          String skillSummary,
          String notes) {
    }

    /**
     * Personality given to one pilot.
     *
     * @param callsign            pilot callsign
     * @param personalityLabels   resulting MekHQ traits
     * @param fromHbsTags         traits that came from HBS pilot tags
     * @param generatedFillIn     traits that MekHQ rolled
     * @param atowBackgroundNotes attributes that came from the background
     */
    public record PersonalityDecision(
          String callsign,
          String personalityLabels,
          List<String> fromHbsTags,
          List<String> generatedFillIn,
          String atowBackgroundNotes) {
    }

    /**
     * Outcome for one HBS ability or trait.
     *
     * @param callsign  pilot callsign
     * @param hbsId     HBS ability ID
     * @param status    mapped, unmapped, skipped or generated
     * @param spaKey    MekHQ special ability, or {@code null}
     * @param rationale reason for the outcome
     */
    public record AbilityDecision(
          String callsign,
          String hbsId,
          String status,
          @Nullable String spaKey,
          String rationale) {
    }

    /**
     * Passive trait that was left out, listed once for all its pilots.
     *
     * @param hbsId      HBS trait ID
     * @param pilotCount number of pilots with the trait
     * @param rationale  reason for leaving it out
     */
    public record SkippedPassiveTrait(
          String hbsId,
          int pilotCount,
          String rationale) {
    }

    private static final class SkippedPassiveAccumulator {
        private final String hbsId;
        private final String rationale;
        private final Set<String> pilots = new LinkedHashSet<>();

        private SkippedPassiveAccumulator(String hbsId, String rationale) {
            this.hbsId = hbsId;
            this.rationale = rationale;
        }
    }

    /**
     * Converted reputation with one faction.
     *
     * @param hbsFactionId     HBS faction ID
     * @param mekhqFactionCode MekHQ faction code, or {@code null}
     * @param hbsRawValue      HBS reputation
     * @param mekhqRegard      MekHQ regard, or {@code null}
     * @param status           mapped or unmapped
     * @param notes            further remarks
     */
    public record FactionDecision(
          String hbsFactionId,
          @Nullable String mekhqFactionCode,
          int hbsRawValue,
          @Nullable Double mekhqRegard,
          String status,
          String notes) {
    }

    /**
     * How one unit was resolved.
     *
     * @param guid           HBS unit GUID
     * @param displayLabel   name shown in HBS
     * @param unitKind       kind of unit
     * @param resolutionMode stock, custom or unmapped
     * @param mekhqUnitName  MegaMek unit, or {@code null}
     * @param customMtfFile  generated unit file, or {@code null}
     * @param damageNotes    damage carried over
     * @param notes          further remarks
     */
    public record UnitDecision(
          String guid,
          String displayLabel,
          String unitKind,
          String resolutionMode,
          @Nullable String mekhqUnitName,
          @Nullable String customMtfFile,
          String damageNotes,
          String notes) {
    }

    /**
     * One lance.
     *
     * @param formationName name of the lance
     * @param assignments   units and their pilots
     */
    public record FormationDecision(String formationName, List<String> assignments) {
    }

    /**
     * Outcome for one pilot portrait.
     *
     * @param callsign         pilot callsign
     * @param status           staged, missing or failed
     * @param sourceFile       exported image, or {@code null}
     * @param stagedPath       copied image, or {@code null}
     * @param portraitCategory MekHQ portrait folder, or {@code null}
     * @param portraitFilename MekHQ portrait file, or {@code null}
     * @param notes            further remarks
     */
    public record PortraitDecision(
          String callsign,
          String status,
          @Nullable String sourceFile,
          @Nullable String stagedPath,
          @Nullable String portraitCategory,
          @Nullable String portraitFilename,
          String notes) {
    }

    /**
     * How the company's DropShip was resolved.
     *
     * @param curDropship   HBS ship ID, or {@code null}
     * @param shipName      ship name, or {@code null}
     * @param status        outcome
     * @param mekhqUnitName MegaMek unit, or {@code null}
     * @param customBlkFile generated unit file, or {@code null}
     * @param upgrades      HBS ship upgrades
     * @param notes         further remarks
     */
    public record ShipDecision(
          @Nullable String curDropship,
          @Nullable String shipName,
          String status,
          @Nullable String mekhqUnitName,
          @Nullable String customBlkFile,
          List<String> upgrades,
          String notes) {
    }

    /**
     * Person that MekHQ generated.
     *
     * @param name            full name
     * @param role            MekHQ personnel role
     * @param assignment      unit or department, or {@code null}
     * @param generatorSource MekHQ generator used
     */
    public record GeneratedPersonEntry(
          String name,
          String role,
          @Nullable String assignment,
          String generatorSource) {
    }

    /**
     * Crew and support staff that MekHQ generated.
     *
     * @param enabled                 whether generation was on
     * @param unitCrewGenerated       crew members
     * @param mekTechsGenerated       MekTechs
     * @param mechanicsGenerated      mechanics
     * @param aeroTeksGenerated       AeroTeks
     * @param baTechsGenerated        Battle Armor techs
     * @param doctorsGenerated        doctors
     * @param administratorsGenerated administrators
     * @param astechPoolAdded         astechs added to the pool
     * @param medicPoolAdded          medics added to the pool
     * @param unitsAssignedTech       units given a maintenance tech
     * @param persons                 everyone generated by name
     */
    public record GeneratedSupportSummary(
          boolean enabled,
          int unitCrewGenerated,
          int mekTechsGenerated,
          int mechanicsGenerated,
          int aeroTeksGenerated,
          int baTechsGenerated,
          int doctorsGenerated,
          int administratorsGenerated,
          int astechPoolAdded,
          int medicPoolAdded,
          int unitsAssignedTech,
          List<GeneratedPersonEntry> persons) {
    }

    /**
     * Result of loading the written campaign again.
     *
     * @param enabled           whether the check ran
     * @param passed            {@code false} only if the check ran and failed
     * @param statusText        {@code RESULT=} line for the command line
     * @param reloadedUnits     units found
     * @param reloadedPersonnel people found
     * @param reloadedFunds     funds found, or {@code null}
     * @param reloadedLocation  star system found, or {@code null}
     * @param error             what differed, or {@code null}
     */
    public record VerificationSummary(
          boolean enabled,
          boolean passed,
          String statusText,
          int reloadedUnits,
          int reloadedPersonnel,
          @Nullable String reloadedFunds,
          @Nullable String reloadedLocation,
          @Nullable String error) {
    }
}
