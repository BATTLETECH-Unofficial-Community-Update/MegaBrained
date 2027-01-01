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

import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import io.github.megabrained.converter.Messages;
import io.github.megabrained.converter.report.TranslationReport;
import megamek.logging.MMLogger;
import mekhq.MekHQ;
import mekhq.campaign.Campaign;
import mekhq.campaign.CampaignFactory;
import mekhq.campaign.unit.Unit;

/**
 * Performs headless round-trip reload verification of a written {@code .cpnx.gz} campaign file using MekHQ's real
 * {@link CampaignFactory}.
 */
public final class CampaignVerifier {
    private static final MMLogger LOGGER = MMLogger.create(CampaignVerifier.class);

    private CampaignVerifier() {
    }

    /**
     * Reloads {@code campaignFile} through {@link CampaignFactory#createCampaign(InputStream)} and validates company
     * identity, campaign date, planetary location, liquid funds, personnel count, and unit entity integrity.
     *
     * @param campaignFile           path to the written {@code .cpnx.gz} save
     * @param expectedCompanyName    expected company name
     * @param expectedDate           expected campaign date
     * @param expectedSystemId       expected MekHQ planetary system ID
     * @param expectedFunds          expected liquid C-Bills balance
     * @param expectedUnitCount      expected number of units
     * @param expectedPersonnelCount expected number of personnel
     *
     * @return verification summary containing {@code RESULT=OK} or {@code RESULT=FAILED} and failure details
     */
    public static TranslationReport.VerificationSummary verify(
          Path campaignFile,
          String expectedCompanyName,
          LocalDate expectedDate,
          String expectedSystemId,
          long expectedFunds,
          int expectedUnitCount,
          int expectedPersonnelCount) {
        try {
            MekHQ headlessApp = createHeadlessMekHqInstance();
            Campaign reloaded;
            try (InputStream is = Files.newInputStream(campaignFile)) {
                reloaded = CampaignFactory.newInstance(headlessApp).createCampaign(is);
            }

            if (reloaded == null) {
                return new TranslationReport.VerificationSummary(
                      true, false, "RESULT=FAILED", 0, 0, null, null,
                      Messages.getString("CampaignVerifier.campaignfactoryCreatecampaignReturnedNull"));
            }

            reloaded.restore();
            reloaded.cleanUp();

            List<String> mismatches = new ArrayList<>();
            String actualName = reloaded.getPlayerForce().getName();
            if (!Objects.equals(expectedCompanyName, actualName)) {
                mismatches.add(Messages.getString("CampaignVerifier.companyNameMismatchExpectedGot",
                      expectedCompanyName, actualName));
            }

            LocalDate actualDate = reloaded.getLocalDate();
            if (!Objects.equals(expectedDate, actualDate)) {
                mismatches.add(Messages.getString("CampaignVerifier.dateMismatchExpectedGot",
                      expectedDate, actualDate));
            }

            String actualSystemId = (reloaded.getCurrentSystem() != null)
                  ? reloaded.getCurrentSystem().getId() : null;
            if (!Objects.equals(expectedSystemId, actualSystemId)) {
                mismatches.add(Messages.getString("CampaignVerifier.systemMismatchExpectedGot",
                      expectedSystemId, actualSystemId));
            }

            long actualFunds = reloaded.getPlayerForce().getFunds().getAmount().longValue();
            if (actualFunds != expectedFunds) {
                mismatches.add(Messages.getString("CampaignVerifier.fundsMismatchExpectedGot",
                      expectedFunds, actualFunds));
            }

            int actualUnits = reloaded.getUnits().size();
            if (actualUnits != expectedUnitCount) {
                mismatches.add(Messages.getString("CampaignVerifier.unitCountMismatchExpectedGot",
                      expectedUnitCount, actualUnits));
            }

            int actualPersonnel = reloaded.getPlayerForce().getHumanResources().getPersonnel().size();
            if (actualPersonnel != expectedPersonnelCount) {
                mismatches.add(Messages.getString("CampaignVerifier.personnelCountMismatchExpectedGot",
                      expectedPersonnelCount, actualPersonnel));
            }

            int nullEntities = 0;
            for (Unit unit : reloaded.getUnits()) {
                if (unit.getEntity() == null) {
                    nullEntities++;
                }
            }
            if (nullEntities > 0) {
                mismatches.add(Messages.getString("CampaignVerifier.reloadedUnitSHadNullEntity", nullEntities));
            }

            String reloadedFundsStr = reloaded.getPlayerForce().getFunds().toAmountAndSymbolString();
            String reloadedLocStr = (reloaded.getCurrentSystem() != null)
                  ? reloaded.getCurrentSystem().getName(actualDate) : "unknown";

            if (!mismatches.isEmpty()) {
                String error = String.join("; ", mismatches);
                LOGGER.error("Campaign reload verification failed: {}", error);
                return new TranslationReport.VerificationSummary(
                      true, false, "RESULT=FAILED",
                      actualUnits, actualPersonnel, reloadedFundsStr, reloadedLocStr, error);
            }

            LOGGER.info("Campaign reload verification succeeded: units={}, personnel={}, location={}, funds={}",
                  actualUnits, actualPersonnel, reloadedLocStr, reloadedFundsStr);
            return new TranslationReport.VerificationSummary(
                  true, true, "RESULT=OK",
                  actualUnits, actualPersonnel, reloadedFundsStr, reloadedLocStr, null);
        } catch (Exception ex) {
            LOGGER.error("Campaign reload verification threw an exception", ex);
            return new TranslationReport.VerificationSummary(
                  true, false, "RESULT=FAILED", 0, 0, null, null,
                  ex.getClass().getSimpleName() + ": " + ex.getMessage());
        }
    }

    /**
     * Obtains a non-GUI {@link MekHQ} application instance via MekHQ's protected static factory method without
     * starting Swing frames.
     *
     * @return headless {@link MekHQ} instance
     *
     * @throws ReflectiveOperationException if MekHQ's factory signature changes
     */
    private static MekHQ createHeadlessMekHqInstance() throws ReflectiveOperationException {
        Method factory = MekHQ.class.getDeclaredMethod("getInstance");
        factory.setAccessible(true);
        return (MekHQ) factory.invoke(null);
    }
}
