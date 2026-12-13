#include <aidl/android/hardware/security/keymint/IRemotelyProvisionedComponent.h>
#include <android/binder_manager.h>
#include <cstdio>
#include <string>
#include <vector>
using aidl::android::hardware::security::keymint::IRemotelyProvisionedComponent;
using aidl::android::hardware::security::keymint::MacedPublicKey;
int main(int argc, char** argv) {
    if (argc != 2 || (std::string(argv[1]) != "default" && std::string(argv[1]) != "strongbox"))
        return 2;
    std::string name = std::string(IRemotelyProvisionedComponent::descriptor) + "/" + argv[1];
    auto service = IRemotelyProvisionedComponent::fromBinder(
            ndk::SpAIBinder(AServiceManager_checkService(name.c_str())));
    if (!service) return 3;
    MacedPublicKey key;
    std::vector<uint8_t> privateBlob;
    auto status = service->generateEcdsaP256KeyPair(false, &key, &privateBlob);
    std::printf("generate_exception=%d generate_error=%d public_bytes=%zu blob_bytes=%zu\n",
            status.getExceptionCode(), status.getServiceSpecificError(),
            key.macedKey.size(), privateBlob.size());
    std::fflush(stdout);
    if (!status.isOk()) return 4;
    std::vector<uint8_t> csr;
    const std::vector<uint8_t> challenge{'C','l','o','y','u','r','i'};
    status = service->generateCertificateRequestV2({key}, challenge, &csr);
    std::printf("csr_exception=%d csr_error=%d csr_bytes=%zu\n",
            status.getExceptionCode(), status.getServiceSpecificError(), csr.size());
    // Do not persist or print either private-key blobs or device identity material.
    return status.isOk() ? 0 : 5;
}
