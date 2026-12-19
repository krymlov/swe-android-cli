/*
 * Author    Yura Krymlov
 * Created   2025-12
 * Version   2.10.04
 */
 
#include "swephexp.h"
#include "obama_jni.h"

/* obama.c takes no arguments, so the line from Java is not read */
JNIEXPORT jint JNICALL Java_swisseph_SwissephTest_obama_1test_1main(JNIEnv *env, jclass swetest, jstring jargs, jobject sout) {
    swe_out_reset();

    int ret = obama_test_main(0, NULL);
    swe_close();

    swe_out_to_builder(env, sout);

    return ret;
}
