package io.github.merckm.beneater6502.core;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

public record MachineProfile(int version, String name, List<Region> regions,
        Map<String, String> lcdPins, int ramFill, int romFill, int openBusValue,
        boolean viaIrq, boolean aciaIrq) {
    public enum Device {
        RAM, ROM, VIA, ACIA, RESERVED
    }

    public record Region(Device device, int start, int end, int offsetMask) {
        public Region {
            if (device == null || start < 0 || end > 0xffff || start > end
                    || offsetMask < 0 || offsetMask > 0xffff
                    || (offsetMask & (offsetMask + 1)) != 0
                    || (start & offsetMask) != 0
                    || (device != Device.RAM && device != Device.ROM
                    && ((end - start + 1) & offsetMask) != 0)) {
                throw new IllegalArgumentException("Invalid address range or offset mask");
            }
            if ((device == Device.VIA && offsetMask != 15)
                    || (device == Device.ACIA && offsetMask != 3)
                    || ((device == Device.RAM || device == Device.ROM)
                    && end - start > offsetMask)) {
                throw new IllegalArgumentException("Invalid device size or register mask");
            }
        }

        public boolean contains(int address) {
            return address >= start && address <= end;
        }

        public int offset(int address) {
            if (!contains(address)) {
                throw new IllegalArgumentException("Address outside region");
            }
            return (address - start) & offsetMask;
        }
    }

    public MachineProfile {
        regions = List.copyOf(regions);
        lcdPins = Map.copyOf(lcdPins);
        if (version != 1 || name == null || name.isBlank()) {
            throw new IllegalArgumentException("Unsupported profile version or missing name");
        }
        checkByte(ramFill);
        checkByte(romFill);
        checkByte(openBusValue);
        Set<Device> devices = new HashSet<>();
        for (int i = 0; i < regions.size(); i++) {
            Region current = regions.get(i);
            if (!devices.add(current.device())) {
                throw new IllegalArgumentException("Duplicate device " + current.device());
            }
            for (Region previous : regions.subList(0, i)) {
                if (current.start() <= previous.end() && previous.start() <= current.end()) {
                    throw new IllegalArgumentException("Conflicting devices " + previous.device()
                            + " and " + current.device() + " at $"
                            + Integer.toHexString(Math.max(previous.start(), current.start())));
                }
            }
        }
        if (!devices.containsAll(Set.of(Device.RAM, Device.ROM, Device.VIA, Device.ACIA))) {
            throw new IllegalArgumentException("Profile needs RAM, ROM, VIA and ACIA");
        }
        Region ram = region(regions, Device.RAM);
        Region rom = region(regions, Device.ROM);
        if (!ram.contains(0) || !ram.contains(0x1ff)
                || !rom.contains(0xfffa) || !rom.contains(0xffff)) {
            throw new IllegalArgumentException("RAM must cover zero page and stack; ROM must cover vectors");
        }
        Set<String> signals = new HashSet<>(Set.of("RS", "RW", "E", "DB4", "DB5", "DB6", "DB7"));
        if (lcdPins.size() == 11) {
            signals.addAll(Set.of("DB0", "DB1", "DB2", "DB3"));
        }
        if (!lcdPins.keySet().equals(signals)
                || new HashSet<>(lcdPins.values()).size() != lcdPins.size()
                || lcdPins.values().stream().anyMatch(pin -> !pin.matches("P[AB][0-7]"))) {
            throw new IllegalArgumentException("Invalid or conflicting LCD pins");
        }
    }

    public static MachineProfile load(InputStream input) throws IOException {
        Properties data = new Properties();
        data.load(input);
        List<Region> regions = data.stringPropertyNames().stream()
                .filter(key -> key.startsWith("region.")).sorted()
                .map(key -> {
                    String[] fields = data.getProperty(key).split(",");
                    if (fields.length != 3) {
                        throw new IllegalArgumentException("Region requires start,end,offsetMask");
                    }
                    return new Region(Device.valueOf(key.substring(7)),
                            number(fields[0]), number(fields[1]), number(fields[2]));
                }).toList();
        Map<String, String> pins = new java.util.HashMap<>();
        data.stringPropertyNames().stream().filter(key -> key.startsWith("lcd."))
                .forEach(key -> pins.put(key.substring(4), data.getProperty(key).trim()));
        return new MachineProfile(number(required(data, "version")), required(data, "name"),
                regions, pins, number(required(data, "ramFill")), number(required(data, "romFill")),
                number(required(data, "openBus")), bool(data, "irq.via"), bool(data, "irq.acia"));
    }

    public static MachineProfile builtIn(String name) throws IOException {
        if (!Set.of("extended", "expanded").contains(name)) {
            throw new IllegalArgumentException("Unknown built-in profile " + name);
        }
        try (InputStream input = MachineProfile.class.getResourceAsStream("/profiles/" + name + ".properties")) {
            if (input == null) {
                throw new IOException("Missing profile resource " + name);
            }
            return load(input);
        }
    }

    public Map<String, Integer> symbols() {
        return Map.of("VIA_BASE", region(regions, Device.VIA).start(),
                "ACIA_BASE", region(regions, Device.ACIA).start(),
                "ROM_BASE", region(regions, Device.ROM).start(),
                "NMI_VECTOR", 0xfffa, "RESET_VECTOR", 0xfffc, "IRQ_VECTOR", 0xfffe);
    }

    public void validateRomImage(byte[] image) {
        Region rom = region(regions, Device.ROM);
        if (image.length != rom.end() - rom.start() + 1) {
            throw new IllegalArgumentException("ROM image size differs from configured ROM");
        }
    }

    private static Region region(List<Region> regions, Device device) {
        return regions.stream().filter(region -> region.device() == device).findFirst().orElseThrow();
    }

    private static void checkByte(int value) {
        if (value < 0 || value > 255) {
            throw new IllegalArgumentException("Expected an 8-bit value");
        }
    }

    private static int number(String value) {
        return Integer.decode(value.trim());
    }

    private static String required(Properties data, String key) {
        String value = data.getProperty(key);
        if (value == null) {
            throw new IllegalArgumentException("Missing profile field " + key);
        }
        return value;
    }

    private static boolean bool(Properties data, String key) {
        String value = required(data, key);
        if (!Set.of("true", "false").contains(value)) {
            throw new IllegalArgumentException("Expected true or false for " + key);
        }
        return Boolean.parseBoolean(value);
    }
}
