/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.report;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The problems and decisions reported by an {@link org.citygml4j.ade.generator.ADEGenerator} run, in the order in
 * which they were found.
 */
public class Report {
    private final List<Entry> entries = new ArrayList<>();

    /**
     * The severity of a report entry.
     */
    public enum Level {
        /**
         * A decision of the generator that is worth checking, such as a generated default.
         */
        NOTE,
        /**
         * A problem that the generator worked around, such as a fallback type.
         */
        WARNING,
        /**
         * A problem that prevents the generation; no file is written.
         */
        ERROR
    }

    /**
     * A report entry.
     *
     * @param level   the severity
     * @param subject the schema component the entry is about, such as {@code energy:FacilityType} for a type,
     *                {@code energy:FacilityType/height} for a property or a namespace URI; the same form is used
     *                for the keys of the configuration file. Entries that are not about the schema use
     *                {@code ade.<setting>} for a setting of the ADE , {@code output} for the output directory and
     *                {@code jar} for the JAR file
     * @param message the description of the problem or decision
     */
    public record Entry(Level level, String subject, String message) {
    }

    /**
     * Adds a note.
     *
     * @param subject the schema component the note is about
     * @param message the description
     * @return this report
     */
    public Report note(String subject, String message) {
        return add(Level.NOTE, subject, message);
    }

    /**
     * Adds a warning.
     *
     * @param subject the schema component the warning is about
     * @param message the description
     * @return this report
     */
    public Report warning(String subject, String message) {
        return add(Level.WARNING, subject, message);
    }

    /**
     * Adds an error.
     *
     * @param subject the schema component the error is about
     * @param message the description
     * @return this report
     */
    public Report error(String subject, String message) {
        return add(Level.ERROR, subject, message);
    }

    /**
     * Adds an entry.
     *
     * @param level   the severity
     * @param subject the schema component the entry is about
     * @param message the description
     * @return this report
     */
    public Report add(Level level, String subject, String message) {
        entries.add(new Entry(level, subject, message));
        return this;
    }

    /**
     * Returns the entries in the order in which they were added.
     *
     * @return an unmodifiable view of the entries
     */
    public List<Entry> getEntries() {
        return Collections.unmodifiableList(entries);
    }

    /**
     * Returns the number of entries with the given level.
     *
     * @param level the severity
     * @return the number of entries
     */
    public int count(Level level) {
        return (int) entries.stream().filter(entry -> entry.level() == level).count();
    }

    /**
     * Tells whether the report contains an error.
     *
     * @return {@code true} if an entry has the level {@link Level#ERROR}
     */
    public boolean hasErrors() {
        return entries.stream().anyMatch(entry -> entry.level() == Level.ERROR);
    }
}
