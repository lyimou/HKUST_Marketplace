package com.hkust.marketplace.utils;

/**
 * Validates passwords for Marketplace registration and profile updates.
 *
 * <p>A password must contain at least eight characters, including at least one
 * uppercase letter, one lowercase letter and one digit. Character categories
 * follow {@link Character}; symbols are allowed but are not required. Passwords
 * are checked as entered, without trimming or changing their case.
 *
 * <p>This class has no UI or database dependencies and can be tested directly
 * with JUnit 5. Validation returns {@code "OK"} on success or the first error
 * message, checking empty input, length, character categories, then confirmation.
 */
public final class PasswordValidator {

    private PasswordValidator() {
        // Utility class: call the static validation methods directly.
    }

    /**
     * Checks password strength. Null and empty passwords are invalid.
     *
     * @param password the password to check
     * @return {@code "OK"} or a user-facing error message
     */
    public static String validate(String password) {
        if (password == null || password.isEmpty()) {
            return "Password cannot be empty.";
        }
        if (password.length() < 8) {
            return "Password must be at least 8 characters.";
        }

        boolean hasUpper = password.chars().anyMatch(Character::isUpperCase);
        boolean hasLower = password.chars().anyMatch(Character::isLowerCase);
        boolean hasDigit = password.chars().anyMatch(Character::isDigit);
        if (!hasUpper || !hasLower || !hasDigit) {
            return "Password should contain uppercase, lowercase and a digit.";
        }
        return "OK";
    }

    /**
     * Checks password strength, then checks that confirmation matches exactly.
     * Null confirmation is treated as a mismatch.
     *
     * @param password the password to check
     * @param confirmation the repeated password
     * @return {@code "OK"} or a user-facing error message
     */
    public static String validate(String password, String confirmation) {
        String result = validate(password);
        if (!"OK".equals(result)) {
            return result;
        }
        if (!password.equals(confirmation)) {
            return "Passwords do not match.";
        }
        return "OK";
    }
}
