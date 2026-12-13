// SPDX-License-Identifier: Apache-2.0
#pragma once
namespace charging {
struct Decision { bool pause; bool limitHeld; bool cancelBypass; };
// A ceiling is released five percentage points below its threshold.
inline Decision decide(bool online, int capacity, bool bypass, int limit, bool held) {
    if (!online || capacity < 0 || capacity > 100) return {false, false, bypass};
    if (limit < 50 || limit > 95) limit = 100;
    held = limit != 100 && (capacity >= limit || (held && capacity > limit - 5));
    // Do not leave an inadequate adapter draining a nearly empty battery indefinitely.
    bool cancel = bypass && capacity <= 20;
    return {(bypass && !cancel) || held, held, cancel};
}
}
