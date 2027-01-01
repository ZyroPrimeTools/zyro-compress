/* Zyro Compress MP3 encoder bridge (Step 11).
 * Thin JNI wrapper over the LAME MP3 encoding library
 * (https://lame.sourceforge.io), LGPL v2. LAME source is
 * not vendored in this repo; tools/build_lame.sh builds
 * libzyrolame.so from the official LAME 3.100 release.
 * This wrapper itself is Zyro Compress code (Zayed Ali).
 */
#include <jni.h>
#include <stdlib.h>
#include <string.h>
#include "lame.h"

JNIEXPORT jlong JNICALL
Java_com_zyro_compress_LameMp3_nativeInit(JNIEnv *env, jclass cls,
        jint sampleRate, jint channels, jint kbps) {
    (void) env; (void) cls;
    lame_t gfp = lame_init();
    if (!gfp) return 0;
    lame_set_in_samplerate(gfp, sampleRate);
    lame_set_num_channels(gfp, channels);
    lame_set_brate(gfp, kbps);
    lame_set_mode(gfp, channels == 1 ? MONO : JOINT_STEREO);
    lame_set_quality(gfp, 2); /* high quality, quality first */
    lame_set_write_id3tag_automatic(gfp, 0); /* we write ID3 */
    if (lame_init_params(gfp) < 0) {
        lame_close(gfp);
        return 0;
    }
    return (jlong) (intptr_t) gfp;
}

/* Interleaved PCM16 in, MP3 bytes out. Returns bytes written,
 * or -1 on error. out must hold 1.25*frames + 7200 bytes. */
JNIEXPORT jint JNICALL
Java_com_zyro_compress_LameMp3_nativeEncode(JNIEnv *env, jclass cls,
        jlong handle, jshortArray pcm, jint frames,
        jbyteArray out) {
    (void) cls;
    lame_t gfp = (lame_t) (intptr_t) handle;
    if (!gfp || frames < 0) return -1;
    jshort *in = (*env)->GetShortArrayElements(env, pcm, NULL);
    jbyte *buf = (*env)->GetByteArrayElements(env, out, NULL);
    if (!in || !buf) {
        if (in) (*env)->ReleaseShortArrayElements(env, pcm, in,
            JNI_ABORT);
        if (buf) (*env)->ReleaseByteArrayElements(env, out, buf,
            JNI_ABORT);
        return -1;
    }
    int channels = lame_get_num_channels(gfp);
    int written;
    if (channels == 1) {
        written = lame_encode_buffer(gfp, in, in, frames,
            (unsigned char *) buf,
            (*env)->GetArrayLength(env, out));
    } else {
        written = lame_encode_buffer_interleaved(gfp, in, frames,
            (unsigned char *) buf,
            (*env)->GetArrayLength(env, out));
    }
    (*env)->ReleaseShortArrayElements(env, pcm, in, JNI_ABORT);
    (*env)->ReleaseByteArrayElements(env, out, buf, 0);
    return written;
}

JNIEXPORT jint JNICALL
Java_com_zyro_compress_LameMp3_nativeFlush(JNIEnv *env, jclass cls,
        jlong handle, jbyteArray out) {
    (void) cls;
    lame_t gfp = (lame_t) (intptr_t) handle;
    if (!gfp) return -1;
    jbyte *buf = (*env)->GetByteArrayElements(env, out, NULL);
    if (!buf) return -1;
    int written = lame_encode_flush(gfp,
        (unsigned char *) buf, (*env)->GetArrayLength(env, out));
    (*env)->ReleaseByteArrayElements(env, out, buf, 0);
    return written;
}

JNIEXPORT void JNICALL
Java_com_zyro_compress_LameMp3_nativeClose(JNIEnv *env, jclass cls,
        jlong handle) {
    (void) env; (void) cls;
    lame_t gfp = (lame_t) (intptr_t) handle;
    if (gfp) lame_close(gfp);
}

JNIEXPORT jstring JNICALL
Java_com_zyro_compress_LameMp3_nativeVersion(JNIEnv *env,
        jclass cls) {
    (void) cls;
    return (*env)->NewStringUTF(env, get_lame_version());
}
