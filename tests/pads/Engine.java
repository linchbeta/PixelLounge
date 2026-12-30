// SPDX-License-Identifier: GPL-3.0-or-later
package local.brick.player;

/** The test supplies the physical gamepads that the Android activity has already filtered. */
final class Engine {
    static int[] padIds() { return android.view.InputDevice.getDeviceIds(); }
}
