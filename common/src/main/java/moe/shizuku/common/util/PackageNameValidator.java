package moe.shizuku.common.util;

import java.util.regex.Pattern;

/**
 * Validates Android package names before passing them to privileged shell commands.
 */
public final class PackageNameValidator {

    private static final Pattern PATTERN = Pattern.compile("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)*$");

    private PackageNameValidator() {
    }

    public static boolean isValid(String value) {
        return value != null && !value.isEmpty() && value.length() <= 255 && PATTERN.matcher(value).matches();
    }
}
