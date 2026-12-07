# ACIA revision and serial fixture

The extended profile targets W65C51N using WDC's version 1.2 data sheet dated August 27, 2021. Retrieved 2026-12-07, SHA-256 `97a9204adb067dc3d229b78a50f42ce1788cfaf8ec718ad08d0d21a43e1ac02f`. TDRE stays set during transmission, so software must delay between writes. This revision provides no parity support; an additional compatible chip profile would be needed for parity-capable 6551 behavior. [W65C51N data sheet](https://eater.net/datasheets/w65c51n.pdf)

Ben Eater's serial schematic uses a separate 1.8432 MHz crystal, CPU PHI2 and R/W, ACIA selects from H01, and diode-connected IRQB. RxD/TxD connect through MAX232. CTSB, DCDB and DSRB are drawn unconnected. The emulator's digital defaults resolve those modem inputs low for an available endpoint, with idle serial lines high, rather than relying on floating voltages. Keep the oscillator independent of CPU speed. [Serial schematic](https://eater.net/schematics/6502-serial.png)

## Reference framing and status cases

At 19,200 baud, 8-N-1, each bit takes 52.083333… µs and each ten-bit frame 520.833333… µs. Count oscillator ticks or use rational deadlines to avoid accumulated rounding.

| Event | Expected behavior |
|---|---|
| Write control $1F and command $0B | 19,200 baud, eight data bits, one stop, no parity, receive IRQ disabled |
| Transmit $41 | Idle 1, start 0, data bits 1,0,0,0,0,0,1,0, stop 1 |
| Read status while transmitting | TDRE remains 1 |
| Receive one complete frame | RDRF becomes 1; reading data returns the byte and clears RDRF |
| Receive a second unread byte | OVRN becomes 1 while RDRF remains 1; reading data clears both |
| Change CPU speed during a frame | Serial deadline remains based on the oscillator |
| Software writes again before frame completion | Diagnose premature overwrite; do not invent a transmit FIFO |

The status assertions are bit masks, not complete status bytes, because modem and IRQ state also contribute. [Register and serial behavior](https://eater.net/datasheets/w65c51n.pdf)

## WozMon fixture

Pin Ben Eater's gist `8136c8b7f2fd95ccdd4562a498758217` at revision `47bcc30fb1377772115b2487ddc37b0b0ee46996` (2023-05-31). Its content-addressed raw source is linked below. It polls RDRF at $5001, reads data at $5000, and transmits using a delay instead of TDRE polling. The DEC/BNE loop starts A at $FF. At 1 MHz it takes 1,274 CPU cycles before the loop finishes, exceeding a frame time at 19,200 baud. That delay is too short at 10 MHz, so the integration fixture must run at its reference 1 MHz or explicitly adapt it.

For U03, boot to the prompt, submit a RAM examine command, verify the address/byte response and echo, then paste paced input. Preserve the source revision, build options and resulting ROM checksum in test reports. Ben Eater's project page states CC-BY for its example code; retain attribution to Ben Eater and the source link when vendoring, and record the precise license terms obtained with the fixture. The current gist itself has no license file, so keep it as an external reference until those terms are captured. [Pinned WozMon source](https://gist.githubusercontent.com/beneater/8136c8b7f2fd95ccdd4562a498758217/raw/6cd3dbadd41b6dda4cacd6c19f0b473c7766b2e9/wozmon.s) · [Ben Eater project and attribution](https://eater.net/6502)
