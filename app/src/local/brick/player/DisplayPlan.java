package local.brick.player;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** RetroArch 1.22.2 display configuration. Values are unquoted. */
public final class DisplayPlan {
    private DisplayPlan() {}

    private static final int SMART = 0, FULL = 1, ORIGINAL = 2, CRT = 3, PIXEL = 4;

    // Width of the opening in each 1920 x 1080 bezel, matching display/profiles.
    private static int opening(String code) {
        switch (code) {
            case "vertical": return 810;
            case "gb": case "gbc": return 1200;
            case "gba": return 1620;
            case "fc": case "md": return 1411;
            case "ms": return 1646;
            case "pce": return 1152;
            case "gg": case "sfc": case "fbneo": return 1440;
            default: return 0;
        }
    }

    public static Map<String, String> config(int mode, String code, int width, int height,
                                              String bezelDir) {
        String system = code == null ? "" : code.trim().toLowerCase(Locale.ROOT);
        int aperture = opening(system);
        boolean widescreen = width > 0 && height > 0 && width * 9L == height * 16L;
        boolean bezel = (mode == SMART || mode == CRT) && widescreen && aperture > 0
                && bezelDir != null && (bezelDir.startsWith("/") || new java.io.File(bezelDir).isAbsolute());
        if (mode < SMART || mode > PIXEL || ((mode == SMART || mode == CRT) && !bezel)) {
            mode = ORIGINAL;
        }
        boolean pixel = mode == PIXEL;
        boolean full = mode == FULL;
        // Only these three profiles pin the aspect ratio across core resolution switches.
        boolean fixed = bezel && ("md".equals(system) || "ms".equals(system) || "pce".equals(system));
        String preset = "";
        if (bezel) {
            preset = bezelDir + (bezelDir.endsWith("/") ? "" : "/")
                    + (mode == CRT ? "crt-" : "smart-") + system + ".cfg";
        }
        int w = Math.max(1, width);
        int h = Math.max(1, height);
        int refWidth = bezel ? aperture : 1440;
        int viewW = full ? w : (int) Math.min(w, (h * (long) refWidth + 540L) / 1080L);
        int viewH = full ? h : (int) Math.min(h, (w * 1080L + refWidth / 2) / refWidth);
        Map<String, String> cfg = new LinkedHashMap<>();
        // 1 = 16:9, 20 = configured, 21 = square pixels, 22 = core, 24 = display.
        cfg.put("aspect_ratio_index", full ? (widescreen ? "1" : "24")
                : pixel ? "21" : fixed ? "20" : "22");
        cfg.put("video_aspect_ratio", fixed
                ? String.format(Locale.ROOT, "%.8f", aperture / 1080.0) : "1.333300");
        cfg.put("video_aspect_ratio_auto", "false");
        cfg.put("video_force_aspect", "true");
        cfg.put("video_scale_integer", Boolean.toString(pixel));
        cfg.put("video_scale_integer_axis", pixel ? "1" : "0");
        cfg.put("video_scale_integer_scaling", "0");
        cfg.put("video_allow_rotate", "true");
        cfg.put("video_rotation", "0");
        cfg.put("video_crop_overscan", "true");
        cfg.put("video_smooth", "false");
        cfg.put("video_filter_enable", "false");
        cfg.put("video_shader_enable", "false");
        cfg.put("custom_viewport_width", Integer.toString(viewW));
        cfg.put("custom_viewport_height", Integer.toString(viewH));
        cfg.put("custom_viewport_x", Integer.toString((w - viewW) / 2));
        cfg.put("custom_viewport_y", Integer.toString((h - viewH) / 2));
        cfg.put("video_viewport_bias_x", "0.500000");
        cfg.put("video_viewport_bias_y", "0.500000");
        cfg.put("video_viewport_bias_portrait_x", "0.500000");
        cfg.put("video_viewport_bias_portrait_y", "0.500000");
        cfg.put("input_overlay", preset);
        cfg.put("input_overlay_enable", Boolean.toString(bezel));
        cfg.put("input_overlay_enable_autopreferred", "false");
        cfg.put("input_overlay_auto_rotate", Boolean.toString(!bezel));
        cfg.put("input_overlay_auto_scale", Boolean.toString(!bezel));
        cfg.put("input_overlay_hide_when_gamepad_connected", "false");
        cfg.put("input_overlay_hide_in_menu", "true");
        cfg.put("input_overlay_behind_menu", "false");
        cfg.put("input_overlay_opacity", bezel ? "1.000000" : "0.700000");
        cfg.put("input_overlay_pointer_enable", Boolean.toString(!bezel));
        cfg.put("input_overlay_show_inputs", bezel ? "0" : "1");
        cfg.put("input_overlay_show_mouse_cursor", "false");
        for (String orientation : new String[] {"landscape", "portrait"}) {
            cfg.put("input_overlay_scale_" + orientation, "1.000000");
            cfg.put("input_overlay_aspect_adjust_" + orientation, "0.000000");
            for (String axis : new String[] {"x", "y"}) {
                cfg.put("input_overlay_" + axis + "_offset_" + orientation, "0.000000");
                cfg.put("input_overlay_" + axis + "_separation_" + orientation, "0.000000");
            }
        }
        return cfg;
    }
}
