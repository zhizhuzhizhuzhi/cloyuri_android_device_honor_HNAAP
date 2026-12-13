// SPDX-License-Identifier: Apache-2.0
#include <android-base/file.h>
#include <android-base/logging.h>
#include <android-base/parseint.h>
#include <android-base/properties.h>
#include <android-base/strings.h>

#include <fcntl.h>
#include <unistd.h>

#include <algorithm>
#include <chrono>
#include <filesystem>
#include <string>
#include <thread>

using namespace std::chrono_literals;
using android::base::GetIntProperty;
using android::base::ParseInt;
using android::base::ReadFileToString;
using android::base::Trim;
using android::base::WriteStringToFd;

namespace {
constexpr char kTarget[] = "/sys/devices/virtual/hn_thermal/fan/fan_target_rpm";
constexpr int kAuto = -1;
constexpr char kFanDir[] = "/sys/devices/virtual/hn_thermal/fan/";

bool readRpm(const char* name, int* rpm) {
    std::string raw;
    return ReadFileToString(std::string(kFanDir) + name, &raw)
            && ParseInt(Trim(raw), rpm, 0, 100000);
}
void publish(const char* name, const std::string& value) {
    const std::string property = std::string("sys.cloyuri.fan.") + name;
    if (android::base::GetProperty(property, "") != value) {
        android::base::SetProperty(property, value);
    }
}
// Fan thermistor, in millidegrees Celsius. Start and stop thresholds add hysteresis.
constexpr int kStartTemp = 36000;
constexpr int kStopTemp = 33000;
constexpr int kMaxTemp = 46000;

std::string findFanThermistor() {
    std::error_code error;
    std::filesystem::directory_iterator zones("/sys/devices/virtual/thermal", error);
    auto end = std::filesystem::directory_iterator();
    for (; !error && zones != end; zones.increment(error)) {
        const auto& zone = zones->path();
        if (zone.filename().string().find("thermal_zone") != 0) continue;
        std::string type;
        if (ReadFileToString(zone / "type", &type) && Trim(type) == "fan") {
            return zone / "temp";
        }
    }
    return {};
}

int automaticTarget(int temp, int minRpm, int maxRpm, bool* spinning) {
    if (temp >= kStartTemp) *spinning = true;
    if (temp <= kStopTemp) *spinning = false;
    if (!*spinning) return 0;
    const int rise = std::clamp(temp, kStartTemp, kMaxTemp) - kStartTemp;
    const int extra = (maxRpm - minRpm) * rise / (kMaxTemp - kStartTemp);
    return minRpm + extra;
}

bool applyTarget(int requested) {
    std::string current;
    int rpm;
    if (ReadFileToString(kTarget, &current) && ParseInt(Trim(current), &rpm)
            && rpm == requested) {
        return true;
    }
    android::base::unique_fd fd(open(kTarget, O_WRONLY | O_CLOEXEC));
    return fd.ok() && WriteStringToFd(std::to_string(requested) + "\n", fd);
}
}  // namespace

int main(int, char** argv) {
    android::base::InitLogging(argv, android::base::LogdLogger());
    std::string sensor;
    bool spinning = false;
    bool sensorFailed = false;
    bool writeFailed = false;
    int mode = kAuto;
    for (;;) {
        int minRpm = 0, maxRpm = 0, actual = -1;
        const bool capable = readRpm("fan_min_rpm", &minRpm)
                && readRpm("fan_max_rpm", &maxRpm) && minRpm > 0 && maxRpm >= minRpm;
        publish("min", std::to_string(capable ? minRpm : 0));
        publish("max", std::to_string(capable ? maxRpm : 0));
        if (!readRpm("fan_speed_rpm", &actual)) actual = -1;
        publish("rpm", std::to_string(actual));
        if (!capable) {
            publish("status", "unavailable");
            std::this_thread::sleep_for(2s);
            continue;  // Never guess the hardware's supported RPM range.
        }
        const int request = GetIntProperty<int>("persist.sys.cloyuri.fan.target", kAuto);
        // Invalid persisted modes normalize to automatic, including hysteresis state.
        const int normalized = request >= 0 ? request : kAuto;
        int target = request > 0 ? std::clamp(request, minRpm, maxRpm) : request;
        if (normalized >= 0) {
            spinning = false;
        } else {
            if (mode != kAuto) spinning = false;
            target = maxRpm;
            if (sensor.empty()) sensor = findFanThermistor();
            std::string raw;
            int temp;
            const bool ok = !sensor.empty() && ReadFileToString(sensor, &raw)
                    && ParseInt(Trim(raw), &temp, -20000, 120000);
            if (ok) {
                target = automaticTarget(temp, minRpm, maxRpm, &spinning);
            } else {
                sensor.clear();
                spinning = true;
                if (!sensorFailed) LOG(WARNING) << "Fan thermistor unavailable; using high speed";
            }
            sensorFailed = !ok;
        }
        mode = normalized;
        const bool ok = applyTarget(target);
        if (!ok && !writeFailed) PLOG(ERROR) << "Could not set fan target";
        writeFailed = !ok;
        int applied = -1;
        const bool confirmed = ok && readRpm("fan_target_rpm", &applied) && applied == target;
        publish("status", !confirmed ? "write_failed"
                : normalized == kAuto && sensorFailed ? "sensor_failed" : "ready");
        publish("applied", std::to_string(confirmed ? applied : -1));
        std::this_thread::sleep_for(2s);
    }
}
