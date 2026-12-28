# SIGNAL BOOSTER NOW — Integrated source upgrade

## Included
- Android Telephony LTE cell inspection using `TelephonyManager.allCellInfo`
- LTE RSRP, RSRQ and Android RSSNR (used as the available SINR-like measurement)
- LTE EARFCN and PCI display
- Convenience EARFCN-to-band mapping for common bands (B1/B3/B5/B8/B28/B40/B41)
- Reception spot comparison
- Hardware capability and external antenna limitations panel

## Permissions
The app requests `READ_PHONE_STATE` and `ACCESS_FINE_LOCATION`. Android may require Location services to be enabled before exposing cell details. Oppo firmware/carrier policy may still withhold some values.

## Important limitations
- RSSNR is the Android LTE measurement field; its availability and semantics depend on modem/OEM implementation. It is not guaranteed to be present.
- EARFCN mapping covers selected common LTE bands only. An unmapped EARFCN is displayed rather than guessed.
- Standard third-party Android apps cannot directly change internal antenna gain, RF front-end settings, modem transmit power, or antenna switching without manufacturer/system privileges and supported hardware interfaces.
- The app does not amplify or retransmit radio signals.
- A generic USB-C accessory is not automatically a cellular external antenna. A supported RF connector/path must be documented by the device manufacturer. Any active repeater/booster must be legally compliant and carrier/network compatible.

## Build
The uploaded source did not include the Gradle wrapper files. Use the project's existing Android build environment and wrapper, if present in the original working directory. This source package has not been compiled or device-tested in this environment.
