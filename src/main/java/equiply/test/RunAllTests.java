package equiply.test;

/**
 * Runs every test class in one go and prints a combined summary.
 * Usage:  java -cp out equiply.test.RunAllTests
 * Exit code is 0 when everything passes, 1 otherwise.
 */
public class RunAllTests {

    public static void main(String[] args) {
        TestSupport.reset();
        DataStructureDemoTest.run();
        DataStoreLookupTest.run();
        EquipmentServiceTest.run();
        AvailabilityServiceTest.run();
        ReservationServiceTest.run();
        PrioritySchedulingTest.run();
        BorrowingServiceTest.run();
        NotificationServiceTest.run();
        WorkflowTest.run();
        Phase2EquipmentTest.run();
        Phase2ReservationTest.run();
        Phase2QrTest.run();
        Phase2MaintenanceTest.run();
        Phase2NotificationReportTest.run();
        DatabaseTest.run();
        System.exit(TestSupport.summary() == 0 ? 0 : 1);
    }
}
