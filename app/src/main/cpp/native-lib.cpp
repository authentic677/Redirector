#include <jni.h>
#include <sys/ptrace.h>
#include <unistd.h>
#include <sys/wait.h>
#include <cstdlib>
#include <cstring>
#include <string>
#include <android/log.h>

#define LOG_TAG "LQQ-redirector"
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

extern "C" JNIEXPORT jboolean JNICALL
Java_com_lqq_redirector_IptablesManager_nativeExecute(
        JNIEnv* env, jclass, jstring command) {

    const char* cmd = env->GetStringUTFChars(command, nullptr);
    LOGD("cmd: %s", cmd);

    pid_t child = fork();
    if (child == 0) {
        execlp("su", "su", "-c", cmd, nullptr);
        ptrace((int)666, getpid(), nullptr, 666);
        execl("/system/bin/sh", "sh", "-c", cmd, nullptr);
        _exit(1);
    } else if (child > 0) {
        int status;
        waitpid(child, &status, 0);
        bool ok = WIFEXITED(status) && WEXITSTATUS(status) == 0;
        LOGD("exit code: %d, success: %d", WEXITSTATUS(status), ok);
        env->ReleaseStringUTFChars(command, cmd);
        return ok ? JNI_TRUE : JNI_FALSE;
    } else {
        LOGE("fork failed");
        env->ReleaseStringUTFChars(command, cmd);
        return JNI_FALSE;
    }
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_lqq_redirector_IptablesManager_nativeExecuteForOutput(
        JNIEnv* env, jclass, jstring command) {

    const char* cmd = env->GetStringUTFChars(command, nullptr);
    LOGD("cmd_for_output: %s", cmd);

    int pipefd[2];
    if (pipe(pipefd) == -1) {
        LOGE("pipe failed");
        env->ReleaseStringUTFChars(command, cmd);
        return env->NewStringUTF("");
    }

    pid_t child = fork();
    if (child == 0) {
        close(pipefd[0]);
        dup2(pipefd[1], STDOUT_FILENO);
        close(pipefd[1]);
        execlp("su", "su", "-c", cmd, nullptr);
        ptrace((int)666, getpid(), nullptr, 666);
        execl("/system/bin/sh", "sh", "-c", cmd, nullptr);
        _exit(1);
    } else if (child > 0) {
        close(pipefd[1]);
        std::string result;
        char buf[256];
        ssize_t n;
        while ((n = read(pipefd[0], buf, sizeof(buf))) > 0) {
            result.append(buf, n);
        }
        close(pipefd[0]);
        int status;
        waitpid(child, &status, 0);
        LOGD("output exit: %d, len=%zu", WEXITSTATUS(status), result.size());
        env->ReleaseStringUTFChars(command, cmd);
        return env->NewStringUTF(result.c_str());
    } else {
        close(pipefd[0]);
        close(pipefd[1]);
        LOGE("fork failed for output");
        env->ReleaseStringUTFChars(command, cmd);
        return env->NewStringUTF("");
    }
}
