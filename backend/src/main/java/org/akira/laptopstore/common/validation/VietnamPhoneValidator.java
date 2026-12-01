package org.akira.laptopstore.common.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.regex.Pattern;

public class VietnamPhoneValidator implements ConstraintValidator<ValidVietnamPhone, String> {

    private static final Pattern ALLOWED_CHARS = Pattern.compile("^\\+?[0-9\\s.-]+$");
    private static final Pattern VIETNAM_MOBILE = Pattern.compile("^(?:0|\\+84|84)[35789][0-9]{8}$");

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null || value.isBlank()) {
            return true;
        }
        return isValid(value);
    }

    public static boolean isValid(String raw) {
        if (raw == null || raw.isBlank()) {
            return false;
        }
        String trimmed = raw.trim();
        if (trimmed.length() > 20 || !ALLOWED_CHARS.matcher(trimmed).matches()) {
            return false;
        }
        String compact = trimmed.replaceAll("[\\s.-]", "");
        return VIETNAM_MOBILE.matcher(compact).matches();
    }

    public static String normalize(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        String compact = trimmed.replaceAll("[\\s.-]", "");
        if (compact.startsWith("+84")) {
            return "0" + compact.substring(3);
        }
        if (compact.startsWith("84") && compact.length() == 11) {
            return "0" + compact.substring(2);
        }
        return compact;
    }
}
