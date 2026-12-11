package dev.local.b6userswitch;

public final class RoutePolicyTest {
    public static void main(String[] args) {
        String toOwner = "dev.local.b6userswitch.ToOwner";
        String toChild = "dev.local.b6userswitch.ToChild";
        expect(0, toChild, 10);
        expect(10, toOwner, 0);
        expect(0, toOwner, -1);
        expect(10, toChild, -1);
        expect(11, toOwner, -1);
        expect(11, toChild, -1);
        expect(10, "dev.local.b6userswitch.MainActivity", -1);
        expect(10, toOwner + ".extra", -1);
        expect(10, null, -1);
        System.out.println("PASS: account shortcut routes");
    }

    private static void expect(int user, String component, int target) {
        if (SwitchRoute.target(user, component) != target) {
            throw new AssertionError("Unexpected route for user " + user + ": " + component);
        }
    }
}
