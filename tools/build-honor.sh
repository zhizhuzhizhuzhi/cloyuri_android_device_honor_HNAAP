#!/usr/bin/env bash
# SPDX-License-Identifier: Apache-2.0
set -euo pipefail
tools_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
root=$(cd -- "$tools_dir/../../../.." && pwd)
exec "$root/build-cloyuri.sh" --lunch cloyuri_HNAAP-cp2a-userdebug \
    --out "${OUT_DIR:-$root/out-cloyuri-honor}" --jobs "${CLOYURI_JOBS:-24}" -- "$@"
