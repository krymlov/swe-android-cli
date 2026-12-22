/* JNI glue of swisseph.SwissephTest, written by hand */
#include <jni.h>

#ifndef _Included_swisseph_SwissephTest
#define _Included_swisseph_SwissephTest
#ifdef __cplusplus
extern "C" {
#endif

/* zero-initialised: a page of it takes memory only once an output reaches it */
#define SWE_OUT_SIZE (8 * 1024 * 1024)
#define SWE_TMP_SIZE 1024

extern char SWE_OUT[];
extern char SWE_TMP[];

/*
 * Appends to SWE_OUT with a bounds check and stops at SWE_OUT_SIZE, leaving a
 * "...[output truncated]" marker. A plain strcat() here is a buffer overflow: one
 * swetest step prints about 300 bytes, so -n30000 already passes 8 MB.
 */
void swe_out_append(const char *text);

/* forgets the buffers, called before every run */
void swe_out_reset(void);

/* swetest.c: main() renamed, plus the reset of all its static state */
int swe_test_main(int argc, char *argv[]);
void swe_test_init(void);

/*
 * One complete run, argv[0] being the program name: swe_test_init(), the command with its output
 * in SWE_OUT, swe_close(). Everything here is global while the state of the Swiss Ephemeris belongs
 * to the thread: call it from one and the same thread only.
 */
int swe_cli_run(int argc, char *argv[]);

/* builder.append(SWE_OUT) */
void swe_out_to_builder(JNIEnv *env, jobject builder);

/* run(String[] args): args without the program name; returns the exit code in the first
 * byte, then the output in UTF-8 */
JNIEXPORT jbyteArray JNICALL Java_swisseph_SwissephTest_run(JNIEnv *, jclass, jobjectArray);

JNIEXPORT jint JNICALL Java_swisseph_SwissephTest_swe_1test_1main(JNIEnv *, jclass, jstring, jobject);

#ifdef __cplusplus
}
#endif
#endif
