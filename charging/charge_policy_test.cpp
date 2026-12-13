// SPDX-License-Identifier: Apache-2.0
#include "charge_policy.h"
#include <cassert>
#include <initializer_list>
int main() {
    using charging::decide;
    // Disconnect and failed telemetry always release charging inhibition.
    for (bool bypass : {false, true}) {
        auto d = decide(false, 90, bypass, 80, true);
        assert(!d.pause && !d.limitHeld && d.cancelBypass == bypass);
        d = decide(true, -1, bypass, 80, true);
        assert(!d.pause && !d.limitHeld && d.cancelBypass == bypass);
    }
    assert(!decide(true, 79, false, 80, false).pause);
    assert(decide(true, 80, false, 80, false).pause);
    assert(decide(true, 76, false, 80, true).pause);
    assert(!decide(true, 75, false, 80, true).pause);
    assert(!decide(true, 85, false, 100, true).pause);
    assert(!decide(true, 85, false, 0, true).pause);
    assert(decide(true, 30, true, 100, false).pause);
    auto low = decide(true, 20, true, 100, false);
    assert(!low.pause && low.cancelBypass);
    // A ceiling remains effective when a bypass session ends above the ceiling.
    assert(decide(true, 90, false, 80, true).pause);
    assert(!decide(true, 101, true, 80, true).pause);
}
