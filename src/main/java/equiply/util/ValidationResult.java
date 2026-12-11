package equiply.util;

/**
 * Small helper returned by the service classes to report the outcome of
 * a validation check without needing to throw/catch exceptions for
 * ordinary, expected input problems. Controllers use it like this:
 *
 *   ValidationResult result = someService.validate(...);
 *   if (!result.isValid()) {
 *       messageLabel.setText(result.getMessage());
 *       return;
 *   }
 */
public class ValidationResult {

    private final boolean valid;
    private final String message;

    private ValidationResult(boolean valid, String message) {
        this.valid = valid;
        this.message = message;
    }

    public static ValidationResult ok() {
        return new ValidationResult(true, "");
    }

    // A successful result that also carries a short message the controller
    // can show (e.g. "Reverted RS001 back to Pending").
    public static ValidationResult ok(String message) {
        return new ValidationResult(true, message);
    }

    public static ValidationResult error(String message) {
        return new ValidationResult(false, message);
    }

    public boolean isValid() { return valid; }

    public String getMessage() { return message; }
}
