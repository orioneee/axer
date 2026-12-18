#include "AxerCrash.h"

#include <dlfcn.h>
#include <execinfo.h>
#include <fcntl.h>
#include <mach/mach.h>
#include <mach-o/dyld.h>
#include <mach-o/getsect.h>
#include <signal.h>
#include <stdatomic.h>
#include <stdbool.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <sys/ucontext.h>
#include <time.h>
#include <unistd.h>

// Only async-signal-safe calls are allowed in the handler, so everything it needs is prepared here.
static char report_path[1024];
static char report_header[512];
static atomic_bool is_reported;

static const int fatal_signals[] = {SIGABRT, SIGBUS, SIGFPE, SIGILL, SIGSEGV, SIGTRAP};
static const char *const signal_names[] = {"SIGABRT", "SIGBUS", "SIGFPE", "SIGILL", "SIGSEGV", "SIGTRAP"};
#define SIGNAL_COUNT (sizeof(fatal_signals) / sizeof(fatal_signals[0]))
static struct sigaction previous[SIGNAL_COUNT];

// The start of crashreporter_annotations_t: where the Swift runtime leaves the text of a fatalError.
struct crash_annotations {
    uint64_t version;
    uint64_t message;
};
static const struct crash_annotations *swift_annotations;

static void write_text(int fd, const char *text) {
    size_t left = strlen(text);
    while (left > 0) {
        ssize_t written = write(fd, text, left);
        if (written <= 0) return;
        text += written;
        left -= (size_t)written;
    }
}

static void write_number(int fd, uint64_t value) {
    char digits[21];
    char *start = digits + sizeof(digits) - 1;
    *start = 0;
    do {
        *--start = (char)('0' + value % 10);
        value /= 10;
    } while (value > 0);
    write_text(fd, start);
}

#ifdef __arm64__
static bool same_function(uintptr_t a, uintptr_t b) {
    Dl_info first, second;
    return dladdr((void *)a, &first) && dladdr((void *)b, &second) && first.dli_saddr == second.dli_saddr;
}
#endif

/// The stack of the code that crashed. backtrace() would start in the signal handler, and on iOS 16 it
/// doesn't get past the handler's own stack.
static int crashed_stack(const ucontext_t *context, void **frames, int capacity) {
    int count = 0;
#ifdef __arm64__
    const uintptr_t address_mask = 0x00007fffffffffff; // Swift marks async frames in the high bits.
    uintptr_t pc = __darwin_arm_thread_state64_get_pc(context->uc_mcontext->__ss);
    uintptr_t caller = __darwin_arm_thread_state64_get_lr(context->uc_mcontext->__ss) & address_mask;
    uintptr_t frame = __darwin_arm_thread_state64_get_fp(context->uc_mcontext->__ss) & address_mask;
    frames[count++] = (void *)pc;
    while (frame && count < capacity) {
        // The memory may be damaged, and reading it directly would crash again.
        uintptr_t record[2] = {0}; // the previous frame, the return address
        vm_size_t size = 0;
        if (vm_read_overwrite(mach_task_self(), frame, sizeof(record), (vm_address_t)record, &size)) break;
        uintptr_t previous = record[0] & address_mask, return_address = record[1] & address_mask;
        // A function that calls nothing has no frame: its caller is only in the link register.
        if (count == 1 && caller && caller != return_address && !same_function(pc, caller)) {
            frames[count++] = (void *)caller;
        }
        if (!return_address) break;
        if (count < capacity) frames[count++] = (void *)return_address;
        if (previous <= frame) break;
        frame = previous;
    }
#endif
    return count;
}

static void write_report(const char *name, const ucontext_t *context) {
    int fd = open(report_path, O_WRONLY | O_CREAT | O_TRUNC, 0600);
    if (fd < 0) return;
    write_text(fd, report_header);
    write_text(fd, "\nname=");
    write_text(fd, name);
    write_text(fd, "\ntime=");
    struct timespec now = {0};
    clock_gettime(CLOCK_REALTIME, &now);
    write_number(fd, (uint64_t)now.tv_sec * 1000 + (uint64_t)now.tv_nsec / 1000000);
    write_text(fd, "\n\n");
    if (swift_annotations && swift_annotations->message) {
        write_text(fd, (const char *)swift_annotations->message);
    }
    write_text(fd, "\n--stack--\n");
    void *frames[128];
    backtrace_symbols_fd(frames, crashed_stack(context, frames, 128), fd);
    close(fd);
}

static void handle_signal(int signal, siginfo_t *info, void *context) {
    size_t index = 0;
    while (index < SIGNAL_COUNT - 1 && fatal_signals[index] != signal) index++;
    if (!atomic_exchange(&is_reported, true)) write_report(signal_names[index], context);
    for (size_t i = 0; i < SIGNAL_COUNT; i++) sigaction(fatal_signals[i], &previous[i], NULL);
    // Delivered to the previous handler as soon as this one returns.
    raise(signal);
}

static void find_swift_annotations(void) {
    static const char suffix[] = "/libswiftCore.dylib";
    for (uint32_t i = 0; i < _dyld_image_count(); i++) {
        const char *name = _dyld_get_image_name(i);
        size_t length = name ? strlen(name) : 0;
        if (length < sizeof(suffix) || strcmp(name + length - (sizeof(suffix) - 1), suffix) != 0) continue;
        const struct mach_header_64 *header = (const struct mach_header_64 *)_dyld_get_image_header(i);
        const char *const segments[] = {"__DATA", "__DATA_DIRTY"};
        for (int s = 0; s < 2 && !swift_annotations; s++) {
            unsigned long size = 0;
            uint8_t *section = getsectiondata(header, segments[s], "__crash_info", &size);
            if (section && size >= sizeof(struct crash_annotations)) {
                swift_annotations = (const struct crash_annotations *)section;
            }
        }
        return;
    }
}

void axer_crash_install(const char *path, const char *header) {
    strlcpy(report_path, path, sizeof(report_path));
    strlcpy(report_header, header, sizeof(report_header));
    find_swift_annotations();

    // A stack overflow leaves no room for the handler on the thread's own stack. The replacement belongs to
    // the calling thread, so overflows are reported only there: call this on the main thread.
    stack_t stack = {.ss_sp = malloc(SIGSTKSZ * 4), .ss_size = SIGSTKSZ * 4, .ss_flags = 0};
    if (stack.ss_sp) sigaltstack(&stack, NULL);

    struct sigaction action = {0};
    action.sa_sigaction = handle_signal;
    action.sa_flags = SA_SIGINFO | SA_ONSTACK;
    sigemptyset(&action.sa_mask);
    for (size_t i = 0; i < SIGNAL_COUNT; i++) sigaction(fatal_signals[i], &action, &previous[i]);
}

void axer_crash_mark_reported(void) {
    atomic_store(&is_reported, true);
}
