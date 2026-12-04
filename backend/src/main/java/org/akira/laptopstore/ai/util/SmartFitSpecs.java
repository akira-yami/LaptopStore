package org.akira.laptopstore.ai.util;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Chuẩn hóa thông số catalog và phân loại phần cứng để chấm điểm SmartFit. */
public final class SmartFitSpecs {
    private static final Pattern CAPACITY = Pattern.compile("(?i)(?<![\\d.,])([0-9]+(?:[.,][0-9]+)?)\\s*(GB|TB|GIB|TIB)\\b");
    private static final Pattern WEIGHT = Pattern.compile("(?i)^\\s*([0-9]+(?:[.,][0-9]+)?)\\s*(kg|g)\\s*$");
    private static final Pattern BATTERY_ENERGY = Pattern.compile(
            "(?iU)\\s*(?:(?:pin|battery)\\s*:?\\s*)?(?:[0-9]+\\s*-?\\s*cells?\\s*,?\\s*)?"
                    + "([0-9]{1,3}(?:[.,][0-9]+)?)\\s*w\\s*[·⋅]?\\s*h(?:r)?\\s*");
    private static final Pattern AMBIGUOUS_CAPACITY = Pattern.compile(
            "(?iu)[+/]|(?<![\\w.,])\\d+\\s*[-–]\\s*\\d+\\s*[gt]i?b\\b"
                    + "|[gt]i?b\\s*[×x]\\s*\\d|\\b\\d+\\s*[×x]\\s*\\d+\\s*[gt]i?b\\b"
                    + "|\\bup\\s+to\\b|\\boptional\\b|\\bsupports?\\b|tối đa|hỗ trợ");
    private static final Pattern INTEL_CORE = Pattern.compile(
            "\\bcore\\s+(?:(ultra)\\s+)?[ix]?([3579])\\b(?:\\s+processor\\b)?(?:[-–\\s]+(\\d{3,5})([a-z][a-z0-9]*)?\\b)?");
    private static final Pattern AMD_RYZEN = Pattern.compile(
            "\\bryzen\\s+(?:(ai(?:\\s+max\\+?)?|pro)\\s+)?([3579])\\b(?:[-–\\s]+(?:pro\\s+)?(\\d{2,5})([a-z][a-z0-9]*)?\\b)?");
    private static final Pattern APPLE_CHIP = Pattern.compile("(?:\\bapple\\s+|^)m([1-9])\\b(?:\\s+(pro|max|ultra)\\b)?");
    private static final Pattern APPLE_A18_PRO = Pattern.compile("\\bapple\\s+a18\\s+pro\\b");
    private static final Pattern SNAPDRAGON = Pattern.compile("\\bsnapdragon\\s+x(?:\\s+(elite|plus))?\\b");
    private static final Pattern ENTRY_CPU = Pattern.compile("\\b(?:celeron|pentium|athlon|(?:intel\\s+processor\\s+)?n[125]\\d{2})\\b");
    private static final Pattern NVIDIA_RTX = Pattern.compile("\\brtx[-\\s]*([2-5][0-9][0-9]0)\\b(?:\\s+(ti|super)\\b)?");
    private static final Pattern RADEON_RX = Pattern.compile("\\bradeon\\s+rx[-\\s]*(\\d{4})(?:m|s)?\\b");
    private static final Pattern OTHER_DISCRETE = Pattern.compile(
            "\\b(?:rtx\\s+(?:a\\d{3,4}|pro\\s+\\d{3,4}|\\d{3,4}\\s+ada)|gtx[-\\s]*\\d{3,4}|radeon\\s+rx[-\\s]*\\d{3}(?:m|x)?|quadro|arc\\s+[ab]\\d{3}m?|geforce\\s+mx\\d{3})\\b");
    private static final Pattern FAST_INTEGRATED_GPU = Pattern.compile(
            "\\b(?:radeon\\s+(?:6[68]0|7[468]0|8[0469]0)m|intel\\s+arc\\s+(?:graphics|1[34]0[vt])|adreno)\\b");
    private static final Pattern INTEGRATED_GPU = Pattern.compile(
            "\\b(?:iris(?:\\s+xe)?|uhd|(?:intel|hd)\\s+graphics|radeon\\s+(?:vega|graphics|\\d{3}m)|igpu|integrated)\\b|tích hợp");
    private static final Pattern APPLE_GPU = Pattern.compile(
            "\\bapple\\b.*\\bgpu\\b|\\bgpu\\s+(?:apple\\s+)?\\d+\\s*(?:nhân|lõi|cores?)\\b"
                    + "|\\b\\d+[-\\s]+(?:nhân|lõi|cores?)[-\\s]+gpu\\b");

    public record CpuProfile(double fit, String segment, boolean appleSilicon, boolean arm) {
    }

    public enum GpuKind { DISCRETE, INTEGRATED, APPLE, UNKNOWN }

    public record GpuProfile(GpuKind kind, double fit, Integer vramGb) {
    }

    private SmartFitSpecs() {
    }

    public static Integer ramGb(String raw) {
        return capacityGb(raw, 1024);
    }

    public static Integer ssdGb(String raw) {
        if (raw == null) return null;
        String normalized = raw.toLowerCase(Locale.ROOT);
        if ((!normalized.contains("ssd") && !normalized.contains("nvme"))
                || normalized.contains("hdd") || normalized.contains("emmc")) {
            return null;
        }
        return capacityGb(raw, 65536);
    }

    private static Integer capacityGb(String raw, int maximum) {
        if (raw == null || AMBIGUOUS_CAPACITY.matcher(raw).find()) return null;
        Matcher matcher = CAPACITY.matcher(raw);
        if (!matcher.find()) return null;
        BigDecimal value = new BigDecimal(matcher.group(1).replace(',', '.'));
        if (matcher.group(2).toUpperCase(Locale.ROOT).startsWith("T")) {
            value = value.multiply(BigDecimal.valueOf(1024));
        }
        if (matcher.find()) return null;
        try {
            int result = value.intValueExact();
            return result > 0 && result <= maximum ? result : null;
        } catch (ArithmeticException ex) {
            return null;
        }
    }

    public static Double weightKg(String raw) {
        if (raw == null) return null;
        Matcher matcher = WEIGHT.matcher(raw);
        if (!matcher.matches()) return null;
        double value = Double.parseDouble(matcher.group(1).replace(',', '.'));
        if (matcher.group(2).equalsIgnoreCase("g")) value /= 1000;
        return value >= 0.5 && value <= 6 ? value : null;
    }

    public static Double batteryWh(String raw) {
        if (raw == null) return null;
        Matcher matcher = BATTERY_ENERGY.matcher(raw);
        if (!matcher.matches()) return null;
        double value = Double.parseDouble(matcher.group(1).replace(',', '.'));
        return value > 0 ? value : null;
    }

    public static CpuProfile cpuProfile(String raw) {
        String normalized = normalize(raw);
        Matcher chip = INTEL_CORE.matcher(normalized);
        if (chip.find()) {
            return mobileCpu(chip.group(1) != null, Integer.parseInt(chip.group(2)), chip.group(3), chip.group(4), true);
        }
        chip = AMD_RYZEN.matcher(normalized);
        if (chip.find()) {
            boolean ryzenAi = chip.group(1) != null && chip.group(1).startsWith("ai");
            return mobileCpu(ryzenAi, Integer.parseInt(chip.group(2)), chip.group(3), chip.group(4), false);
        }
        chip = APPLE_CHIP.matcher(normalized);
        if (chip.find()) {
            int generation = Integer.parseInt(chip.group(1));
            String edition = chip.group(2);
            double fit = Math.min(1, (edition == null ? .64 : edition.equals("pro") ? .82 : .91)
                    + .035 * Math.min(4, generation - 1));
            return new CpuProfile(fit, "Apple Silicon", true, true);
        }
        if (APPLE_A18_PRO.matcher(normalized).find()) {
            return new CpuProfile(.53, "Apple Silicon", true, true);
        }
        chip = SNAPDRAGON.matcher(normalized);
        if (chip.find()) {
            return new CpuProfile("elite".equals(chip.group(1)) ? .77 : .64, "Snapdragon X", false, true);
        }
        if (ENTRY_CPU.matcher(normalized).find()) {
            return new CpuProfile(.25, "phổ thông", false, false);
        }
        return new CpuProfile(0, null, false, false);
    }

    private static CpuProfile mobileCpu(boolean newerFamily, int tier, String model, String suffix, boolean intel) {
        double tierBonus = switch (tier) {
            case 3 -> -.15;
            case 7 -> .08;
            case 9 -> .13;
            default -> 0;
        };
        if (model == null) {
            return new CpuProfile(.45 + tierBonus, null, false, false);
        }
        if (!intel && model.length() == 2) {
            // Ryzen 10 Series (ví dụ Ryzen 5 40) thuộc nhóm phổ thông.
            return new CpuProfile(.40 + tierBonus, "phổ thông", false, false);
        }
        String series = suffix == null ? "" : suffix;
        double base = switch (series) {
            case "hx", "hx3d" -> .86;
            case "h", "hs", "hk", "hq" -> .73;
            case "p", "v" -> .58;
            case "u", "g1", "g4", "g7" -> .47;
            case "y", "e" -> .35;
            default -> .53;
        };
        double modelAdjustment = 0;
        if (newerFamily) {
            modelAdjustment = .08 + (model.charAt(0) >= '2' && intel ? .03 : 0);
        } else if (intel && model.length() == 3) {
            modelAdjustment = .03;
        } else if (intel && model.length() >= 4) {
            int prefix = Integer.parseInt(model.substring(0, 2));
            int generation = prefix >= 10 && prefix <= 19 ? prefix : model.charAt(0) - '0';
            modelAdjustment = generation >= 13 ? .04 : generation <= 9 ? -.13 : 0;
        } else if (!intel && model.length() == 4) {
            int family = model.charAt(0) - '0';
            modelAdjustment = family >= 7 ? .04 : family <= 4 ? -.1 : 0;
            // Dòng Ryzen mobile 7000/8000 có thể cùng thế hệ tên gọi nhưng khác kiến trúc.
            if (family == 7 || family == 8) {
                modelAdjustment += .03 * (model.charAt(2) - '3');
            }
        }
        return new CpuProfile(Math.clamp(base + tierBonus + modelAdjustment, .15, 1),
                series.toUpperCase(Locale.ROOT), false, false);
    }

    public static GpuProfile gpuProfile(String raw, CpuProfile cpu) {
        String normalized = normalize(raw);
        Matcher model = NVIDIA_RTX.matcher(normalized);
        if (model.find()) {
            String number = model.group(1);
            double generationBonus = (number.charAt(0) - '2') * .045;
            double tierBonus = Math.clamp((number.charAt(2) - '5') * .075, -.15, .30);
            double editionBonus = model.group(2) == null ? 0 : .035;
            return discreteGpu(normalized, .58 + generationBonus + tierBonus + editionBonus);
        }
        model = RADEON_RX.matcher(normalized);
        if (model.find()) {
            String number = model.group(1);
            double fit = .57 + (number.charAt(0) - '6') * .035 + (number.charAt(1) - '5') * .06;
            return discreteGpu(normalized, Math.clamp(fit, .4, .96));
        }
        if (OTHER_DISCRETE.matcher(normalized).find()) {
            double fit = normalized.contains("mx") ? .40 : normalized.contains("rtx") ? .71 : .52;
            return discreteGpu(normalized, fit);
        }
        if (cpu.appleSilicon() && APPLE_GPU.matcher(normalized).find()) {
            return new GpuProfile(GpuKind.APPLE, Math.clamp(cpu.fit() - .20, .40, .76), null);
        }
        if (FAST_INTEGRATED_GPU.matcher(normalized).find()) {
            return new GpuProfile(GpuKind.INTEGRATED, .37, null);
        }
        if (INTEGRATED_GPU.matcher(normalized).find()) {
            return new GpuProfile(GpuKind.INTEGRATED, .18, null);
        }
        return new GpuProfile(GpuKind.UNKNOWN, 0, null);
    }

    private static GpuProfile discreteGpu(String raw, double fit) {
        Integer vramGb = capacityGb(raw, 128);
        double memoryBonus = vramGb == null ? 0 : Math.clamp(vramGb - 4, 0, 12) * .005;
        return new GpuProfile(GpuKind.DISCRETE, Math.min(1, fit + memoryBonus), vramGb);
    }

    private static String normalize(String raw) {
        return raw == null ? "" : raw.replace("®", "").replace("™", "").replace('\u00a0', ' ').strip().toLowerCase(Locale.ROOT);
    }
}
