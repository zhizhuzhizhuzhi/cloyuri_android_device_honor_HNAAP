// SPDX-License-Identifier: Apache-2.0
// HONOR Aptouch adapter for the generic touch sampling Settings contract.
#include <android-base/file.h>
#include <android-base/logging.h>
#include <android-base/parseint.h>
#include <android-base/properties.h>
#include <android-base/strings.h>
#include <binder/IBinder.h>
#include <binder/IServiceManager.h>
#include <binder/Parcel.h>
#include <binder/ProcessState.h>
#include <utils/String16.h>
#include <utils/String8.h>
#include <sys/system_properties.h>
#include <algorithm>
#include <atomic>
#include <chrono>
#include <condition_variable>
#include <map>
#include <mutex>
#include <optional>
#include <sstream>
#include <string>
#include <thread>
#include <vector>

using android::IBinder;
using android::Parcel;
using android::String16;
using android::String8;
using android::sp;
using android::base::GetProperty;
using android::base::SetProperty;
using namespace std::chrono_literals;
namespace {
constexpr char kTarget[] = "persist.sys.touch_sampling_rate";
constexpr char kTouchState[] = "init.svc.aptouch";
constexpr char kDescriptor[] = "vendor.honor.hardware.aptouch.IAptouch";
constexpr char kService[] = "vendor.honor.hardware.aptouch.IAptouch/default";
// IAptouch.ExecuteCommand(String command, String parameters) -> String.
constexpr uint32_t kExecute = IBinder::FIRST_CALL_TRANSACTION;
std::mutex mutex;
std::condition_variable changed;
uint64_t generation = 0;
std::atomic<bool> died{false};
void notify() {
    std::lock_guard lock(mutex);
    ++generation;
    changed.notify_one();
}
void watch(const char* name) {
    const prop_info* info = nullptr;
    while (!(info = __system_property_find(name))) {
        uint32_t serial = __system_property_area_serial();
        if (!(info = __system_property_find(name))) __system_property_wait_any(serial);
    }
    uint32_t serial = __system_property_serial(info);
    notify();
    for (;;) {
        uint32_t next;
        if (__system_property_wait(info, serial, &next, nullptr)) {
            serial = next;
            notify();
        }
    }
}
class Death final : public IBinder::DeathRecipient {
    void binderDied(const android::wp<IBinder>&) override { died = true; notify(); }
};
class Driver {
public:
    bool connect() {
        if (died.exchange(false)) binder.clear();
        if (binder != nullptr) return true;
        binder = android::defaultServiceManager()->checkService(String16(kService));
        if (binder == nullptr) return false;
        if (binder->linkToDeath(death) != android::OK) { binder.clear(); return false; }
        return true;
    }
    std::optional<std::string> command(const std::string& name, const std::string& value = "") {
        if (binder == nullptr) return std::nullopt;
        Parcel input, output;
        if (input.writeInterfaceToken(String16(kDescriptor)) != android::OK
                || input.writeString16(String16(name.c_str())) != android::OK
                || input.writeString16(String16(value.c_str())) != android::OK
                || binder->transact(kExecute, input, &output) != android::OK) {
            binder.clear();
            return std::nullopt;
        }
        if (output.readExceptionCode() != 0) return std::nullopt;
        String16 text;
        if (output.readString16(&text) != android::OK) return std::nullopt;
        return std::string(String8(text).c_str());
    }
private:
    sp<IBinder> binder;
    sp<Death> death = sp<Death>::make();
};
struct Config {
    std::string driver;
    std::map<int, int> modes;
    bool load() {
        std::string data;
        if (!android::base::ReadFileToString("/system_ext/etc/touch_sampling.conf", &data)) return false;
        std::istringstream lines(data);
        for (std::string line; std::getline(lines, line);) {
            line = android::base::Trim(line);
            if (line.empty() || line[0] == '#') continue;
            std::istringstream fields(line);
            std::string kind, extra;
            fields >> kind;
            if (kind == "driver" && driver.empty()) {
                if (!(fields >> driver) || (fields >> extra)) return false;
            } else if (kind == "rate") {
                int hz, index;
                if (!(fields >> hz >> index) || (fields >> extra) || hz <= 0 || hz > 10000
                        || index < 0 || index > 255 || !modes.emplace(hz, index).second) return false;
            } else return false;
        }
        return !driver.empty() && !modes.empty() && modes.size() <= 12;
    }
};
struct State {
    bool awake;
    int rate;
};
std::optional<State> parseState(const std::optional<std::string>& response, const Config& config) {
    if (!response || response->find(config.driver + "\n") == std::string::npos) return std::nullopt;
    if (response->find("suggest you to excute cmd during work state.") != std::string::npos) {
        return State{false, -1};
    }
    const size_t start = response->find("scanmode:->");
    if (start == std::string::npos) return std::nullopt;
    const size_t comma = response->find(',', start);
    const size_t hz = response->find("HZ", comma);
    if (comma == std::string::npos || hz == std::string::npos) return std::nullopt;
    int rate;
    if (!android::base::ParseInt(android::base::Trim(response->substr(comma + 1, hz - comma - 1)),
                                &rate, 1, 10000)) return std::nullopt;
    return State{true, rate};
}
void publish(const char* suffix, const std::string& value) {
    const std::string name = std::string("sys.touch_sampling.") + suffix;
    if (GetProperty(name, "") != value && !SetProperty(name, value)) {
        LOG(ERROR) << "Cannot publish " << name;
    }
}
void result(const char* status, int applied, int current) {
    publish("applied", std::to_string(applied));
    publish("current", std::to_string(current));
    publish("status", status);
}
}
int main(int argc, char** argv) {
    android::base::InitLogging(argv, android::base::LogdLogger(android::base::SYSTEM));
    (void)argc;
    Config config;
    if (!config.load()) { result("unavailable", -1, -1); return 1; }
    android::ProcessState::self()->startThreadPool();
    if (GetProperty(kTarget, "").empty() && !SetProperty(kTarget, "0")) return 1;
    std::thread(watch, kTarget).detach();
    std::thread(watch, kTouchState).detach();
    Driver driver;
    int armed = -1;
    int retrySeconds = 1;
    for (;;) {
        uint64_t seen;
        { std::lock_guard lock(mutex); seen = generation; }
        int selected;
        const bool valid = android::base::ParseInt(GetProperty(kTarget, "0"), &selected, 0)
                && (selected == 0 || config.modes.count(selected));
        if (!valid) selected = 0;
        bool success = false;
        bool asleep = false;
        if (driver.connect() && GetProperty(kTouchState, "") == "running") {
            auto state = parseState(driver.command("status"), config);
            if (state) {
                std::vector<std::string> rates;
                for (const auto& [hz, index] : config.modes) { (void)index; rates.push_back(std::to_string(hz)); }
                publish("rates", android::base::Join(rates, ","));
                if (!state->awake) {
                    armed = -1;
                    asleep = true;
                    result("suspended", -1, -1);
                } else if (selected == 0) {
                    const auto reply = driver.command("force_scanmode", "auto");
                    if (reply && android::base::Trim(*reply) == "switch scan mode as auto") {
                        armed = 0;
                        result(valid ? "ready" : "unsupported", 0, -1);
                        success = true;
                    }
                } else {
                    if (armed != selected || state->rate != selected) {
                        result("pending", -1, state->rate);
                        const std::string mode = "freq:-1+rate:" + std::to_string(config.modes.at(selected));
                        const auto reply = driver.command("force_scanmode", mode);
                        if (reply && android::base::Trim(*reply) == mode) {
                            // The acknowledgement is not proof of the hardware mode. Read it back.
                            for (int attempt = 0; attempt < 5; ++attempt) {
                                std::this_thread::sleep_for(50ms);
                                state = parseState(driver.command("status"), config);
                                if (!state || !state->awake || state->rate == selected) break;
                            }
                        } else state.reset();
                    }
                    if (state && state->awake && state->rate == selected) {
                        if (armed != selected) LOG(INFO) << "Verified touch scan mode " << selected << " Hz";
                        armed = selected;
                        result("ready", selected, state->rate);
                        success = true;
                    }
                }
            }
        }
        if (!success && !asleep) { armed = -1; result("unavailable", -1, -1); }
        std::unique_lock lock(mutex);
        if (success && selected == 0) {
            retrySeconds = 1;
            // Automatic mode leaves the OEM policy alone until the user or HAL changes.
            changed.wait(lock, [&] { return generation != seen; });
        } else if (success || asleep) {
            retrySeconds = 1;
            // No wake lock/alarm: this does not wake a suspended device. A manual selection
            // is checked after resume, since the OEM resets its override on panel power-up.
            changed.wait_for(lock, 1s, [&] { return generation != seen; });
        } else {
            changed.wait_for(lock, std::chrono::seconds(retrySeconds), [&] { return generation != seen; });
            retrySeconds = std::min(retrySeconds * 2, 30);
        }
    }
}
