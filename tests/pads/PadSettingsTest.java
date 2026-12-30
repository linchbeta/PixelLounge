// SPDX-License-Identifier: GPL-3.0-or-later
package local.brick.player;

import android.content.Context;
import android.view.InputDevice;
import java.util.Arrays;

public final class PadSettingsTest {
    // The JNI reader expects a three-word header and two fixed-width player records.
    private static final int STRIDE = 26, P1 = 3, P2 = P1 + STRIDE;
    private static final int STICK = 1, HAT = 2, TRIGGERS = 4, PEDALS = 8,
            BACK = 16, MANUAL = 32, RIGHT = 64, XBOX_CAPS = STICK | HAT | PEDALS | RIGHT;
    private static final int ONE = 0x0B20, SERIES = 0x0B13;
    private static final InputDevice old = xbox(18, ONE), modern = xbox(3, SERIES);
    private static final InputDevice sony = new InputDevice(11, "Wireless Controller", 0x54C, 0xCE6,
            4, 96, 97, 99, 100, 102, 103, 104, 105, 106, 107, 108, 109)
            .axes(.04f, 0, 1).axes(0, 11, 14, 15, 16, 17, 18);
    private static final String[] CORES = {"fceumm", "mgba", "geargrafx", "unknown"};
    private static int checks;
    private final Context context = new Context();

    private static InputDevice xbox(int id, int product) {
        return new InputDevice(id, "Xbox Wireless Controller", 0x45E, product,
                96, 97, 99, 100, 102, 103, 106, 107, 108, 109)
                .axes(.06f, 0).axes(.09f, 1).axes(0, 11, 14, 15, 16, 22, 23);
    }
    private static void check(boolean ok, String why) {
        if (!ok) throw new AssertionError(why);
        ++checks;
    }
    private static void match(String tag, int[] actual, int... expected) {
        check(Arrays.equals(actual, expected), tag + " expected " + Arrays.toString(expected)
                + " got " + Arrays.toString(actual));
    }
    private static void fields(int[] plan, int offset, int... expected) {
        match("JNI offset " + offset, Arrays.copyOfRange(plan, offset, offset + expected.length), expected);
    }
    private void order(int... expected) { match("player order", PadSettings.order(context), expected); }
    private PadSettings read(InputDevice d) { return new PadSettings(context, d); }
    private int[] plan(String core, boolean shared, boolean shortcuts) {
        int[] ids = PadSettings.order(context), original = ids.clone();
        int[] result = PadSettings.snapshot(context, ids, shared, shortcuts, core);
        match("snapshot changed player order", ids, original);
        check(result.length == 3 + 2 * STRIDE, "JNI plan length");
        return result;
    }
    private static void defaults(PadSettings p) {
        check(p.mode == 0 && p.deadzone == 0 && p.axisX == 0 && p.axisY == 1
                && !p.invertX && !p.invertY, "default axes");
        int[] automatic = new int[16];
        Arrays.fill(automatic, -1);
        match("default bindings", p.keys, automatic);
    }

    private void routing() {
        InputDevice.connect();
        order();
        fields(plan("fceumm", true, true), 0, -1, -1, 0);
        InputDevice.connect(modern);
        order(3);
        fields(plan("fceumm", true, false), 0, 3, -1, 0);
        fields(plan("fceumm", true, true), 0, 3, -1, 2);
        InputDevice.connect(modern, old);
        order(18, 3);
        fields(plan("fceumm", false, false), 0, 18, 3, 0);
        fields(plan("fceumm", false, true), 0, 18, 3, 0);
        fields(plan("fceumm", true, false), 0, 18, 3, 1);
        for (String core : CORES) {
            int[] data = plan(core, true, true);
            fields(data, 0, 18, 3, 3);
            int mode = core.equals("unknown") ? 2 : 1;
            for (int offset : new int[]{P1, P2}) {
                fields(data, offset, mode, 9, 0, 1, 0, XBOX_CAPS);
                fields(data, offset + 6, read(offset == P1 ? old : modern).keys);
                fields(data, offset + 22, 0xCF0F, 0x45E, offset == P1 ? ONE : SERIES, 0x01000511);
            }
        }
        int[] stale = PadSettings.order(context);
        InputDevice.connect();
        fields(PadSettings.snapshot(context, stale, true, true, "fceumm"), 0, -1, -1, 0);
    }

    private void calibrationAndReconnect() {
        InputDevice.connect(old, modern);
        PadSettings edit = read(modern);
        edit.mode = 1;
        edit.deadzone = 17;
        edit.axisX = 14;
        edit.axisY = 11;
        edit.invertY = true;
        edit.keys[0] = 97;
        edit.keys[8] = 96;
        edit.keys[2] = 103;
        edit.keys[15] = 109;
        defaults(read(modern)); // The draft must not change stored settings.
        edit.save();
        defaults(read(old));
        defaults(read(sony));
        int[] data = plan("unknown", false, false);
        fields(data, P1, 2, 9, 0, 1, 0, XBOX_CAPS);
        fields(data, P2, 1, 17, 3, 2, 2, XBOX_CAPS | MANUAL);
        fields(data, P2 + 6, edit.keys);
        read(modern).prefer(true);
        order(3, 18);
        read(old).prefer(false);
        order(3, 18);
        InputDevice.connect(old);
        order(18);
        fields(plan("mgba", true, false), 0, 18, -1, 0);

        InputDevice again = xbox(42, SERIES);
        InputDevice.connect(old, again);
        order(42, 18);
        check(read(again).preferred(), "preference lost after device ID change");
        data = plan("unknown", true, true);
        fields(data, 0, 42, 18, 3);
        fields(data, P1, 1, 17, 3, 2, 2, XBOX_CAPS | MANUAL);
        fields(data, P1 + 6, edit.keys);
        fields(data, P2, 2, 9, 0, 1, 0, XBOX_CAPS);
        read(again).reset();
        defaults(read(again));
        order(42, 18);
        read(again).prefer(false);
        order(18, 42);
        InputDevice.connect(again, xbox(5, SERIES));
        order(5, 42);
    }

    private void mixedDevices() {
        InputDevice.connect(sony, modern);
        order(11, 3);
        int[] data = plan("fceumm", false, false);
        int caps = STICK | HAT | TRIGGERS | BACK | RIGHT;
        fields(data, P1, 1, 4, 0, 1, 0, caps);
        fields(data, P1 + 22, 0xFF0F, 0x54C, 0xCE6, 0x01000511);
        PadSettings custom = read(sony);
        custom.mode = 2;
        custom.invertX = true;
        custom.deadzone = 45;
        custom.save();
        custom.prefer(true);
        InputDevice.connect(old, modern, sony);
        order(11, 18, 3);
        fields(plan("fceumm", true, false), P1, 2, 45, 0, 1, 1, caps | MANUAL);
        read(old).prefer(true);
        order(18, 3, 11);
        check(!read(sony).preferred(), "priority was not replaced");

        InputDevice basic = new InputDevice(8, "BT Pad", 0, 0, 96, 97, 19, 20, 21, 22, 108);
        InputDevice other = new InputDevice(7, "USB Arcade Stick", 0, 0, 96, 97, 99, 100);
        InputDevice.connect(basic, other);
        order(7, 8);
        fields(plan("fceumm", true, false), P2, 2, 0, 0, 1, 0, 0);
        PadSettings generic = read(basic);
        generic.keys[0] = 97;
        generic.invertY = true;
        generic.axisX = 11;
        generic.save();
        generic.prefer(true);
        order(8, 7);
        defaults(read(other));
        fields(plan("fceumm", true, false), P1, 2, 0, 0, 1, 0, 0, 97);
        InputDevice replacement = new InputDevice(51, "BT Pad", 0, 0, 96, 97, 108);
        InputDevice.connect(replacement, other);
        order(51, 7);
        check(read(replacement).keys[0] == 97, "generic model lost after reconnect");
        read(replacement).reset();
        defaults(read(basic));
        InputDevice.connect(new InputDevice(21, "Gamepad", 1, 2, 96, 97).axes(.61f, 0, 1));
        fields(plan("fceumm", false, false), P1, 1, 30, 0, 1, 0, STICK);
    }

    private static void layout() {
        for (InputDevice d : new InputDevice[]{old, modern, sony}) {
            boolean xbox = PadLayout.isXbox(d.getVendorId(), d.getProductId());
            check(xbox == (d != sony), "Xbox model detection");
            for (String core : CORES) for (boolean enabled : new boolean[]{false, true}) {
                PadLayout layout = new PadLayout(core, xbox, enabled);
                boolean letters = xbox && enabled && (core.equals("fceumm") || core.equals("mgba"));
                String expected = letters ? "autoconfig-xbox-labels" : "autoconfig";
                check(layout.directory().equals(expected), "wrong layout for " + core);
            }
        }
    }

    public static void main(String[] args) {
        layout();
        new PadSettingsTest().routing();
        new PadSettingsTest().calibrationAndReconnect();
        new PadSettingsTest().mixedDevices();
        System.out.println("PASS " + checks + " routing, layout, calibration, mapping and reconnect checks");
    }
}
