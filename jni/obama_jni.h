/* JNI glue of obama.c, written by hand; the output goes to SWE_OUT of swetest_jni.c */
#include "swetest_jni.h"

#ifndef _Included_swisseph_Obama
#define _Included_swisseph_Obama
#ifdef __cplusplus
extern "C" {
#endif

/* obama.c: main() renamed */
int obama_test_main(int argc, char *argv[]);

JNIEXPORT jint JNICALL Java_swisseph_SwissephTest_obama_1test_1main(JNIEnv *, jclass, jstring, jobject);

#ifdef __cplusplus
}
#endif
#endif
