/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.model;

public record Multiplicity(int min, int max) {
    public static final int UNBOUNDED = -1;

    public Multiplicity {
        if (min < 0 || (max != UNBOUNDED && max < min)) {
            throw new IllegalArgumentException("Invalid multiplicity [" + min + ".." + max + "].");
        }
    }

    public boolean isMany() {
        return max == UNBOUNDED || max > 1;
    }
}
