#ifndef AXER_CRASH_H
#define AXER_CRASH_H

/// Writes a report to `path` when the process dies from a fatal signal, then lets the previous handler
/// (a crash reporter, or the system) take over. `header` is copied to the start of the report.
void axer_crash_install(const char *path, const char *header);

/// The crash is already reported (an uncaught NSException ends in SIGABRT): ignore the signal.
void axer_crash_mark_reported(void);

#endif
