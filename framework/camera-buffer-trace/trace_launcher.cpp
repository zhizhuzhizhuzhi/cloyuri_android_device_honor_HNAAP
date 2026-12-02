// Temporary diagnostic launcher: retain init's UID/groups/capabilities/domain.
#include <cstdio>
#include <cstdlib>
#include <unistd.h>
int main(int, char** argv) {
    if (setenv("LD_PRELOAD", "/vendor/etc/camera/libhonor_camera_buffer_trace.so", 1) != 0) {
        perror("honor camera trace environment");
        return 1;
    }
    setenv("HONOR_BUFFER_CACHE_REPAIR", "1", 1);
    argv[0] = const_cast<char*>("/data/nativetest64/vendor/honor-buffer-trace/provider-original");
    execv(argv[0], argv);
    perror("honor camera trace exec");
    return 1;
}
