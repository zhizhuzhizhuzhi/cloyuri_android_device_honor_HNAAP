// SPDX-License-Identifier: Apache-2.0
#include <android-base/file.h>
#include <android-base/logging.h>
#include <android-base/parseint.h>
#include <android-base/properties.h>
#include <android-base/strings.h>
#include <fcntl.h>
#include <signal.h>
#include <unistd.h>
#include <chrono>
#include <condition_variable>
#include <mutex>
#include <string>
#include <thread>
#include "charge_policy.h"

namespace {
constexpr char kNode[] = "/sys/devices/virtual/hw_power/interface/enable_charger";
constexpr char kBypass[] = "sys.charging_control.bypass";
constexpr char kLimit[] = "persist.sys.charging_control.limit";
std::mutex mutex;
std::condition_variable changed;
unsigned generation = 0;
volatile sig_atomic_t stopped = 0;
void signalHandler(int) { stopped = 1; }
void publish(const char* key, const std::string& value) {
    if (android::base::GetProperty(key, "") != value) android::base::SetProperty(key, value);
}
int readInt(const char* path) {
    std::string value;
    int result;
    return android::base::ReadFileToString(path, &value)
            && android::base::ParseInt(android::base::Trim(value), &result) ? result : -1;
}
// The OEM enable_charger operation is shared, NOT a per-client vote.
// Hardware validation is required before enabling this candidate backend.
bool releaseOrPause(bool pause) {
    int fd = TEMP_FAILURE_RETRY(open(kNode, O_WRONLY | O_CLOEXEC | O_NOFOLLOW));
    if (fd < 0) return false;
    const std::string command = pause ? "shell all 0" : "shell all 1";
    ssize_t result = TEMP_FAILURE_RETRY(write(fd, command.data(), command.size()));
    close(fd);
    return result == static_cast<ssize_t>(command.size());
}
void watch(const char* name) {
    std::string old = android::base::GetProperty(name, "");
    while (true) {
        android::base::WaitForPropertyCreation(name);
        std::string next = android::base::GetProperty(name, "");
        if (next != old) {
            old = next;
            { std::lock_guard lock(mutex); ++generation; }
            changed.notify_one();
        }
        // Bound to our two keys rather than waking for every system property.
        android::base::WaitForProperty(name, old == "0" ? "1" : "0", std::chrono::seconds(1));
    }
}
}

int main(int argc, char** argv) {
    android::base::InitLogging(argv, android::base::KernelLogger);
    if (argc == 2 && std::string(argv[1]) == "--release") return releaseOrPause(false) ? 0 : 1;
    signal(SIGTERM, signalHandler);
    signal(SIGINT, signalHandler);
    // Bypass is a session action. A restart always releases it; only the ceiling persists.
    android::base::SetProperty(kBypass, "0");
    std::thread(watch, kBypass).detach();
    std::thread(watch, kLimit).detach();
    bool limitHeld = false;
    int previousLimit = 100;
    bool owned = android::base::GetBoolProperty("sys.charging_control.owns_pause", false);
    int applied = owned ? -1 : 0;
    while (!stopped) {
        const bool enabled = android::base::GetBoolProperty("sys.charging_control.test_enabled", false);
        if (!enabled) {
            if (owned && releaseOrPause(false)) {
                owned = false; applied = 0;
                publish("sys.charging_control.owns_pause", "0");
            }
            android::base::SetProperty(kBypass, "0");
            publish("sys.charging_control.available", "0");
            publish("sys.charging_control.status", owned ? "write_failed" : "validation_required");
            std::this_thread::sleep_for(std::chrono::seconds(1));
            continue;
        }
        unsigned seen;
        { std::lock_guard lock(mutex); seen = generation; }
        int online = readInt("/sys/class/power_supply/usb/online");
        int capacity = readInt("/sys/class/power_supply/battery/capacity");
        bool bypass = android::base::GetBoolProperty(kBypass, false);
        int limit = android::base::GetIntProperty(kLimit, 100);
        if (limit != previousLimit) limitHeld = false;
        previousLimit = limit;
        auto decision = charging::decide(online == 1, capacity, bypass, limit, limitHeld);
        limitHeld = decision.limitHeld;
        if (decision.cancelBypass) android::base::SetProperty(kBypass, "0");
        bool ok = true;
        if (applied != static_cast<int>(decision.pause)) {
            // Record responsibility before the write so a process restart can release it.
            owned = true;
            ok = android::base::SetProperty("sys.charging_control.owns_pause", "1")
                    && releaseOrPause(decision.pause);
            if (ok && !decision.pause) {
                owned = false;
                publish("sys.charging_control.owns_pause", "0");
            }
            applied = ok ? static_cast<int>(decision.pause) : -1;
        }
        const bool telemetry = online >= 0 && capacity >= 0 && capacity <= 100;
        publish("sys.charging_control.available", ok && telemetry ? "1" : "0");
        publish("sys.charging_control.requested_pause", applied < 0 ? "-1" : std::to_string(applied));
        publish("sys.charging_control.online", std::to_string(online));
        publish("sys.charging_control.status", !ok ? "write_failed" : !telemetry ? "unavailable"
                : online != 1 ? "unplugged" : decision.cancelBypass ? "low_battery"
                : decision.pause ? (limitHeld && !bypass ? "limit" : "bypass_requested") : "normal");
        std::unique_lock lock(mutex);
        changed.wait_for(lock, std::chrono::seconds(2), [&] { return generation != seen; });
    }
    bool released = !owned || releaseOrPause(false);
    if (released) publish("sys.charging_control.owns_pause", "0");
    android::base::SetProperty(kBypass, "0");
    publish("sys.charging_control.available", "0");
    publish("sys.charging_control.requested_pause", released ? "0" : "-1");
    return released ? 0 : 1;
}
