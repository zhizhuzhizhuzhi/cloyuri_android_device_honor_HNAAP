#include <aidl/android/hardware/gatekeeper/IGatekeeper.h>
#include <android/binder_manager.h>
#include <sys/random.h>
#include <cstdio>
#include <vector>

using aidl::android::hardware::gatekeeper::IGatekeeper;
using aidl::android::hardware::gatekeeper::GatekeeperEnrollResponse;
using aidl::android::hardware::gatekeeper::GatekeeperVerifyResponse;

int main() {
    // Diagnostic namespace, separate from Android user IDs and synthetic-password IDs.
    constexpr int32_t uid = 0x434c5901;
    auto service = IGatekeeper::fromBinder(ndk::SpAIBinder(
            AServiceManager_checkService("android.hardware.gatekeeper.IGatekeeper/default")));
    if (!service) { std::puts("service_available=false"); return 1; }
    std::vector<uint8_t> credential(32);
    if (getrandom(credential.data(), credential.size(), 0) !=
            static_cast<ssize_t>(credential.size())) return 2;
    GatekeeperEnrollResponse enrolled;
    auto enroll = service->enroll(uid, {}, {}, credential, &enrolled);
    std::printf("test_uid=%d enroll_exception=%d enroll_error=%d enroll_status=%d\n",
            uid, enroll.getExceptionCode(), enroll.getServiceSpecificError(), enrolled.statusCode);
    if (!enroll.isOk() || enrolled.statusCode < 0 || enrolled.data.empty()) return 3;
    constexpr int64_t challenge = 0x434c5901;
    GatekeeperVerifyResponse verified;
    auto verify = service->verify(uid, challenge, enrolled.data, credential, &verified);
    bool valid = verify.isOk() && verified.statusCode >= 0
            && verified.hardwareAuthToken.challenge == challenge
            && verified.hardwareAuthToken.userId != 0
            && !verified.hardwareAuthToken.mac.empty();
    std::printf("verify_exception=%d verify_error=%d verify_status=%d auth_token_valid=%s\n",
            verify.getExceptionCode(), verify.getServiceSpecificError(),
            verified.statusCode, valid ? "true" : "false");
    auto cleanup = service->deleteUser(uid);
    std::printf("cleanup_exception=%d cleanup_error=%d\n",
            cleanup.getExceptionCode(), cleanup.getServiceSpecificError());
    return valid && cleanup.isOk() ? 0 : 4;
}
