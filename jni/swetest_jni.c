/*
 * Author    Yura Krymlov
 * Created   2024-02
 * Version   2.10.04
 */
 
#include "swephexp.h"
#include "swetest_jni.h"
#include <stdlib.h>
#include <string.h>

/* the line of the old swe_test_main(String, StringBuilder) is copied here before it is split */
#define SWE_ARGS_SIZE 4096

char SWE_TMP[SWE_TMP_SIZE] = "";
char SWE_OUT[SWE_OUT_SIZE] = "";

static size_t swe_out_len = 0;
static int swe_out_full = 0;

void swe_out_reset(void) {
    swe_out_len = 0;
    swe_out_full = 0;
    SWE_OUT[0] = '\0';
    SWE_TMP[0] = '\0';
}

void swe_out_append(const char *text) {
    static const char TRUNCATED[] = "\n...[output truncated]\n";

    if (NULL == text || swe_out_full) return;

    size_t room = SWE_OUT_SIZE - sizeof(TRUNCATED) - swe_out_len;
    size_t len = strlen(text);

    if (len > room) {
        /* do not cut a UTF-8 character in two */
        while (room > 0 && ((unsigned char) text[room] & 0xC0) == 0x80) room--;
        memcpy(SWE_OUT + swe_out_len, text, room);
        swe_out_len += room;
        memcpy(SWE_OUT + swe_out_len, TRUNCATED, sizeof(TRUNCATED));
        swe_out_len += sizeof(TRUNCATED) - 1;
        swe_out_full = 1;
    } else {
        memcpy(SWE_OUT + swe_out_len, text, len + 1);
        swe_out_len += len;
    }
}

int swe_cli_run(int argc, char *argv[]) {
    int i, ret = 0;

    swe_out_reset();
    swe_test_init();

    /* swetest.c keeps its arguments in char[AS_MAXCH] and not every copy there is bounded
     * (-sidudef is a plain strcpy); a longer -edir would be cut without a word */
    for (i = 1; i < argc; i++) {
        if (strlen(argv[i]) >= AS_MAXCH) {
            snprintf(SWE_TMP, SWE_TMP_SIZE, "argument %d is longer than %d bytes\n", i, AS_MAXCH - 1);
            swe_out_append(SWE_TMP);
            ret = 1;
            break;
        }
    }

    if (0 == ret) ret = swe_test_main(argc, argv);

    /* the early returns of swe_test_main() skip swe_close(); a second call does no harm */
    swe_close();

    return ret;
}

/*
 * NewStringUTF() aborts under CheckJNI on bytes that are not modified UTF-8, and swetest
 * cuts strings at a byte count (illegal option, SWE_TMP). Such bytes become '?'.
 */
static void replace_invalid_utf8(char *text) {
    unsigned char *p = (unsigned char *) text;

    while (*p) {
        int i, n = *p < 0x80 ? 1 : (*p >= 0xC2 && *p <= 0xDF) ? 2 : (*p & 0xF0) == 0xE0 ? 3 : 0;
        for (i = 1; i < n; i++) if ((p[i] & 0xC0) != 0x80) n = 0;
        if (3 == n && 0xE0 == p[0] && p[1] < 0xA0) n = 0;
        if (0 == n) *p++ = '?';
        else p += n;
    }
}

void swe_out_to_builder(JNIEnv *env, jobject builder) {
    if (NULL == builder) return;

    jclass clazz = (*env)->GetObjectClass(env, builder);
    jmethodID mid = (*env)->GetMethodID(env, clazz, "append", "(Ljava/lang/String;)Ljava/lang/StringBuilder;");
    if (NULL == mid) return;

    replace_invalid_utf8(SWE_OUT);
    jstring text = (*env)->NewStringUTF(env, SWE_OUT);
    if (NULL == text) return;

    (*env)->CallObjectMethod(env, builder, mid, text);
}

static void throw_oom(JNIEnv *env) {
    if ((*env)->ExceptionCheck(env)) return;
    jclass clazz = (*env)->FindClass(env, "java/lang/OutOfMemoryError");
    if (NULL != clazz) (*env)->ThrowNew(env, clazz, "swetest arguments");
}

JNIEXPORT jbyteArray JNICALL Java_swisseph_SwissephTest_run(JNIEnv *env, jclass swetest, jobjectArray jargs) {
    char name[] = "swetest";
    jbyteArray result = NULL;
    int i, ok = 1, argc = 1 + ((NULL != jargs) ? (*env)->GetArrayLength(env, jargs) : 0);
    char **argv = calloc((size_t) argc + 1, sizeof(char *));

    if (NULL == argv) {
        throw_oom(env);
        return NULL;
    }

    argv[0] = name;

    for (i = 1; ok && i < argc; i++) {
        jstring jarg = (jstring) (*env)->GetObjectArrayElement(env, jargs, i - 1);
        const char *arg = (NULL != jarg) ? (*env)->GetStringUTFChars(env, jarg, NULL) : "";
        argv[i] = (NULL != arg) ? strdup(arg) : NULL;
        ok = NULL != argv[i];
        if (NULL != jarg && NULL != arg) (*env)->ReleaseStringUTFChars(env, jarg, arg);
        (*env)->DeleteLocalRef(env, jarg);
    }

    if (ok) {
        jbyte code = (jbyte) swe_cli_run(argc, argv);
        result = (*env)->NewByteArray(env, (jsize) swe_out_len + 1);
        if (NULL != result) {
            (*env)->SetByteArrayRegion(env, result, 0, 1, &code);
            (*env)->SetByteArrayRegion(env, result, 1, (jsize) swe_out_len, (const jbyte *) SWE_OUT);
        }
    } else {
        throw_oom(env);
    }

    for (i = 1; i < argc; i++) free(argv[i]);
    free(argv);

    return result;
}

JNIEXPORT jint JNICALL Java_swisseph_SwissephTest_swe_1test_1main(JNIEnv *env, jclass swetest, jstring jargs, jobject sout) {
    static const char SPACES[] = " \t\r\n";
    char name[] = "swetest";
    char args[SWE_ARGS_SIZE] = "";
    char *argv[SWE_ARGS_SIZE / 2 + 2];      /* an argument takes two bytes at least */
    int argc = 1;

    if (NULL != jargs) {
        const char *cargs = (*env)->GetStringUTFChars(env, jargs, NULL);
        if (NULL == cargs) return ERR;
        strncpy(args, cargs, SWE_ARGS_SIZE - 1);
        (*env)->ReleaseStringUTFChars(env, jargs, cargs);
    }

    argv[0] = name;
    char *p = strtok(args, SPACES);

    /* the first word is the program name, unless it is an option already */
    if (NULL != p && '-' != *p && '+' != *p) p = strtok(NULL, SPACES);

    for (; NULL != p; p = strtok(NULL, SPACES)) argv[argc++] = p;
    argv[argc] = NULL;

    int ret = swe_cli_run(argc, argv);
    swe_out_to_builder(env, sout);

    return ret;
}
