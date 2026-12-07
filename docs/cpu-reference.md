# W65C02S reference and fixture contract

Use the WDC W65C02S, October 08, 2018 data sheet distributed with Ben Eater's project. Retrieved 2026-12-07, SHA-256 `6b6ab00628af6b983cc956627a8421c11cfac46e52481ffc28fefc970fd5348a`. Its opcode/timing tables, reset and interrupt behavior define the hardware target. Reserved encodings follow the WDC NOP table, including their distinct byte lengths and cycles. WAI waits for interrupt activity; STP requires reset to resume. Test wake-up versus interrupt entry separately, including a masked IRQ. Reset must fetch $FFFC/$FFFD, set I and clear D. Preserve the documented sequence of bus operations even for accesses that do not alter final state. [Data sheet](https://eater.net/datasheets/w65c02s.pdf)

## Pinned independent fixtures

| Suite | Revision | Use and provenance |
|---|---|---|
| SingleStepTests/65x02, wdc65c02/v1 | `2f6980a2d95757486c7bee24355c360e40e2a224` | Instruction state and ordered read/write cycles, generated using an independent implementation. MIT, Thomas Harte et al, 2024. Retain the upstream license if vendoring cases. |
| Klaus2m5/6502_65C02_functional_tests | `7954e2dbb49c469ea286070bf46cdd71aeb29e4b` | Functional, extended opcode, decimal and interrupt programs. GPLv3 sources. Keep them separately attributed and distributed under their own license. |

[SingleStepTests source and license](https://github.com/SingleStepTests/65x02/tree/2f6980a2d95757486c7bee24355c360e40e2a224) · [Klaus source, configuration instructions and license](https://github.com/Klaus2m5/6502_65C02_functional_tests/tree/7954e2dbb49c469ea286070bf46cdd71aeb29e4b)

## Trace schema and worked comparison

Import SingleStepTests `initial` and `final` fields pc, s, a, x, y, p and sparse `ram` address/value pairs. Compare every `cycles` tuple as address, byte, direction, in order. CPU trace records add a zero-based cycle index and simulated timestamp. Derive opcode/operand/data classifications within our engine. The fixture does not establish PHI2 half-edge waveforms, SYNC, IRQ sampling, WAI/STP recovery, or reset-pin timing. Those need dedicated pin-driven tests.

Pinned `wdc65c02/v1/bd.json`, SHA-256 `113b89cbf187136fcc3f3a0f9f2cbf8f8d926cdafd7b34004d7eb0ef010f9396`, contains case `bd e7 cc`. At PC $5C7C, LDA $CCE7,X with X=$F3 crosses to $CDDA. The expected bus reads are:

| Cycle | Address | Byte |
|---|---|---|
| 0 | $5C7C | $BD |
| 1 | $5C7D | $E7 |
| 2 | $5C7E | $CC |
| 3 | $5C7E | $CC |
| 4 | $CDDA | $45 |

The WDC page-cross rule repeats the last instruction-byte read, matching cycle 3. An NMOS-style wrong-page read at $CCDA would fail this comparison. Final PC=$5C7F, A=$45 and P=$25 agree with the five-cycle trace and the fixture's initial P=$A7. This checks an external reference against the documented rule before the CPU implementation exists.

Future conformance runs must keep the fixture revision in their report. Report disagreements with the opcode, full initial state and both traces; resolve them against the WDC specification and hardware captures where available.
