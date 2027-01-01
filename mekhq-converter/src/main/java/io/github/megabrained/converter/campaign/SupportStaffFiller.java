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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import io.github.megabrained.converter.Messages;
import io.github.megabrained.converter.report.TranslationReport;
import megamek.common.units.Entity;
import megamek.common.units.Jumpship;
import megamek.common.units.SmallCraft;
import megamek.logging.MMLogger;
import mekhq.MHQConstants;
import mekhq.campaign.Campaign;
import mekhq.campaign.ForceHumanResources;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.enums.PersonnelRole;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.universe.commandGeneration.CommandGenerationOptions;
import mekhq.campaign.universe.commandGeneration.ratgen.MultiCrewAssembler;
import mekhq.campaign.universe.commandGeneration.ratgen.SupportPersonnelGenerator;

/**
 * Leverages MekHQ's built-in {@link MultiCrewAssembler} and {@link SupportPersonnelGenerator} utilities to fill in
 * missing DropShip vessel crew, uncrewed/partially-crewed multi-crew vehicle crews, company maintenance technicians,
 * medical staff, administrators, assistant pools, and unit tech assignments without duplicating or overwriting
 * HBS-imported personnel.
 */
public final class SupportStaffFiller {
    private static final MMLogger LOGGER = MMLogger.create(SupportStaffFiller.class);

    private SupportStaffFiller() {
    }

    /**
     * Generates missing ship/vehicle crew and company support staff for {@code campaign}, recording every generated
     * entry in {@code report}.
     *
     * @param campaign campaign containing all HBS-imported units and personnel
     * @param report   translation report to populate
     */
    public static void fillBlanks(Campaign campaign, TranslationReport report) {
        Objects.requireNonNull(campaign, "campaign");
        Objects.requireNonNull(report, "report");

        List<TranslationReport.GeneratedPersonEntry> generatedEntries = new ArrayList<>();

        // 1. Fill DropShip vessel crew and any uncrewed / partially-crewed multi-crew vehicles/craft
        ForceHumanResources hr = campaign.getPlayerForce().getHumanResources();
        int unitCrewGenerated = fillMultiCrewUnits(campaign, generatedEntries);
        hr.invalidateActivePersonnelCache();

        // 2. Run MekHQ's built-in SupportPersonnelGenerator (tops up only the shortfall above HBS-imported techs/docs)
        CommandGenerationOptions genOptions = new CommandGenerationOptions();
        genOptions.setSpecifiedFaction(campaign.getPlayerForce().getFaction());
        genOptions.setGenerateAstechs(true);
        genOptions.setGenerateMedics(true);

        SupportPersonnelGenerator.Result supportResult = SupportPersonnelGenerator.generate(campaign, genOptions);
        hr.invalidateActivePersonnelCache();
        for (Person person : supportResult.generatedPersons()) {
            generatedEntries.add(new TranslationReport.GeneratedPersonEntry(
                  person.getFullName(),
                  person.getPrimaryRole().name(),
                  Messages.getString("SupportStaffFiller.companySupport"),
                  Messages.getString("SupportStaffFiller.mekhqSupportpersonnelgenerator")));
        }

        // 3. Top up astech and medic pools to cover HBS-imported techs/doctors as well (SupportPersonnelGenerator
        // sizes its pool additions only from newly-generated techs/doctors)
        int totalActiveTechs = SupportPersonnelGenerator.countActiveByRole(campaign, PersonnelRole.MEK_TECH)
              + SupportPersonnelGenerator.countActiveByRole(campaign, PersonnelRole.MECHANIC)
              + SupportPersonnelGenerator.countActiveByRole(campaign, PersonnelRole.AERO_TEK)
              + SupportPersonnelGenerator.countActiveByRole(campaign, PersonnelRole.BA_TECH);
        int targetAstechs = totalActiveTechs * MHQConstants.AS_TECH_TEAM_SIZE;
        int extraAstechs = Math.max(0, targetAstechs - hr.getTemporaryAsTechPool());
        if (extraAstechs > 0) {
            hr.increaseAsTechPool(campaign, extraAstechs);
        }

        int totalActiveDoctors = SupportPersonnelGenerator.countActiveByRole(campaign, PersonnelRole.DOCTOR);
        int targetMedics = totalActiveDoctors * MHQConstants.MEDIC_TEAM_SIZE;
        int extraMedics = Math.max(0, targetMedics - hr.getTemporaryMedicPool());
        if (extraMedics > 0) {
            hr.increaseMedicPool(campaign, extraMedics);
        }

        // 4. Assign available technicians to unmaintained units so the company starts ready for maintenance
        int unitsAssignedTech = assignTechsToUnits(campaign);

        int totalAstechsAdded = supportResult.astechsAdded() + extraAstechs;
        int totalMedicsAdded = supportResult.medicsAdded() + extraMedics;

        LOGGER.info("SupportStaffFiller completed: unitCrew={}, mekTech={}, mechanic={}, aero={}, ba={}, "
                    + "doc={}, admin={}, astechsAdded={}, medicsAdded={}, unitsAssignedTech={}",
              unitCrewGenerated,
              supportResult.mekTechsGenerated(),
              supportResult.mechanicsGenerated(),
              supportResult.aeroTeksGenerated(),
              supportResult.baTechsGenerated(),
              supportResult.doctorsGenerated(),
              supportResult.administratorsGenerated(),
              totalAstechsAdded,
              totalMedicsAdded,
              unitsAssignedTech);

        report.setGeneratedSupport(new TranslationReport.GeneratedSupportSummary(
              true,
              unitCrewGenerated,
              supportResult.mekTechsGenerated(),
              supportResult.mechanicsGenerated(),
              supportResult.aeroTeksGenerated(),
              supportResult.baTechsGenerated(),
              supportResult.doctorsGenerated(),
              supportResult.administratorsGenerated(),
              totalAstechsAdded,
              totalMedicsAdded,
              unitsAssignedTech,
              List.copyOf(generatedEntries)));
    }

    private static int fillMultiCrewUnits(
          Campaign campaign, List<TranslationReport.GeneratedPersonEntry> generatedEntries) {
        int totalCreated = 0;
        for (Unit unit : new ArrayList<>(campaign.getActiveUnits())) {
            Entity entity = unit.getEntity();
            if ((entity == null) || unit.usesSoloPilot()) {
                // Solo-pilot BattleMeks keep HBS pilot assignments strictly (unpaired Meks stay uncrewed reserves)
                continue;
            }
            if (unit.getCrew().isEmpty()) {
                List<Person> crew = MultiCrewAssembler.assemble(unit, null, campaign, false);
                unit.resetPilotAndEntity();
                for (Person person : crew) {
                    generatedEntries.add(new TranslationReport.GeneratedPersonEntry(
                          person.getFullName(),
                          person.getPrimaryRole().name(),
                          unit.getName(),
                          Messages.getString("SupportStaffFiller.mekhqMulticrewassembler")));
                }
                totalCreated += crew.size();
            } else {
                totalCreated += fillRemainingMultiCrewSeats(campaign, unit, entity, generatedEntries);
            }
        }
        return totalCreated;
    }

    private static int fillRemainingMultiCrewSeats(
          Campaign campaign,
          Unit unit,
          Entity entity,
          List<TranslationReport.GeneratedPersonEntry> generatedEntries) {
        ForceHumanResources hr = campaign.getPlayerForce().getHumanResources();
        int created = 0;

        // Infantry / Battle Armor squads attach troopers via addPilotOrSoldier up to full squad size
        if (unit.usesSoldiers() || unit.isBattleArmor()) {
            PersonnelRole soldierRole = (unit.getDriverRole() != null)
                  ? unit.getDriverRole()
                  : (unit.isBattleArmor() ? PersonnelRole.BATTLE_ARMOUR : PersonnelRole.SOLDIER);
            int missingTroopers = Math.max(0, unit.getFullCrewSize() - unit.getCrew().size());
            for (int i = 0; i < missingTroopers; i++) {
                Person trooper = hr.newPerson(campaign, soldierRole);
                unit.addPilotOrSoldier(trooper);
                generatedEntries.add(new TranslationReport.GeneratedPersonEntry(
                      trooper.getFullName(), soldierRole.name(), unit.getName(),
                      Messages.getString("SupportStaffFiller.mekhqSquadFill")));
                created++;
            }
            if (created > 0) {
                unit.resetPilotAndEntity();
            }
            return created;
        }

        PersonnelRole driverRole = (unit.getDriverRole() != null)
              ? unit.getDriverRole() : PersonnelRole.VEHICLE_CREW_GROUND;
        PersonnelRole gunnerRole = (unit.getGunnerRole() != null)
              ? unit.getGunnerRole() : PersonnelRole.VEHICLE_CREW_GROUND;

        int missingDrivers = Math.max(0, unit.getTotalDriverNeeds() - unit.getDrivers().size());
        for (int i = 0; i < missingDrivers; i++) {
            Person driver = hr.newPerson(campaign, driverRole);
            unit.addDriver(driver);
            generatedEntries.add(new TranslationReport.GeneratedPersonEntry(
                  driver.getFullName(), driverRole.name(), unit.getName(),
                  Messages.getString("SupportStaffFiller.mekhqMulticrewSeatFill")));
            created++;
        }

        int missingGunners = Math.max(0, unit.getTotalGunnerNeeds() - unit.getGunners().size());
        for (int i = 0; i < missingGunners; i++) {
            Person gunner = hr.newPerson(campaign, gunnerRole);
            unit.addGunner(gunner);
            generatedEntries.add(new TranslationReport.GeneratedPersonEntry(
                  gunner.getFullName(), gunnerRole.name(), unit.getName(),
                  Messages.getString("SupportStaffFiller.mekhqMulticrewSeatFill")));
            created++;
        }

        if (needsVesselCrew(entity)) {
            int missingCrew = Math.max(0, unit.getTotalCrewNeeds() - unit.getVesselCrew().size());
            for (int i = 0; i < missingCrew; i++) {
                Person crewMember = hr.newPerson(campaign, PersonnelRole.VESSEL_CREW);
                unit.addVesselCrew(crewMember);
                generatedEntries.add(new TranslationReport.GeneratedPersonEntry(
                      crewMember.getFullName(),
                      PersonnelRole.VESSEL_CREW.name(),
                      unit.getName(),
                      Messages.getString("SupportStaffFiller.mekhqMulticrewSeatFill")));
                created++;
            }
        }

        if (unit.canTakeNavigator() && (unit.getNavigator() == null)) {
            Person navigator = hr.newPerson(campaign, PersonnelRole.VESSEL_NAVIGATOR);
            unit.setNavigator(navigator);
            generatedEntries.add(new TranslationReport.GeneratedPersonEntry(
                  navigator.getFullName(),
                  PersonnelRole.VESSEL_NAVIGATOR.name(),
                  unit.getName(),
                  Messages.getString("SupportStaffFiller.mekhqMulticrewSeatFill")));
            created++;
        }

        if (created > 0) {
            unit.resetPilotAndEntity();
        }
        return created;
    }

    private static int assignTechsToUnits(Campaign campaign) {
        List<Person> activeTechs = new ArrayList<>();
        for (Person person : campaign.getPlayerForce().getHumanResources().getActivePersonnel(false, false)) {
            if (person.isTechExpanded()) {
                activeTechs.add(person);
            }
        }
        if (activeTechs.isEmpty()) {
            LOGGER.warn("No active techs found for unit maintenance assignment");
            return 0;
        }

        int assigned = 0;
        for (Unit unit : campaign.getActiveUnits()) {
            if ((unit.getTech() != null) || (unit.getEntity() == null)) {
                continue;
            }
            Person bestTech = activeTechs.stream()
                  .filter(t -> t.canTech(unit.getEntity()))
                  .min(Comparator.comparingInt(t -> t.getTechUnits().size()))
                  .orElse(null);
            if (bestTech != null) {
                unit.setTech(bestTech);
                if (unit.getTech() != null) {
                    assigned++;
                } else {
                    LOGGER.warn("Unit.setTech did not bind tech {} to unit {}", bestTech.getFullName(), unit.getName());
                }
            } else {
                LOGGER.warn("No eligible tech found for active unit {} ({})",
                      unit.getName(), unit.getEntity().getClass().getSimpleName());
            }
        }
        return assigned;
    }

    private static boolean needsVesselCrew(Entity entity) {
        return (entity instanceof SmallCraft) || (entity instanceof Jumpship);
    }
}
