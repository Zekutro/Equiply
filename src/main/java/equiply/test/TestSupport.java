package equiply.test;

/**
 * Minimal pass/fail helper shared by all test classes (no JUnit needed).
 * check() prints PASS/FAIL lines and counts them; summary() prints the
 * totals and returns the number of failures.
 */
public class TestSupport {

    private static int passed = 0;
    private static int failed = 0;

    public static void reset() {
        passed = 0;
        failed = 0;
    }

    public static void section(String title) {
        System.out.println("\n==== " + title + " ====");
    }

    public static void check(String description, boolean condition) {
        if (condition) {
            passed++;
            System.out.println("PASS - " + description);
        } else {
            failed++;
            System.out.println("FAIL - " + description);
        }
    }

    public static int summary() {
        System.out.println("\n==== SUMMARY ====");
        System.out.println("Passed: " + passed + "  Failed: " + failed);
        return failed;
    }
}
