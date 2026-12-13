#!/usr/bin/env bash
# SPDX-License-Identifier: Apache-2.0
# Preserve the device build resource limit; never replace source files at build time.
set -euo pipefail
export NINJA_HIGHMEM_NUM_JOBS="${NINJA_HIGHMEM_NUM_JOBS:-2}"
export CLOYURI_DEVICE_BUILD_ACTIVE=1
exec bash "$@"
