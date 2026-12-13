# HD217 panel

The product installs the display ID configuration for its built-in panel.
The two sensor policy files and the OEM brightness runtime are external
inputs listed in CLOYURI_EXTERNAL.json. Keep their revisions together.

SystemUI reads the paired ambient lux and normalized brightness arrays
from the HonorSystemUIOverlay resource package. Lux must increase strictly
and levels must stay within the unit interval. Missing or malformed curves
fall back to the platform sensor buckets.
