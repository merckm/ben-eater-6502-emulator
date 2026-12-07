# LCD reference, wiring and validation cases

The controller target is Hitachi HD44780U, ADE-207-272(Z), September 1999, revision 0.0, operated at 5 V with the nominal 270 kHz internal oscillator. The retrieved PDF SHA-256 is `4324d67ec14fc8e7ba8cf7db7256749c9b80b94b3f8bedfa614a0d2839c7dea9` (2026-12-07). [Controller data sheet](https://cdn-shop.adafruit.com/datasheets/HD44780.pdf)

| Signal | Original 8-bit preset | Serial-schematic 4-bit preset |
|---|---|---|
| RS / RW / E | PA5 / PA6 / PA7 | PB4 / PB5 / PB6 |
| DB0–DB3 | PB0–PB3 | Unconnected |
| DB4–DB7 | PB4–PB7 | PB0–PB3 |

These are separate wiring presets. The original drawing retrieved on 2026-12-07 has SHA-256 `22ff8c7aadbe1723acac3df9a516ad3bd790eca6aa019753e4be3ce1bb2206f9`. The serial drawing is pinned by [H01](extended-board-decoder.md). [Original schematic](https://eater.net/schematics/6502.png) · [Serial schematic](https://eater.net/schematics/6502-serial.png)

For 5 V operation the reference timing minima are E cycle 500 ns, E high 230 ns, RS/RW setup 40 ns and hold 10 ns, write-data setup 80 ns and hold 10 ns; read data is available within 160 ns and held for 5 ns. Normal instruction execution uses 37 µs; clear/home use 1.52 ms at 270 kHz. Initialization follows figures 23/24 with waits greater than 15 ms, 4.1 ms and 100 µs, three initial 8-bit function-set transfers, and a $2 high-nibble transfer to select 4-bit mode. Subsequent 4-bit bytes send the high nibble first. [Bus timing and initialization figures](https://cdn-shop.adafruit.com/datasheets/HD44780.pdf)

Implementation decisions for L01/L02 are to sample writes on E falling, expose read data during E high, and complete pending work at its simulated deadline. Ignore command/data writes while busy and issue a diagnostic. Pin transitions alone must drive the controller.

| Case for subsequent tests | Expected observation |
|---|---|
| Valid 8-bit initialization, then write A | First cell shows A after the completion deadline |
| Valid 4-bit initialization, then nibbles $4, $1 | One A is written |
| Only the first nibble of a 4-bit byte | No completed character write |
| Clear command at time T | Busy at T+1.52 ms minus one time quantum, ready at the deadline |
| E high 229 ns versus 230 ns | Reject the short pulse, accept the boundary pulse when all other timing constraints hold |
| Read status in 4-bit mode | Busy bit appears on DB7 in the first nibble; second nibble completes the transfer |
| Two writes before the first completes | Second write is ignored and diagnosed |
| Define CGRAM character 0, write code 0 | Rendering follows the custom dots |

A00 and A02 are distinct character ROMs documented in tables 4 and 5, with CGRAM occupying custom-character codes. Their dot patterns are the visual references. The PDF supplies no explicit permission to redistribute extracted bitmap tables. This research therefore authorizes source links and original test specifications only. L03 must obtain a clearly licensed A00 table or permission before bundling exact glyph data. A02 remains conditional on that same provenance check. Preserve supplier, source revision, license and glyph checksums alongside any table ultimately used. [Character ROM tables](https://cdn-shop.adafruit.com/datasheets/HD44780.pdf)
