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

    public void addSkill(SkillDecision decision) {
        skills.add(decision);
    }

    public void addPersonality(PersonalityDecision decision) {
        personalities.add(decision);
    }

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

    public void addTech(TechDecision decision) {
        techs.add(decision);
    }

    public void addFaction(FactionDecision decision) {
        factions.add(decision);
    }

    public void addUnit(UnitDecision decision) {
        units.add(decision);
    }

    public void addFormation(FormationDecision decision) {
        formations.add(decision);
    }

    public void addUnpairedPilot(String callsign) {
        unpairedPilots.add(callsign);
    }

    public void addPortrait(PortraitDecision decision) {
        portraits.add(decision);
    }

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
        sb.append("# MegaBrained Campaign Translation Report\n\n");
        sb.append("## Campaign Summary\n\n");
        sb.append("- **Company:** ").append(companyName).append('\n');
        sb.append("- **Campaign Slug:** `").append(campaignSlug).append("`\n");
        sb.append("- **Source:** ").append(nullSafe(sourceRuntime))
              .append(" / ").append(nullSafe(sourceGameVersion))
              .append(" (").append(nullSafe(simGameMode)).append(")\n");
        sb.append("- **Dates:** Start `").append(campaignStartDate)
              .append("`, Current `").append(currentDate).append("`\n");
        sb.append("- **Funds:** ").append(String.format(Locale.ROOT, "%,d C-Bills", funds)).append('\n');
        if (system != null) {
            sb.append("- **Location:** ").append(nullSafe(system.hbsSystemName()))
                  .append(" -> **").append(system.mekhqSystemName()).append("** (`")
                  .append(system.mekhqSystemId()).append("`, ")
                  .append(system.fallback() ? "fallback" : "matched").append(")\n");
        }
        if (outputCampaignFile != null) {
            sb.append("- **Output Save:** `").append(outputCampaignFile).append("`\n");
        }
        if (verification != null) {
            sb.append("- **Headless Reload Verification:** **").append(verification.statusText()).append("**");
            if (verification.enabled() && verification.passed()) {
                sb.append(" (units=").append(verification.reloadedUnits())
                      .append(", personnel=").append(verification.reloadedPersonnel())
                      .append(", location=").append(nullSafe(verification.reloadedLocation()))
                      .append(", funds=").append(nullSafe(verification.reloadedFunds())).append(')');
            } else if (verification.error() != null) {
                sb.append(" — ").append(verification.error());
            }
            sb.append('\n');
        }
        sb.append('\n');

        sb.append("## Personnel & Skills (").append(skills.size()).append(")\n\n");
        if (!skills.isEmpty()) {
            sb.append("| Callsign | Role | HBS G/P/Gu/T | MekHQ Combat Skills | ATOW / Edge / Toughness | Notes |\n");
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
            sb.append("## Pilot Personalities (").append(personalities.size()).append(")\n\n");
            sb.append("| Callsign | MekHQ Personality Traits | From HBS Tags | MekHQ Fill-In | ATOW Background |\n");
            sb.append("|---|---|---|---|---|\n");
            for (PersonalityDecision p : personalities) {
                sb.append("| ").append(esc(p.callsign()))
                      .append(" | ").append(esc(p.personalityLabels()))
                      .append(" | ").append(p.fromHbsTags().isEmpty() ? "-" : esc(String.join(", ", p.fromHbsTags())))
                      .append(" | ").append(p.generatedFillIn().isEmpty()
                            ? "-" : esc(String.join(", ", p.generatedFillIn())))
                      .append(" | ").append(esc(nullSafe(p.atowBackgroundNotes()))).append(" |\n");
            }
            sb.append('\n');
        }

        if (!techs.isEmpty()) {
            sb.append("## HBS-Exported Support Techs & Medics (").append(techs.size()).append(")\n\n");
            sb.append("| Name | Role | Skill | Source | Notes |\n");
            sb.append("|---|---|---|---|---|\n");
            for (TechDecision t : techs) {
                sb.append("| ").append(esc(t.name()))
                      .append(" | ").append(esc(t.role()))
                      .append(" | ").append(esc(t.skillSummary()))
                      .append(" | ").append(t.synthesized() ? "synthesized" : "exported")
                      .append(" | ").append(esc(t.notes())).append(" |\n");
            }
            sb.append('\n');
        }

        if (generatedSupport != null) {
            sb.append("## MekHQ-Generated Fill-In Crew & Support Staff\n\n");
            if (!generatedSupport.enabled()) {
                sb.append("Disabled via `--no-fill-support-staff`.\n\n");
            } else {
                sb.append("- **Generated Named Personnel:** ").append(generatedSupport.persons().size())
                      .append(" (MekTechs=").append(generatedSupport.mekTechsGenerated())
                      .append(", Mechanics=").append(generatedSupport.mechanicsGenerated())
                      .append(", AeroTeks=").append(generatedSupport.aeroTeksGenerated())
                      .append(", BATechs=").append(generatedSupport.baTechsGenerated())
                      .append(", Doctors=").append(generatedSupport.doctorsGenerated())
                      .append(", Administrators=").append(generatedSupport.administratorsGenerated())
                      .append(", Vehicle/Vessel Crew=").append(generatedSupport.unitCrewGenerated())
                      .append(")\n");
                sb.append("- **Assistant Pools Added:** Astechs=").append(generatedSupport.astechPoolAdded())
                      .append(", Medics=").append(generatedSupport.medicPoolAdded()).append('\n');
                sb.append("- **Units Assigned Maintenance Techs:** ")
                      .append(generatedSupport.unitsAssignedTech()).append("\n\n");
                if (!generatedSupport.persons().isEmpty()) {
                    sb.append("| Generated Name | Role | Assignment | Source |\n");
                    sb.append("|---|---|---|---|\n");
                    for (GeneratedPersonEntry gp : generatedSupport.persons()) {
                        sb.append("| ").append(esc(gp.name()))
                              .append(" | ").append(esc(gp.role()))
                              .append(" | ").append(esc(nullSafe(gp.assignment())))
                              .append(" | ").append(esc(gp.generatorSource())).append(" |\n");
                    }
                    sb.append('\n');
                }
            }
        }

        sb.append("## Abilities & SPAs (").append(abilities.size()).append(")\n\n");
        if (abilities.isEmpty()) {
            sb.append("No individual pilot SPAs were mapped or generated.\n\n");
        } else {
            sb.append("| Pilot | HBS Ability / Trait | Status | MekHQ SPA | Rationale |\n");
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
            sb.append("### Skipped Stat-Scaling & Universal Passive Traits (")
                  .append(skippedPassives.size()).append(" unique)\n\n");
            sb.append("| HBS Trait / Helper | Pilots | Rationale |\n");
            sb.append("|---|---|---|\n");
            for (SkippedPassiveTrait sp : skippedPassives) {
                sb.append("| `").append(esc(sp.hbsId())).append('`')
                      .append(" | ").append(sp.pilotCount())
                      .append(" | ").append(esc(sp.rationale())).append(" |\n");
            }
            sb.append('\n');
        }

        sb.append("## Units & Custom Unit Files (").append(units.size()).append(")\n\n");
        if (!units.isEmpty()) {
            sb.append("| HBS Unit | Kind | Resolution | MekHQ Unit | Custom MTF / BLK | Damage / Notes |\n");
            sb.append("|---|---|---|---|---|---|\n");
            for (UnitDecision u : units) {
                String details = joinNonBlank(u.damageNotes(), u.notes());
                sb.append("| ").append(esc(u.displayLabel()))
                      .append(" | ").append(esc(u.unitKind()))
                      .append(" | ").append(esc(u.resolutionMode()))
                      .append(" | ").append(esc(nullSafe(u.mekhqUnitName())))
                      .append(" | ").append(u.customMtfFile() == null ? "-" : '`' + esc(u.customMtfFile()) + '`')
                      .append(" | ").append(esc(details)).append(" |\n");
            }
            sb.append('\n');
        }

        if (ship != null) {
            sb.append("## DropShip & Upgrades\n\n");
            sb.append("- **HBS Ship:** ").append(nullSafe(ship.curDropship()))
                  .append(" (").append(nullSafe(ship.shipName())).append(")\n");
            sb.append("- **Status:** ").append(ship.status());
            if (ship.mekhqUnitName() != null) {
                sb.append(" -> **").append(ship.mekhqUnitName()).append("**");
            }
            if ((ship.customBlkFile() != null) && !ship.customBlkFile().isBlank()) {
                sb.append(" (`").append(ship.customBlkFile()).append("`)");
            }
            sb.append('\n');
            if (!ship.upgrades().isEmpty()) {
                sb.append("- **Purchased Upgrades (preserved in notes):** ")
                      .append(String.join(", ", ship.upgrades())).append('\n');
            }
            if ((ship.notes() != null) && !ship.notes().isBlank()) {
                sb.append("- **Notes:** ").append(ship.notes()).append('\n');
            }
            sb.append('\n');
        }

        sb.append("## Formations & Pilot Assignments\n\n");
        for (FormationDecision f : formations) {
            sb.append("- **").append(f.formationName()).append("**: ")
                  .append(f.assignments().isEmpty() ? "(empty)" : String.join("; ", f.assignments()))
                  .append('\n');
        }
        if (!unpairedPilots.isEmpty()) {
            sb.append("- **Unpaired Active Pilots:** ").append(String.join(", ", unpairedPilots)).append('\n');
        }
        sb.append('\n');

        sb.append("## Faction Standings (").append(factions.size()).append(")\n\n");
        if (skippedNeutralUnmappedFactions > 0) {
            sb.append("- Skipped ").append(skippedNeutralUnmappedFactions)
                  .append(" unmapped minor/mod faction(s) with neutral (0) reputation.\n\n");
        }
        if (!factions.isEmpty()) {
            sb.append("| HBS Faction | Status | MekHQ Code | HBS Raw | MekHQ Regard | Notes |\n");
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

        sb.append("## Portraits (").append(portraits.size()).append(")\n\n");
        if (!portraits.isEmpty()) {
            sb.append("| Pilot | Status | MekHQ Category | Filename | Notes |\n");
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
            sb.append("## Warnings & Unmapped Items\n\n");
            for (String w : converterWarnings) {
                sb.append("- [Converter] ").append(w).append('\n');
            }
            for (String w : exporterWarnings) {
                sb.append("- [Exporter] ").append(w).append('\n');
            }
            for (String f : unknownRootFields) {
                sb.append("- [Schema] Ignored unknown root field `").append(f).append("`\n");
            }
            sb.append('\n');
        }

        return sb.toString();
    }

    private static String nullSafe(@Nullable String value) {
        return (value == null || value.isBlank()) ? "-" : value;
    }

    private static String esc(@Nullable String value) {
        if (value == null) {
            return "";
        }
        return value.replace("|", "\\|").replace("\r", "").replace("\n", " ");
    }

    private static String joinNonBlank(@Nullable String a, @Nullable String b) {
        boolean hasA = (a != null) && !a.isBlank();
        boolean hasB = (b != null) && !b.isBlank();
        if (hasA && hasB) {
            return a + "; " + b;
        }
        return hasA ? a : (hasB ? b : "");
    }

    public record SystemDecision(
          @Nullable String hbsSystemId,
          @Nullable String hbsSystemName,
          String mekhqSystemId,
          String mekhqSystemName,
          boolean fallback,
          String notes) {
    }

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

    public record TechDecision(
          String name,
          String role,
          String skillSummary,
          boolean synthesized,
          String notes) {
    }

    public record PersonalityDecision(
          String callsign,
          String personalityLabels,
          List<String> fromHbsTags,
          List<String> generatedFillIn,
          String atowBackgroundNotes) {
    }

    public record AbilityDecision(
          String callsign,
          String hbsId,
          String status,
          @Nullable String spaKey,
          String rationale) {
    }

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

    public record FactionDecision(
          String hbsFactionId,
          @Nullable String mekhqFactionCode,
          int hbsRawValue,
          @Nullable Double mekhqRegard,
          String status,
          String notes) {
    }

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

    public record FormationDecision(String formationName, List<String> assignments) {
    }

    public record PortraitDecision(
          String callsign,
          String status,
          @Nullable String sourceFile,
          @Nullable String stagedPath,
          @Nullable String portraitCategory,
          @Nullable String portraitFilename,
          String notes) {
    }

    public record ShipDecision(
          @Nullable String curDropship,
          @Nullable String shipName,
          String status,
          @Nullable String mekhqUnitName,
          @Nullable String customBlkFile,
          List<String> upgrades,
          String notes) {
    }

    public record GeneratedPersonEntry(
          String name,
          String role,
          @Nullable String assignment,
          String generatorSource) {
    }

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
