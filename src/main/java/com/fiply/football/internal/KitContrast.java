package com.fiply.football.internal;

import com.fiply.football.FixtureLineups;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class KitContrast {

    private static final Pattern HEX = Pattern.compile("^#?([0-9a-fA-F]{6})$");
    private static final Rgb SURFACE = parse("#17171C");
    private static final List<Lab> AVOIDED = List.of(toOklab(parse("#C2C4CE")));
    private static final double MIN_CONTRAST = 3;
    private static final double DISTINCT_DELTA_E = 0.1;
    private static final double CLEARLY_DISTINCT_DELTA_E = 0.2;
    private static final double LIGHTNESS_STEP = 0.002;

    private KitContrast() {
    }

    static boolean distinct(FixtureLineups.Kit home, FixtureLineups.Kit away) {
        Rgb homeShirt = parse(outfield(home, true));
        Rgb awayShirt = parse(outfield(away, true));
        if (homeShirt == null || awayShirt == null) {
            return false;
        }
        Lab homeColour = toOklab(readable(homeShirt));
        if (!clearOf(homeColour, null)) {
            return false;
        }
        if (clearOf(toOklab(readable(awayShirt)), homeColour)) {
            return true;
        }
        Rgb awayBorder = parse(outfield(away, false));
        return awayBorder != null && clearOf(toOklab(readable(awayBorder)), homeColour);
    }

    static boolean clearlyDistinct(FixtureLineups.Kit home, FixtureLineups.Kit away) {
        Rgb homeShirt = parse(outfield(home, true));
        Rgb awayShirt = parse(outfield(away, true));
        if (homeShirt == null || awayShirt == null) {
            return false;
        }
        Lab homeColour = toOklab(readable(homeShirt));
        Lab awayColour = toOklab(readable(awayShirt));
        return clearOf(homeColour, null) && clearOf(awayColour, null)
                && deltaE(homeColour, awayColour) >= CLEARLY_DISTINCT_DELTA_E;
    }

    private static String outfield(FixtureLineups.Kit kit, boolean shirt) {
        if (kit == null || kit.outfield() == null) {
            return null;
        }
        return shirt ? kit.outfield().shirt() : kit.outfield().border();
    }

    private static boolean clearOf(Lab colour, Lab other) {
        if (other != null && deltaE(colour, other) < DISTINCT_DELTA_E) {
            return false;
        }
        return AVOIDED.stream().allMatch(avoided -> deltaE(colour, avoided) >= DISTINCT_DELTA_E);
    }

    private static Rgb readable(Rgb colour) {
        if (contrast(colour, SURFACE) >= MIN_CONTRAST) {
            return colour;
        }
        Lab lab = toOklab(colour);
        boolean lighter = luminance(SURFACE) < 0.18;
        double low = lab.l();
        double high = lighter ? 1 : 0;
        for (int i = 0; i < 32; i++) {
            double mid = (low + high) / 2;
            if (contrast(atLightness(mid, lab.a(), lab.b()), SURFACE) >= MIN_CONTRAST) {
                high = mid;
            } else {
                low = mid;
            }
        }
        double step = lighter ? LIGHTNESS_STEP : -LIGHTNESS_STEP;
        double lightness = high;
        Rgb drawn = quantize(atLightness(lightness, lab.a(), lab.b()));
        while (contrast(drawn, SURFACE) < MIN_CONTRAST && lightness > 0 && lightness < 1) {
            lightness = Math.min(1, Math.max(0, lightness + step));
            drawn = quantize(atLightness(lightness, lab.a(), lab.b()));
        }
        return drawn;
    }

    private static Rgb atLightness(double lightness, double a, double b) {
        double chroma = Math.hypot(a, b);
        double hue = Math.atan2(b, a);
        Rgb linear = oklabToLinear(new Lab(lightness, chroma * Math.cos(hue), chroma * Math.sin(hue)));
        if (!inGamut(linear)) {
            double low = 0;
            double high = chroma;
            for (int i = 0; i < 24; i++) {
                double mid = (low + high) / 2;
                if (inGamut(oklabToLinear(new Lab(lightness, mid * Math.cos(hue), mid * Math.sin(hue))))) {
                    low = mid;
                } else {
                    high = mid;
                }
            }
            linear = oklabToLinear(new Lab(lightness, low * Math.cos(hue), low * Math.sin(hue)));
        }
        return new Rgb(toGamma(clamp(linear.r())), toGamma(clamp(linear.g())), toGamma(clamp(linear.b())));
    }

    private static Rgb quantize(Rgb colour) {
        return new Rgb(onGrid(colour.r()), onGrid(colour.g()), onGrid(colour.b()));
    }

    private static double onGrid(double channel) {
        return Math.round(clamp(channel) * 255) / 255.0;
    }

    private static boolean inGamut(Rgb colour) {
        return inRange(colour.r()) && inRange(colour.g()) && inRange(colour.b());
    }

    private static boolean inRange(double channel) {
        return channel >= -1e-4 && channel <= 1 + 1e-4;
    }

    private static double clamp(double channel) {
        return Math.min(1, Math.max(0, channel));
    }

    private static double contrast(Rgb first, Rgb second) {
        double a = luminance(first);
        double b = luminance(second);
        return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
    }

    private static double luminance(Rgb colour) {
        return 0.2126 * toLinear(colour.r()) + 0.7152 * toLinear(colour.g()) + 0.0722 * toLinear(colour.b());
    }

    private static double toLinear(double channel) {
        return channel <= 0.04045 ? channel / 12.92 : Math.pow((channel + 0.055) / 1.055, 2.4);
    }

    private static double toGamma(double channel) {
        return channel <= 0.0031308 ? 12.92 * channel : 1.055 * Math.pow(channel, 1 / 2.4) - 0.055;
    }

    private static Lab toOklab(Rgb colour) {
        double r = toLinear(colour.r());
        double g = toLinear(colour.g());
        double b = toLinear(colour.b());
        double l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b);
        double m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b);
        double s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b);
        return new Lab(
                0.2104542553 * l + 0.793617785 * m - 0.0040720468 * s,
                1.9779984951 * l - 2.428592205 * m + 0.4505937099 * s,
                0.0259040371 * l + 0.7827717662 * m - 0.808675766 * s);
    }

    private static Rgb oklabToLinear(Lab lab) {
        double l = cube(lab.l() + 0.3963377774 * lab.a() + 0.2158037573 * lab.b());
        double m = cube(lab.l() - 0.1055613458 * lab.a() - 0.0638541728 * lab.b());
        double s = cube(lab.l() - 0.0894841775 * lab.a() - 1.291485548 * lab.b());
        return new Rgb(
                4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
                -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
                -0.0041960863 * l - 0.7034186147 * m + 1.707614701 * s);
    }

    private static double cube(double value) {
        return value * value * value;
    }

    private static double deltaE(Lab first, Lab second) {
        return Math.sqrt(Math.pow(first.l() - second.l(), 2) + Math.pow(first.a() - second.a(), 2)
                + Math.pow(first.b() - second.b(), 2));
    }

    private static Rgb parse(String hex) {
        Matcher matcher = HEX.matcher(hex == null ? "" : hex.trim());
        if (!matcher.matches()) {
            return null;
        }
        int value = Integer.parseInt(matcher.group(1), 16);
        return new Rgb(((value >> 16) & 255) / 255.0, ((value >> 8) & 255) / 255.0, (value & 255) / 255.0);
    }

    private record Rgb(double r, double g, double b) {
    }

    private record Lab(double l, double a, double b) {
    }
}
