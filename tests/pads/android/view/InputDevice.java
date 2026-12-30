// SPDX-License-Identifier: GPL-3.0-or-later
package android.view;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public class InputDevice {
    public static final int SOURCE_JOYSTICK = 0x01000010;
    private static final Map<Integer, InputDevice> devices = new TreeMap<>();
    private final int id, vendor, product;
    private final String name;
    private final Set<Integer> buttons = new HashSet<>();
    private final Map<Integer, MotionRange> ranges = new HashMap<>();

    public static void connect(InputDevice... pads) {
        devices.clear();
        for (InputDevice pad : pads) devices.put(pad.id, pad);
    }
    public static InputDevice getDevice(int id) { return devices.get(id); }
    public static int[] getDeviceIds() {
        return devices.keySet().stream().mapToInt(id -> id).toArray();
    }

    public InputDevice(int id, String name, int vendor, int product, int... keys) {
        this.id = id;
        this.name = name;
        this.vendor = vendor;
        this.product = product;
        for (int key : keys) buttons.add(key);
    }
    public int getVendorId() { return vendor; }
    public int getProductId() { return product; }
    public String getName() { return name; }
    public int getSources() { return ranges.isEmpty() ? 0x401 : 0x01000511; }
    public boolean[] hasKeys(int... keys) {
        boolean[] result = new boolean[keys.length];
        for (int i = 0; i < keys.length; ++i) result[i] = buttons.contains(keys[i]);
        return result;
    }

    public static class MotionRange {
        private final float flat;
        MotionRange(float flat) { this.flat = flat; }
        public float getFlat() { return flat; }
    }
    public InputDevice axes(float flat, int... axes) {
        for (int axis : axes) ranges.put(axis, new MotionRange(flat));
        return this;
    }
    public MotionRange getMotionRange(int axis, int source) {
        return source == SOURCE_JOYSTICK ? ranges.get(axis) : null;
    }
}
