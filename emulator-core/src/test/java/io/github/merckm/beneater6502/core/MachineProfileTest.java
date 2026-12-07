package io.github.merckm.beneater6502.core;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static io.github.merckm.beneater6502.core.MachineProfile.Device;
import static io.github.merckm.beneater6502.core.MachineProfile.Region;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MachineProfileTest {
    @Test
    void extendedMapMatchesEveryHardwareSafeAddress() throws Exception {
        MachineProfile profile = MachineProfile.builtIn("extended");
        for (int address = 0; address <= 0xffff; address++) {
            int value = address;
            List<Region> matches = profile.regions().stream().filter(r -> r.contains(value)).toList();
            if (address >= 0x4000 && address < 0x5000) {
                assertTrue(matches.isEmpty());
            } else {
                assertEquals(1, matches.size());
                Device expected = address < 0x4000 ? Device.RAM
                        : address < 0x6000 ? Device.ACIA
                        : address < 0x7000 ? Device.VIA
                        : address < 0x8000 ? Device.RESERVED : Device.ROM;
                assertEquals(expected, matches.getFirst().device());
                int offset = switch (expected) {
                    case RAM -> address;
                    case ACIA -> address & 3;
                    case VIA -> address & 15;
                    case RESERVED -> address - 0x7000;
                    case ROM -> address - 0x8000;
                };
                assertEquals(offset, matches.getFirst().offset(address));
            }
        }
        assertEquals(0x5000, profile.symbols().get("ACIA_BASE"));
        assertEquals(0xfffc, profile.symbols().get("RESET_VECTOR"));
    }

    @Test
    void expandedMapHasNoMirrorsAndOnlyTheDocumentedGap() throws Exception {
        MachineProfile profile = MachineProfile.builtIn("expanded");
        for (int address = 0; address <= 0xffff; address++) {
            int value = address;
            List<Region> matches = profile.regions().stream().filter(r -> r.contains(value)).toList();
            if (address >= 0x7fe4 && address <= 0x7fef) {
                assertTrue(matches.isEmpty());
            } else {
                assertEquals(1, matches.size());
                Region r = matches.getFirst();
                assertEquals(address - r.start(), r.offset(address));
            }
        }
        assertEquals(0x7fe0, profile.symbols().get("ACIA_BASE"));
        assertEquals(0x7ff0, profile.symbols().get("VIA_BASE"));
        profile.validateRomImage(new byte[32768]);
        assertThrows(IllegalArgumentException.class, () -> profile.validateRomImage(new byte[32767]));
    }

    @Test
    void rejectsConflictInAnAliasOutsideTheCanonicalWindow() throws Exception {
        MachineProfile source = MachineProfile.builtIn("extended");
        List<Region> regions = new ArrayList<>(source.regions());
        regions.removeIf(r -> r.device() == Device.VIA);
        regions.add(new Region(Device.VIA, 0x5ff0, 0x5fff, 15));
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> copy(source, regions, source.lcdPins(), 1, 0));
        assertTrue(error.getMessage().contains("Conflicting devices"));
        assertTrue(error.getMessage().contains("5ff0"));
    }

    @Test
    void rejectsMissingVectorCoverageAndZeroPage() throws Exception {
        MachineProfile source = MachineProfile.builtIn("extended");
        List<Region> regions = new ArrayList<>(source.regions());
        regions.removeIf(r -> r.device() == Device.ROM);
        regions.add(new Region(Device.ROM, 0x8000, 0xfff9, 0x7fff));
        List<Region> missingVectors = regions;
        assertThrows(IllegalArgumentException.class,
                () -> copy(source, missingVectors, source.lcdPins(), 1, 0));
        regions = new ArrayList<>(source.regions());
        regions.removeIf(r -> r.device() == Device.RAM);
        regions.add(new Region(Device.RAM, 0x0200, 0x03ff, 0x1ff));
        List<Region> missingZeroPage = regions;
        assertThrows(IllegalArgumentException.class,
                () -> copy(source, missingZeroPage, source.lcdPins(), 1, 0));
    }

    @Test
    void rejectsWrappingRangesInvalidMasksAndPeripheralSizes() {
        assertThrows(IllegalArgumentException.class, () -> new Region(Device.RAM, 0xff00, 0x100ff, 255));
        assertThrows(IllegalArgumentException.class, () -> new Region(Device.RAM, 0x200, 0x100, 255));
        assertThrows(IllegalArgumentException.class, () -> new Region(Device.VIA, 0x6000, 0x600f, 7));
        assertThrows(IllegalArgumentException.class, () -> new Region(Device.ACIA, 0x5000, 0x500f, 15));
        assertThrows(IllegalArgumentException.class, () -> new Region(Device.VIA, 0x6001, 0x6010, 15));
        assertThrows(IllegalArgumentException.class, () -> new Region(Device.RAM, -1, 255, 255));
    }

    @Test
    void rejectsBadVersionBytesAndWiringAndCopiesInputs() throws Exception {
        MachineProfile source = MachineProfile.builtIn("extended");
        assertThrows(IllegalArgumentException.class,
                () -> copy(source, source.regions(), source.lcdPins(), 2, 0));
        assertThrows(IllegalArgumentException.class,
                () -> copy(source, source.regions(), source.lcdPins(), 1, 256));
        Map<String, String> pins = new HashMap<>(source.lcdPins());
        pins.put("RS", "PB0");
        assertThrows(IllegalArgumentException.class, () -> copy(source, source.regions(), pins, 1, 0));
        pins.put("RS", "PA9");
        assertThrows(IllegalArgumentException.class, () -> copy(source, source.regions(), pins, 1, 0));
        pins.put("RS", "PA5");
        List<Region> regions = new ArrayList<>(source.regions());
        MachineProfile copied = copy(source, regions, pins, 1, 0);
        pins.clear();
        regions.clear();
        assertEquals(source.lcdPins(), copied.lcdPins());
        assertEquals(source.regions(), copied.regions());
    }

    @Test
    void supportsFourBitWiringAndRejectsMissingFields() throws Exception {
        MachineProfile source = MachineProfile.builtIn("extended");
        Map<String, String> pins = new HashMap<>(source.lcdPins());
        for (int bit = 0; bit < 4; bit++) {
            pins.remove("DB" + bit);
        }
        assertEquals(7, copy(source, source.regions(), pins, 1, 0).lcdPins().size());
        assertThrows(IllegalArgumentException.class, () -> MachineProfile.load(
                new ByteArrayInputStream("version=1".getBytes(StandardCharsets.UTF_8))));
        assertThrows(IllegalArgumentException.class, () -> MachineProfile.builtIn("../extended"));
    }

    private static MachineProfile copy(MachineProfile source, List<Region> regions,
            Map<String, String> pins, int version, int fill) {
        return new MachineProfile(version, source.name(), regions, pins,
                fill, source.romFill(), source.openBusValue(), source.viaIrq(), source.aciaIrq());
    }
}
