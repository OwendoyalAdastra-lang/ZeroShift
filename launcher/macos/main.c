#define PY_SSIZE_T_CLEAN
#include <Python.h>

#include <limits.h>
#include <mach-o/dyld.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include <sys/wait.h>

/* Prefix of the python.org 3.14 framework. The app binary is not inside that
 * framework, so the embedded interpreter will not find the stdlib on its own. */
static const char *PYTHON_HOME = "/Library/Frameworks/Python.framework/Versions/3.14";

static void show_dialog(const char *message) {
	pid_t pid = fork();
	if (pid == 0) {
		execl(
			"/usr/bin/osascript",
			"osascript",
			"-e",
			"on run argv",
			"-e",
			"display dialog (item 1 of argv) with title \"MyPvPClient\" buttons {\"OK\"} default button 1 with icon caution",
			"-e",
			"end run",
			message,
			(char *)NULL
		);
		_exit(127);
	}
	if (pid > 0) {
		int status = 0;
		waitpid(pid, &status, 0);
	}
}

static void copy_executable(char *out, size_t out_len) {
	char raw[PATH_MAX];
	uint32_t size = (uint32_t)sizeof(raw);
	if (_NSGetExecutablePath(raw, &size) != 0) {
		snprintf(out, out_len, "/Users/skye/mypvpclient/MyPvPClient.app/Contents/MacOS/MyPvPClient");
		return;
	}
	char resolved[PATH_MAX];
	if (realpath(raw, resolved) == NULL) {
		snprintf(out, out_len, "%s", raw);
		return;
	}
	snprintf(out, out_len, "%s", resolved);
}

static int run_bootstrap(const char *executable) {
	char mac_dir[PATH_MAX];
	snprintf(mac_dir, sizeof(mac_dir), "%s", executable);
	char *slash = strrchr(mac_dir, '/');
	if (slash != NULL) {
		*slash = '\0';
	}

	char boot[PATH_MAX];
	snprintf(boot, sizeof(boot), "%s/../Resources/bootstrap.py", mac_dir);
	char resolved[PATH_MAX];
	if (realpath(boot, resolved) == NULL) {
		show_dialog("MyPvPClient is missing Resources/bootstrap.py.");
		return 1;
	}

	FILE *file = fopen(resolved, "r");
	if (file == NULL) {
		show_dialog("MyPvPClient could not read its bootstrap script.");
		return 1;
	}

	/* closeit = 1 closes the file. SystemExit is handled inside the script. */
	int rc = PyRun_SimpleFileExFlags(file, resolved, 1, NULL);
	return rc == 0 ? 0 : 1;
}

int main(int argc, char **argv) {
	char executable[PATH_MAX];
	copy_executable(executable, sizeof(executable));
	setenv("MYPVP_EXECUTABLE", executable, 1);

	PyConfig config;
	PyStatus status;
	PyConfig_InitPythonConfig(&config);
	config.parse_argv = 0;
	config.install_signal_handlers = 1;

	status = PyConfig_SetBytesString(&config, &config.home, PYTHON_HOME);
	if (PyStatus_Exception(status)) {
		goto fail;
	}
	status = PyConfig_SetBytesString(&config, &config.program_name, executable);
	if (PyStatus_Exception(status)) {
		goto fail;
	}
	status = PyConfig_SetBytesArgv(&config, argc, argv);
	if (PyStatus_Exception(status)) {
		goto fail;
	}

	status = Py_InitializeFromConfig(&config);
	if (PyStatus_Exception(status)) {
		goto fail;
	}
	PyConfig_Clear(&config);

	int rc = run_bootstrap(executable);
	if (Py_FinalizeEx() < 0 && rc == 0) {
		rc = 1;
	}
	return rc;

fail:
	PyConfig_Clear(&config);
	show_dialog("MyPvPClient could not start Python 3.14. The python.org framework is required at /Library/Frameworks/Python.framework/Versions/3.14.");
	return 1;
}
