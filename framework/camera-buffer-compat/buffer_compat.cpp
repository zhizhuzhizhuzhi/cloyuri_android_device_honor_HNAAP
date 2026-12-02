// HNAAP CHI cache compatibility: publish only a real successfully allocated
// RawSit buffer back to the exact pending target from which it was copied.
// The diagnostic variant traces the same calls and enables repair explicitly.
#include <dlfcn.h>
#include <android/log.h>
#include <cstdint>
#include <cinttypes>
#include <cstdlib>
#include <cstring>
#include <sys/system_properties.h>

#ifdef HONOR_BUFFER_CACHE_FIX
#define TRACE_LOG(...) ((void)0)
#else
#define TRACE_LOG(...) __android_log_print(ANDROID_LOG_ERROR, "HonorBufferTrace", __VA_ARGS__)
#endif


struct PendingTarget { void* stream; void* source; void** local; };
static thread_local PendingTarget pending{};
static void* const pendingBuffer = reinterpret_cast<void*>(static_cast<uintptr_t>(-1));


using Allocator = int (*)(void*, void*, void**, const char*, uint64_t, int, int, int);
extern "C" int honorTraceAllocator(void*, void*, void**, const char*, uint64_t, int, int, int)
    asm("_ZN22CHXStreamBufferManager21StreamBufferAllocatorEPvPN7Spectra16camera3_stream_tERS0_PKcmiii");
extern "C" int honorTraceAllocator(void* manager, void* stream, void** buffer,
        const char* requestor, uint64_t requestId, int stall, int clone, int mode) {
    void* library = dlopen("libcamxcoreutils.so", RTLD_NOW | RTLD_NOLOAD);
    auto original = library == nullptr ? nullptr : reinterpret_cast<Allocator>(dlsym(library,
            "_ZN22CHXStreamBufferManager21StreamBufferAllocatorEPvPN7Spectra16camera3_stream_tERS0_PKcmiii"));
    if (original == nullptr) {
        __android_log_print(ANDROID_LOG_ERROR, "HonorBufferTrace", "Cannot resolve allocator: %s", dlerror());
        if (library != nullptr) dlclose(library);
        return -1;
    }
    TRACE_LOG("BEFORE manager=%p stream=%p buffer=%p requestor=%s request=%" PRIu64 " flags=%d,%d,%d",
            manager, stream, buffer == nullptr ? nullptr : *buffer,
            requestor == nullptr ? "(null)" : requestor, requestId, stall, clone, mode);
    const int status = original(manager, stream, buffer, requestor, requestId, stall, clone, mode);
    TRACE_LOG("AFTER status=%d buffer=%p",
            status, buffer == nullptr ? nullptr : *buffer);
    const PendingTarget target = pending;
    pending = {};
#ifdef HONOR_BUFFER_CACHE_FIX
    static const bool repairEnabled = [] {
        char device[PROP_VALUE_MAX] = {};
        __system_property_get("ro.product.device", device);
        return strcmp(device, "HNAAP") == 0;
    }();
#else
    const char* repair = getenv("HONOR_BUFFER_CACHE_REPAIR");
    const bool repairEnabled = repair != nullptr && strcmp(repair, "1") == 0;
#endif
    if (repairEnabled && status == 0 &&
            requestor != nullptr && strcmp(requestor, "RawSit") == 0 &&
            buffer != nullptr && *buffer != nullptr && *buffer != pendingBuffer &&
            target.local == buffer && target.stream == stream && target.source != nullptr) {
        auto* cached = reinterpret_cast<void**>(static_cast<char*>(target.source) + 0x18);
        void* expected = pendingBuffer;
        const bool stored = __atomic_compare_exchange_n(cached, &expected, *buffer, false,
                __ATOMIC_RELEASE, __ATOMIC_ACQUIRE);
#ifdef HONOR_BUFFER_CACHE_FIX
        if (stored) __android_log_print(ANDROID_LOG_INFO, "HonorBufferCompat",
                "Published allocated RawSit buffer to its pending target");
#else
        TRACE_LOG("CACHE_COMMIT stored=%d cache=%p allocated=%p previous=%p",
                stored, target.source, *buffer, expected);
#endif
    }
    dlclose(library);
    return status;
}

// The closed HNAAP CHI ABI uses 0xd0-byte ChiStreamBuffer records. Resolve
// the original target object through its own API; never invent a buffer.
using FeatureGet = int (*)(void*, void*, uint64_t, void*, void*);
using ManagerGet = void* (*)(void*);
using TargetGet = void* (*)(void*, void*, uint64_t);
extern "C" int honorTraceFeatureGet(void*, void*, uint64_t, void*, void*)
    asm("_ZNK15ChiFeature2Base15GetStreamBufferEPvmP15ChiStreamBufferP24ChiFeature2RequestObject");
extern "C" int honorTraceFeatureGet(void* feature, void* handle, uint64_t key,
        void* output, void* request) {
    void* library = dlopen("com.qti.chi.override.so", RTLD_NOW | RTLD_NOLOAD);
    auto original = library == nullptr ? nullptr : reinterpret_cast<FeatureGet>(dlsym(library,
            "_ZNK15ChiFeature2Base15GetStreamBufferEPvmP15ChiStreamBufferP24ChiFeature2RequestObject"));
    if (original == nullptr) {
        if (library != nullptr) dlclose(library);
        return -1;
    }
    const int status = original(feature, handle, key, output, request);
    if (status == 0 && output != nullptr &&
            *static_cast<uint32_t*>(output) == 0xd0) {
        auto* local = reinterpret_cast<void**>(static_cast<char*>(output) + 0x18);
        if (*local == pendingBuffer) {
            auto managerGet = reinterpret_cast<ManagerGet>(dlsym(library,
                    "_ZN22ChiTargetBufferManager22GetTargetBufferManagerEPv"));
            auto targetGet = reinterpret_cast<TargetGet>(dlsym(library,
                    "_ZN22ChiTargetBufferManager9GetTargetEPvm"));
            void* manager = managerGet == nullptr ? nullptr : managerGet(handle);
            void* source = manager == nullptr || targetGet == nullptr ? nullptr
                    : targetGet(manager, handle, key);
            if (source != nullptr && *static_cast<uint32_t*>(source) == 0xd0) {
                void* sourceStream = *reinterpret_cast<void**>(static_cast<char*>(source) + 8);
                void* localStream = *reinterpret_cast<void**>(static_cast<char*>(output) + 8);
                void* sourceBuffer = *reinterpret_cast<void**>(static_cast<char*>(source) + 0x18);
                if (sourceStream == localStream && sourceBuffer == pendingBuffer) {
                    pending = {localStream, source, local};
                    TRACE_LOG("PENDING_TARGET source=%p local=%p stream=%p key=%" PRIu64,
                            source, local, localStream, key);
                }
            }
        }
    }
    dlclose(library);
    return status;
}
