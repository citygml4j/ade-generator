/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.binding;

import javax.lang.model.SourceVersion;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

public class JavaNames {
    private static final Set<String> PREPOSITIONS = Set.of("With", "Of", "By", "In", "On", "To", "For", "From", "At");
    private static final Pattern NEGATIVE_LOD = Pattern.compile("^(lod)-(?=\\d)", Pattern.CASE_INSENSITIVE);

    private JavaNames() {
    }

    // abstract CityGML 2.0 elements are named _X: the class is AbstractX, as for citygml4j's own classes
    public static String className(String name) {
        if (name.startsWith("_") && name.length() > 1) {
            String stripped = name.replaceFirst("^_+", "");
            name = stripped.startsWith("Abstract") ? stripped : "Abstract" + capitalize(stripped);
        }

        return capitalize(identifier(name));
    }

    // lod-1MultiSurface becomes lodMinus1MultiSurface, so that it differs from lod1MultiSurface
    public static String fieldName(String elementName, boolean list) {
        String name = identifier(NEGATIVE_LOD.matcher(elementName).replaceFirst("$1Minus"));
        if (name.equals("class")) {
            return "classifier";
        }

        name = decapitalize(name);
        if (list) {
            name = plural(name);
        }

        return SourceVersion.isKeyword(name) ? name + "Value" : name;
    }

    public static String plural(String name) {
        if (endsWithPreposition(name)) {
            return name;
        }

        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith("y") && lower.length() > 1 && !isVowel(lower.charAt(lower.length() - 2))) {
            return name.substring(0, name.length() - 1) + "ies";
        } else if (lower.endsWith("s") || lower.endsWith("x") || lower.endsWith("z")
                || lower.endsWith("ch") || lower.endsWith("sh")) {
            return name + "es";
        } else {
            return name + "s";
        }
    }

    public static String enumConstant(String value) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                if (Character.isUpperCase(c) && i > 0 && Character.isLowerCase(value.charAt(i - 1))
                        && !builder.isEmpty() && builder.charAt(builder.length() - 1) != '_') {
                    builder.append('_');
                }

                builder.append(Character.toUpperCase(c));
            } else if (!builder.isEmpty() && builder.charAt(builder.length() - 1) != '_') {
                builder.append('_');
            }
        }

        while (!builder.isEmpty() && builder.charAt(builder.length() - 1) == '_') {
            builder.setLength(builder.length() - 1);
        }

        String name = builder.toString();
        if (name.isEmpty() || !Character.isJavaIdentifierStart(name.charAt(0))) {
            name = "VALUE_" + name;
        }

        return name;
    }

    public static String capitalize(String name) {
        return name.isEmpty() ? name : Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    static String decapitalize(String name) {
        return name.isEmpty() ? name : Character.toLowerCase(name.charAt(0)) + name.substring(1);
    }

    static String identifier(String name) {
        StringBuilder builder = new StringBuilder();
        boolean upper = false;
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (Character.isJavaIdentifierPart(c) && c != '$') {
                builder.append(upper ? Character.toUpperCase(c) : c);
                upper = false;
            } else {
                upper = !builder.isEmpty();
            }
        }

        if (builder.isEmpty() || !Character.isJavaIdentifierStart(builder.charAt(0))) {
            builder.insert(0, '_');
        }

        return builder.toString();
    }

    private static boolean endsWithPreposition(String name) {
        for (int i = name.length() - 1; i > 0; i--) {
            if (Character.isUpperCase(name.charAt(i))) {
                return PREPOSITIONS.contains(name.substring(i));
            }
        }

        return false;
    }

    private static boolean isVowel(char c) {
        return "aeiou".indexOf(c) != -1;
    }
}
