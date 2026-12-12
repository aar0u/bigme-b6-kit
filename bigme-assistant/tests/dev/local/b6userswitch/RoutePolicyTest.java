package dev.local.b6userswitch;

public final class RoutePolicyTest {
    public static void main(String[] args) {
        if (SwitchRoute.target(0) != 10 || SwitchRoute.target(10) != 0
                || SwitchRoute.target(11) != -1 || SwitchRoute.target(-1) != -1) {
            throw new AssertionError("Unexpected owner or child route");
        }
        if (!SwitchRoute.ownsTask(10, 10) || !SwitchRoute.ownsTask(0, 0)
                || SwitchRoute.ownsTask(10, 0) || SwitchRoute.ownsTask(0, 10)
                || SwitchRoute.ownsTask(11, 11)) {
            throw new AssertionError("Unexpected task access across users");
        }
        System.out.println("PASS: account switch and task scope");
    }
}
