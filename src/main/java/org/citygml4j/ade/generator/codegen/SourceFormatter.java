/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright Claus Nagel <claus.nagel@gmail.com>
 */

package org.citygml4j.ade.generator.codegen;

import com.palantir.javapoet.JavaFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

// brings JavaPoet output in line with the citygml4j code style
public class SourceFormatter {
    private static final int MEMBER_INDENT = 4;
    private static final int CONTINUATION_INDENT = 8;

    private SourceFormatter() {
    }

    public static Path write(JavaFile file, Path outputDir) throws IOException {
        Path path = outputDir.resolve(path(file));
        Files.createDirectories(path.getParent());
        Files.writeString(path, format(file), StandardCharsets.UTF_8);
        return path;
    }

    // the path of the source file relative to the source folder, with / as separator
    public static String path(JavaFile file) {
        String name = file.typeSpec().name() + ".java";
        return file.packageName().isEmpty() ? name : file.packageName().replace('.', '/') + "/" + name;
    }

    public static String format(JavaFile file) {
        return format(file.toString());
    }

    public static String format(String source) {
        List<String> lines = new ArrayList<>(source.lines().toList());
        lines = joinWrappedLines(lines);
        lines = groupImports(lines);
        lines = removeBlankLinesBetweenFields(lines);
        lines = separateLeadingMethods(lines);
        return String.join("\n", lines) + "\n";
    }

    private static List<String> joinWrappedLines(List<String> lines) {
        List<String> result = new ArrayList<>();
        for (String line : lines) {
            if (!result.isEmpty() && !line.isBlank()) {
                String previous = result.getLast();
                String stripped = line.strip();
                if (indent(line) >= indent(previous) + CONTINUATION_INDENT
                        && (previous.endsWith("(") || previous.endsWith(",") || previous.endsWith(" throws")
                        || stripped.startsWith("throws "))) {
                    result.set(result.size() - 1, previous + (previous.endsWith("(") ? "" : " ") + stripped);
                    continue;
                } else if (stripped.equals(")") && previous.strip().startsWith("@")) {
                    // closing parenthesis of a wrapped annotation
                    result.set(result.size() - 1, previous + stripped);
                    continue;
                }
            }

            result.add(line);
        }

        return result;
    }

    private static List<String> groupImports(List<String> lines) {
        int first = -1, last = -1;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).startsWith("import ")) {
                if (first == -1) {
                    first = i;
                }

                last = i;
            } else if (first != -1 && !lines.get(i).isBlank()) {
                break;
            }
        }

        if (first == -1) {
            return lines;
        }

        List<String> other = new ArrayList<>();
        List<String> javax = new ArrayList<>();
        List<String> java = new ArrayList<>();
        List<String> statics = new ArrayList<>();
        for (String line : lines.subList(first, last + 1)) {
            if (line.isBlank()) {
                continue;
            } else if (line.startsWith("import static ")) {
                statics.add(line);
            } else if (line.startsWith("import javax.")) {
                javax.add(line);
            } else if (line.startsWith("import java.")) {
                java.add(line);
            } else {
                other.add(line);
            }
        }

        List<String> imports = new ArrayList<>();
        for (List<String> group : List.of(other, javax, java, statics)) {
            if (!group.isEmpty()) {
                if (!imports.isEmpty()) {
                    imports.add("");
                }

                imports.addAll(group.stream().sorted().toList());
            }
        }

        List<String> result = new ArrayList<>(lines.subList(0, first));
        result.addAll(imports);
        result.addAll(lines.subList(last + 1, lines.size()));
        return result;
    }

    private static List<String> removeBlankLinesBetweenFields(List<String> lines) {
        List<String> result = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line.isBlank() && i > 0 && i + 1 < lines.size()) {
                String previous = lines.get(i - 1);
                if (isMember(previous) && isMember(lines.get(i + 1))
                        && (isEnumConstant(previous) || isField(previous) && isField(declaration(lines, i + 1)))) {
                    continue;
                }
            }

            result.add(line);
        }

        return result;
    }

    private static List<String> separateLeadingMethods(List<String> lines) {
        List<String> result = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            result.add(line);
            if (indent(line) == 0 && line.endsWith("{") && i + 1 < lines.size() && isMember(lines.get(i + 1))) {
                String declaration = declaration(lines, i + 1);
                if (!isField(declaration) && !isEnumConstant(declaration) && !declaration.endsWith(";")) {
                    result.add("");
                }
            }
        }

        return result;
    }

    private static String declaration(List<String> lines, int index) {
        while (index < lines.size() && isMember(lines.get(index)) && lines.get(index).strip().startsWith("@")) {
            index++;
        }

        return index < lines.size() ? lines.get(index) : "";
    }

    private static boolean isMember(String line) {
        return !line.isBlank() && indent(line) == MEMBER_INDENT;
    }

    private static boolean isEnumConstant(String line) {
        return isMember(line) && line.endsWith(",");
    }

    private static boolean isField(String line) {
        String stripped = line.strip();
        return isMember(line) && stripped.endsWith(";") && !stripped.startsWith("@")
                && (!stripped.contains("(") || stripped.contains(" = "));
    }

    private static int indent(String line) {
        int indent = 0;
        while (indent < line.length() && line.charAt(indent) == ' ') {
            indent++;
        }

        return indent;
    }
}
