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
package io.github.megabrained.converter.portrait;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Objects;

import io.github.megabrained.converter.Messages;
import io.github.megabrained.converter.model.PilotInfo;
import io.github.megabrained.converter.report.TranslationReport;
import jakarta.annotation.Nullable;
import megamek.common.icons.Portrait;
import megamek.logging.MMLogger;
import mekhq.campaign.personnel.Person;

/**
 * Stages rendered HBS pilot portrait PNGs into MekHQ's user-data portrait layout
 * ({@code data/images/portraits/<campaign-slug>/}) and binds {@link Portrait} metadata onto personnel.
 */
public final class PortraitStager {
    private static final MMLogger LOGGER = MMLogger.create(PortraitStager.class);

    private final Path exportBaseDir;
    private final Path outputUserDataDir;
    private final @Nullable Path externalUserDir;
    private final String campaignSlug;

    /**
     * Creates a portrait stager.
     *
     * @param exportBaseDir     directory containing {@code hbs-export.json} (base for relative {@code renderedFile})
     * @param outputUserDataDir staged {@code <out>/userdata} directory
     * @param externalUserDir   optional MegaMek {@code --user-dir} destination, or {@code null}
     * @param campaignSlug      filesystem-safe campaign slug used as MekHQ portrait category folder
     */
    public PortraitStager(
          Path exportBaseDir,
          Path outputUserDataDir,
          @Nullable Path externalUserDir,
          String campaignSlug) {
        this.exportBaseDir = Objects.requireNonNull(exportBaseDir, "exportBaseDir");
        this.outputUserDataDir = Objects.requireNonNull(outputUserDataDir, "outputUserDataDir");
        this.externalUserDir = externalUserDir;
        this.campaignSlug = Objects.requireNonNull(campaignSlug, "campaignSlug");
    }

    /**
     * Stages the portrait for {@code pilot} when an exported PNG is present, updating {@code person} and logging the
     * result in {@code report}.
     *
     * @param person target MekHQ person
     * @param pilot  source HBS pilot record
     * @param report translation report
     */
    public void stagePortrait(Person person, PilotInfo pilot, TranslationReport report) {
        PilotInfo.PortraitInfo portrait = pilot.portrait();
        if ((portrait == null) || (portrait.renderedFile() == null) || portrait.renderedFile().isBlank()) {
            String note = Messages.getString("PortraitStager.noPortraitBlockInExport");
            if (portrait != null) {
                String error = (portrait.renderError() == null) ? "" : (" (" + portrait.renderError() + ")");
                note = Messages.getString("PortraitStager.renderStatus", portrait.renderStatus(), error);
            }
            report.addPortrait(new TranslationReport.PortraitDecision(
                  pilot.callsign(), "unavailable", null, null, null, null, note));
            return;
        }

        Path source = resolvePortraitSource(portrait.renderedFile());
        if (!Files.isRegularFile(source)) {
            String msg = Messages.getString("PortraitStager.exportedPortraitFileMissingOnDisk", source);
            LOGGER.warn(msg);
            report.addWarning(msg);
            report.addPortrait(new TranslationReport.PortraitDecision(
                  pilot.callsign(), "missing", source.toString(), null, null, null, msg));
            return;
        }

        String safeFileName = sanitizeFileName(source.getFileName().toString(), pilot.callsign());
        String category = campaignSlug + "/";
        Path stagedDir = outputUserDataDir.resolve("data").resolve("images").resolve("portraits")
              .resolve(campaignSlug);
        Path stagedFile = stagedDir.resolve(safeFileName);

        try {
            Files.createDirectories(stagedDir);
            Files.copy(source, stagedFile, StandardCopyOption.REPLACE_EXISTING);

            StringBuilder notes = new StringBuilder(Messages.getString("PortraitStager.stagedIntoOutputUserdata"));
            if (externalUserDir != null) {
                Path extDir = externalUserDir.resolve("data").resolve("images").resolve("portraits")
                      .resolve(campaignSlug);
                Files.createDirectories(extDir);
                Files.copy(source, extDir.resolve(safeFileName), StandardCopyOption.REPLACE_EXISTING);
                notes.append(Messages.getString("PortraitStager.andInstalledToUserDir"));
            }

            person.setPortrait(new Portrait(category, safeFileName));
            report.addPortrait(new TranslationReport.PortraitDecision(
                  pilot.callsign(),
                  "staged",
                  source.toString(),
                  stagedFile.toString(),
                  category,
                  safeFileName,
                  notes.toString()));
        } catch (IOException ex) {
            String msg = Messages.getString("PortraitStager.failedToCopyPortraitFor",
                  pilot.callsign(), ex.getMessage());
            LOGGER.error(msg, ex);
            report.addWarning(msg);
            report.addPortrait(new TranslationReport.PortraitDecision(
                  pilot.callsign(), "error", source.toString(), null, null, null, msg));
        }
    }

    private Path resolvePortraitSource(String renderedFile) {
        Path raw = Path.of(renderedFile);
        return raw.isAbsolute() ? raw.normalize() : exportBaseDir.resolve(raw).normalize();
    }

    /**
     * Produces a safe portrait filename preserving the {@code .png} extension.
     *
     * @param originalName original filename from export
     * @param fallbackBase fallback stem (e.g., pilot callsign)
     *
     * @return sanitized filename
     */
    public static String sanitizeFileName(String originalName, String fallbackBase) {
        String trimmed = originalName.trim();
        int dot = trimmed.lastIndexOf('.');
        String stem = (dot > 0) ? trimmed.substring(0, dot) : trimmed;
        String ext = (dot > 0) ? trimmed.substring(dot) : ".png";
        String cleanStem = stem.replaceAll("[^A-Za-z0-9._-]", "_").replaceAll("_+", "_");
        if (cleanStem.isBlank()) {
            cleanStem = fallbackBase.replaceAll("[^A-Za-z0-9._-]", "_");
        }
        if (cleanStem.isBlank()) {
            cleanStem = "portrait";
        }
        String cleanExt = ext.replaceAll("[^A-Za-z0-9.]", "");
        if (cleanExt.isBlank() || ".".equals(cleanExt)) {
            cleanExt = ".png";
        }
        return cleanStem + cleanExt;
    }
}
