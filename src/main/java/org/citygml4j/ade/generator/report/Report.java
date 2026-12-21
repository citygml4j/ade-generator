/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.report;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class Report {
    private final List<Entry> entries = new ArrayList<>();

    public enum Level {
        NOTE,
        WARNING,
        ERROR
    }

    public record Entry(Level level, String subject, String message) {
    }

    public Report note(String subject, String message) {
        return add(Level.NOTE, subject, message);
    }

    public Report warning(String subject, String message) {
        return add(Level.WARNING, subject, message);
    }

    public Report error(String subject, String message) {
        return add(Level.ERROR, subject, message);
    }

    public Report add(Level level, String subject, String message) {
        entries.add(new Entry(level, subject, message));
        return this;
    }

    public List<Entry> getEntries() {
        return Collections.unmodifiableList(entries);
    }

    public boolean hasErrors() {
        return entries.stream().anyMatch(entry -> entry.level() == Level.ERROR);
    }
}
