package net.aquiferic.diversitycore.util;

import java.util.HexFormat;
import java.util.Objects;

/** Color operations on packed, straight-alpha {@code 0xAARRGGBB} values in sRGB. */
public final class Chroma {
    private Chroma() {}

    public static enum BlendMode {
        NORMAL, MULTIPLY, SCREEN, OVERLAY, HARD_LIGHT, SOFT_LIGHT,
        DARKEN, LIGHTEN, COLOR_DODGE, COLOR_BURN, DIFFERENCE, EXCLUSION, ADD, SUBTRACT
    }

    /** An immutable color with 8-bit channels and a packed ARGB representation. */
    public record Color(int argb) {
        public int alpha() {
            return argb >>> 24;
        }

        public int red() {
            return (argb >>> 16) & 0xFF;
        }

        public int green() {
            return (argb >>> 8) & 0xFF;
        }

        public int blue() {
            return argb & 0xFF;
        }

        /** HSV hue in degrees [0, 360), or zero for an achromatic color. */
        public double hue() {
            int r = red(), g = green(), b = blue();
            int max = Math.max(r, Math.max(g, b));
            double range = max - Math.min(r, Math.min(g, b));
            if (range == 0) return 0;
            double sector = max == r ? (g - b) / range
                    : max == g ? 2 + (b - r) / range : 4 + (r - g) / range;
            return (sector < 0 ? sector + 6 : sector) * 60;
        }

        /** HSV saturation in [0, 1]. */
        public double saturation() {
            int max = Math.max(red(), Math.max(green(), blue()));
            int min = Math.min(red(), Math.min(green(), blue()));
            return max == 0 ? 0 : (max - min) / (double) max;
        }

        /** HSV brightness in [0, 1]. */
        public double value() {
            return Math.max(red(), Math.max(green(), blue())) / 255.0;
        }

        /** Replaces HSV while keeping alpha. Hue wraps in degrees, saturation and value clamp to [0, 1]. */
        public Color withHsv(double hue, double saturation, double value) {
            if (!Double.isFinite(hue)) throw new IllegalArgumentException("Hue must be finite");
            double h = (hue % 360 + 360) % 360 / 60;
            double v = clamp(value);
            double c = v * clamp(saturation);
            double x = c * (1 - Math.abs(h % 2 - 1));
            double m = v - c;
            double a = alpha() / 255.0;
            return new Color(switch ((int) h) {
                case 0 -> pack(a, v, x + m, m);
                case 1 -> pack(a, x + m, v, m);
                case 2 -> pack(a, m, v, x + m);
                case 3 -> pack(a, m, x + m, v);
                case 4 -> pack(a, x + m, m, v);
                default -> pack(a, v, m, x + m);
            });
        }

        public Color shiftHue(double degrees) {
            return withHsv(hue() + degrees, saturation(), value());
        }

        public Color mix(Color to, double amount) {
            return new Color(Chroma.mix(argb, to.argb, amount));
        }

        public Color lighten(double amount) {
            return new Color(Chroma.lighten(argb, amount));
        }

        public Color darken(double amount) {
            return new Color(Chroma.darken(argb, amount));
        }

        /** Uses this color as the backdrop. */
        public Color blend(Color source, BlendMode mode) {
            return blend(source, mode, 1.0);
        }

        /** Uses this color as the backdrop and scales the source alpha by opacity. */
        public Color blend(Color source, BlendMode mode, double opacity) {
            return new Color(Chroma.blend(argb, source.argb, mode, opacity));
        }
    }

    /** Wraps a packed ARGB integer, preserving all 32 bits including alpha. */
    public static Color parse(int argb) {
        return new Color(argb);
    }

    /** Accepts signed or unsigned 32-bit packed ARGB values. */
    public static Color parse(long argb) {
        if (argb < Integer.MIN_VALUE || argb > 0xFFFFFFFFL) {
            throw new IllegalArgumentException("Color number must fit in 32 bits: " + argb);
        }
        return parse((int) argb);
    }

    /**
     * Parses CSS hex colors (#RGB, #RGBA, #RRGGBB, #RRGGBBAA) or Java-style
     * hex colors (0xRRGGBB, 0xAARRGGBB). RGB strings default to opaque.
     *
     * @throws IllegalArgumentException if the string is not in a supported format
     */
    public static Color parse(String color) {
        String value = color.strip();
        if (value.startsWith("#")) {
            String hex = value.substring(1);
            if (hex.length() == 3 || hex.length() == 4) {
                StringBuilder expanded = new StringBuilder(hex.length() * 2);
                for (int i = 0; i < hex.length(); i++) {
                    char digit = hex.charAt(i);
                    expanded.append(digit).append(digit);
                }
                hex = expanded.toString();
            }
            if (hex.length() == 6) {
                return parse(0xFF000000 | HexFormat.fromHexDigits(hex));
            }
            if (hex.length() == 8) {
                return parse(Integer.rotateRight(HexFormat.fromHexDigits(hex), 8));
            }
        } else if (value.startsWith("0x") || value.startsWith("0X")) {
            String hex = value.substring(2);
            if (hex.length() == 6) {
                return parse(0xFF000000 | HexFormat.fromHexDigits(hex));
            }
            if (hex.length() == 8) {
                return parse(HexFormat.fromHexDigits(hex));
            }
        }
        throw new IllegalArgumentException("Invalid hex color: " + color);
    }

    /** Interpolates all four channels independently. Amounts outside [0, 1] are clamped. */
    public static int mix(int from, int to, double amount) {
        double weight = clamp(amount);
        return pack(
                lerp(channel(from, 24), channel(to, 24), weight),
                lerp(channel(from, 16), channel(to, 16), weight),
                lerp(channel(from, 8), channel(to, 8), weight),
                lerp(channel(from, 0), channel(to, 0), weight));
    }

    /** Rotates HSV hue in degrees, preserving alpha, saturation and brightness. */
    public static int shiftHue(int color, double degrees) {
        return parse(color).shiftHue(degrees).argb();
    }

    /** Moves RGB toward white by the given fraction, preserving alpha. */
    public static int lighten(int color, double amount) {
        return mix(color, color | 0x00FFFFFF, amount);
    }

    /** Moves RGB toward black by the given fraction, preserving alpha. */
    public static int darken(int color, double amount) {
        return mix(color, color & 0xFF000000, amount);
    }

    /** Composites the source over the backdrop using the source's full alpha. */
    public static int blend(int backdrop, int source, BlendMode mode) {
        return blend(backdrop, source, mode, 1.0);
    }

    /** Composites the source over the backdrop, scaling source alpha by the clamped opacity. */
    public static int blend(int backdrop, int source, BlendMode mode, double opacity) {
        Objects.requireNonNull(mode, "mode");
        double sourceAlpha = channel(source, 24) * clamp(opacity);
        if (sourceAlpha == 0.0) {
            return backdrop;
        }

        double backdropAlpha = channel(backdrop, 24);
        double backdropWeight = backdropAlpha * (1.0 - sourceAlpha);
        double alpha = sourceAlpha + backdropWeight;
        double sourceWeight = sourceAlpha / alpha;
        backdropWeight /= alpha;
        return pack(alpha,
                composite(channel(backdrop, 16), channel(source, 16), mode, backdropAlpha, sourceWeight, backdropWeight),
                composite(channel(backdrop, 8), channel(source, 8), mode, backdropAlpha, sourceWeight, backdropWeight),
                composite(channel(backdrop, 0), channel(source, 0), mode, backdropAlpha, sourceWeight, backdropWeight));
    }

    private static double composite(double backdrop, double source, BlendMode mode,
                                    double backdropAlpha, double sourceWeight, double backdropWeight) {
        // The blend mode applies only where both colors contribute coverage.
        double blendedSource = lerp(source, blendChannel(backdrop, source, mode), backdropAlpha);
        return sourceWeight * blendedSource + backdropWeight * backdrop;
    }

    private static double blendChannel(double backdrop, double source, BlendMode mode) {
        return switch (mode) {
            case NORMAL -> source;
            case MULTIPLY -> backdrop * source;
            case SCREEN -> 1.0 - (1.0 - backdrop) * (1.0 - source);
            case OVERLAY -> hardLight(source, backdrop);
            case HARD_LIGHT -> hardLight(backdrop, source);
            case SOFT_LIGHT -> softLight(backdrop, source);
            case DARKEN -> Math.min(backdrop, source);
            case LIGHTEN -> Math.max(backdrop, source);
            case COLOR_DODGE -> backdrop == 0.0 ? 0.0 : Math.min(1.0, backdrop / (1.0 - source));
            case COLOR_BURN -> backdrop == 1.0 ? 1.0 : 1.0 - Math.min(1.0, (1.0 - backdrop) / source);
            case DIFFERENCE -> Math.abs(backdrop - source);
            case EXCLUSION -> backdrop + source - 2.0 * backdrop * source;
            case ADD -> Math.min(1.0, backdrop + source);
            case SUBTRACT -> Math.max(0.0, backdrop - source);
        };
    }

    private static double hardLight(double backdrop, double source) {
        return source <= 0.5 ? 2.0 * backdrop * source : 1.0 - 2.0 * (1.0 - backdrop) * (1.0 - source);
    }

    private static double softLight(double backdrop, double source) {
        if (source <= 0.5) {
            return backdrop - (1.0 - 2.0 * source) * backdrop * (1.0 - backdrop);
        }
        double curve = backdrop <= 0.25
                ? ((16.0 * backdrop - 12.0) * backdrop + 4.0) * backdrop
                : Math.sqrt(backdrop);
        return backdrop + (2.0 * source - 1.0) * (curve - backdrop);
    }

    private static double lerp(double from, double to, double amount) {
        return from + (to - from) * amount;
    }

    private static double clamp(double value) {
        return value > 0.0 ? Math.min(1.0, value) : 0.0;
    }

    private static double channel(int color, int shift) {
        return ((color >>> shift) & 0xFF) / 255.0;
    }

    private static int pack(double alpha, double red, double green, double blue) {
        return (int) Math.round(alpha * 255.0) << 24
                | (int) Math.round(red * 255.0) << 16
                | (int) Math.round(green * 255.0) << 8
                | (int) Math.round(blue * 255.0);
    }
}
