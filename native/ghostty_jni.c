#include <jni.h>
#include <pthread.h>
#include <stdbool.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <android/log.h>

#include <ghostty/vt.h>

#define LOG_TAG "RexPalGhostty"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

#define CELL_FLAG_WIDE      (1 << 16)
#define CELL_FLAG_TAIL      (1 << 17)
#define CELL_FLAG_HYPERLINK (1 << 18)

static JavaVM* g_jvm = NULL;
static jclass g_bridge_cls = NULL;
static jmethodID g_decode_png_mid = NULL;

typedef struct {
    pthread_mutex_t lock;
    pthread_mutex_t render_lock;
    GhosttyTerminal term;
    GhosttyRenderState render_state;
    GhosttyRenderStateRowIterator row_iter;
    GhosttyRenderStateRowCells row_cells;
    GhosttyRenderStateImageIterator img_iter;
    bool has_colors;
    GhosttyColorRgb fg;
    GhosttyColorRgb bg;
    GhosttyColorRgb cursor;
    GhosttyColorRgb palette[256];
} RexTerminalCtx;

static inline GhosttyColorRgb rgb_from_int(jint rgb) {
    GhosttyColorRgb c;
    c.r = (uint8_t)((rgb >> 16) & 0xFF);
    c.g = (uint8_t)((rgb >> 8) & 0xFF);
    c.b = (uint8_t)(rgb & 0xFF);
    return c;
}

static inline jint argb_from_rgb(GhosttyColorRgb c) {
    return (jint)(0xFF000000u | ((uint32_t)c.r << 16) | ((uint32_t)c.g << 8) | (uint32_t)c.b);
}

static void init_xterm_256_tail(GhosttyColorRgb palette[256]) {
    static const uint8_t levels[6] = { 0, 95, 135, 175, 215, 255 };
    int idx = 16;
    for (int r = 0; r < 6; r++) {
        for (int g = 0; g < 6; g++) {
            for (int b = 0; b < 6; b++) {
                palette[idx].r = levels[r];
                palette[idx].g = levels[g];
                palette[idx].b = levels[b];
                idx++;
            }
        }
    }
    for (int i = 0; i < 24; i++) {
        uint8_t v = (uint8_t)(8 + i * 10);
        palette[232 + i].r = v;
        palette[232 + i].g = v;
        palette[232 + i].b = v;
    }
}

static void apply_saved_colors(RexTerminalCtx* ctx) {
    if (!ctx->term || !ctx->has_colors) return;
    ghostty_terminal_set(ctx->term, GHOSTTY_TERMINAL_OPT_COLOR_FOREGROUND, &ctx->fg);
    ghostty_terminal_set(ctx->term, GHOSTTY_TERMINAL_OPT_COLOR_BACKGROUND, &ctx->bg);
    ghostty_terminal_set(ctx->term, GHOSTTY_TERMINAL_OPT_COLOR_CURSOR, &ctx->cursor);
    ghostty_terminal_set(ctx->term, GHOSTTY_TERMINAL_OPT_COLOR_PALETTE, &ctx->palette);
}

static bool rexpal_decode_png(
    void* userdata,
    const GhosttyAllocator* allocator,
    const uint8_t* data,
    size_t data_len,
    GhosttySysImage* out
) {
    (void)userdata;
    if (!g_jvm || !g_bridge_cls || !g_decode_png_mid || !data || data_len == 0 || !out) {
        return false;
    }

    JNIEnv* env = NULL;
    bool attached = false;
    jint env_status = (*g_jvm)->GetEnv(g_jvm, (void**)&env, JNI_VERSION_1_6);
    if (env_status == JNI_EDETACHED) {
        if ((*g_jvm)->AttachCurrentThread(g_jvm, &env, NULL) != JNI_OK) {
            return false;
        }
        attached = true;
    } else if (env_status != JNI_OK) {
        return false;
    }

    bool ok = false;
    jbyteArray jbytes = (*env)->NewByteArray(env, (jsize)data_len);
    if (jbytes) {
        (*env)->SetByteArrayRegion(env, jbytes, 0, (jsize)data_len, (const jbyte*)data);
        jintArray jpixels = (jintArray)(*env)->CallStaticObjectMethod(env, g_bridge_cls, g_decode_png_mid, jbytes);
        (*env)->DeleteLocalRef(env, jbytes);

        if (!(*env)->ExceptionCheck(env) && jpixels) {
            jsize len = (*env)->GetArrayLength(env, jpixels);
            if (len >= 2) {
                jint* elems = (*env)->GetIntArrayElements(env, jpixels, NULL);
                if (elems) {
                    uint32_t w = (uint32_t)elems[0];
                    uint32_t h = (uint32_t)elems[1];
                    size_t pixel_count = (size_t)w * (size_t)h;
                    if (w > 0 && h > 0 && (size_t)(len - 2) >= pixel_count) {
                        size_t byte_len = pixel_count * 4u;
                        uint8_t* rgba = (uint8_t*)ghostty_alloc(allocator, byte_len);
                        if (rgba) {
                            for (size_t i = 0; i < pixel_count; i++) {
                                uint32_t argb = (uint32_t)elems[2 + i];
                                rgba[i * 4 + 0] = (uint8_t)((argb >> 16) & 0xFF);
                                rgba[i * 4 + 1] = (uint8_t)((argb >> 8) & 0xFF);
                                rgba[i * 4 + 2] = (uint8_t)(argb & 0xFF);
                                rgba[i * 4 + 3] = (uint8_t)((argb >> 24) & 0xFF);
                            }
                            out->width = w;
                            out->height = h;
                            out->data = rgba;
                            out->data_len = byte_len;
                            ok = true;
                        }
                    }
                    (*env)->ReleaseIntArrayElements(env, jpixels, elems, JNI_ABORT);
                }
            }
            (*env)->DeleteLocalRef(env, jpixels);
        } else {
            (*env)->ExceptionClear(env);
        }
    }

    if (attached) {
        (*g_jvm)->DetachCurrentThread(g_jvm);
    }
    return ok;
}

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void* reserved) {
    (void)reserved;
    g_jvm = vm;
    JNIEnv* env = NULL;
    if ((*vm)->GetEnv(vm, (void**)&env, JNI_VERSION_1_6) != JNI_OK) {
        return JNI_ERR;
    }

    jclass local_cls = (*env)->FindClass(env, "com/rexpal/terminal/GhosttyBridge");
    if (local_cls) {
        g_bridge_cls = (jclass)(*env)->NewGlobalRef(env, local_cls);
        (*env)->DeleteLocalRef(env, local_cls);
        g_decode_png_mid = (*env)->GetStaticMethodID(env, g_bridge_cls, "decodePng", "([B)[I");
        if (g_decode_png_mid) {
            ghostty_sys_set(GHOSTTY_SYS_OPT_DECODE_PNG, (const void*)&rexpal_decode_png);
        }
    }
    return JNI_VERSION_1_6;
}

JNIEXPORT jlong JNICALL Java_com_rexpal_terminal_GhosttyBridge_nativeCreate(
    JNIEnv* env,
    jclass cls,
    jint cols,
    jint rows
) {
    (void)env;
    (void)cls;
    RexTerminalCtx* ctx = (RexTerminalCtx*)calloc(1, sizeof(RexTerminalCtx));
    if (!ctx) return 0;

    pthread_mutex_init(&ctx->lock, NULL);
    pthread_mutex_init(&ctx->render_lock, NULL);
    uint16_t c = (uint16_t)(cols > 0 ? cols : 80);
    uint16_t r = (uint16_t)(rows > 0 ? rows : 24);

    if (ghostty_terminal_new(NULL, &ctx->term, c, r) != GHOSTTY_SUCCESS ||
        ghostty_render_state_new(NULL, &ctx->render_state) != GHOSTTY_SUCCESS ||
        ghostty_render_state_row_iterator_new(NULL, &ctx->row_iter) != GHOSTTY_SUCCESS ||
        ghostty_render_state_row_cells_new(NULL, &ctx->row_cells) != GHOSTTY_SUCCESS ||
        ghostty_render_state_image_iterator_new(NULL, &ctx->img_iter) != GHOSTTY_SUCCESS) {
        if (ctx->img_iter) ghostty_render_state_image_iterator_free(ctx->img_iter);
        if (ctx->row_cells) ghostty_render_state_row_cells_free(ctx->row_cells);
        if (ctx->row_iter) ghostty_render_state_row_iterator_free(ctx->row_iter);
        if (ctx->render_state) ghostty_render_state_free(ctx->render_state);
        if (ctx->term) ghostty_terminal_free(ctx->term);
        pthread_mutex_destroy(&ctx->render_lock);
        pthread_mutex_destroy(&ctx->lock);
        free(ctx);
        return 0;
    }

    init_xterm_256_tail(ctx->palette);
    return (jlong)(intptr_t)ctx;
}

JNIEXPORT void JNICALL Java_com_rexpal_terminal_GhosttyBridge_nativeDestroy(
    JNIEnv* env,
    jclass cls,
    jlong handle
) {
    (void)env;
    (void)cls;
    RexTerminalCtx* ctx = (RexTerminalCtx*)(intptr_t)handle;
    if (!ctx) return;

    // Always lock render_lock before lock to match nativeReadFrame and prevent deadlock.
    pthread_mutex_lock(&ctx->render_lock);
    pthread_mutex_lock(&ctx->lock);
    if (ctx->img_iter) ghostty_render_state_image_iterator_free(ctx->img_iter);
    if (ctx->row_cells) ghostty_render_state_row_cells_free(ctx->row_cells);
    if (ctx->row_iter) ghostty_render_state_row_iterator_free(ctx->row_iter);
    if (ctx->render_state) ghostty_render_state_free(ctx->render_state);
    if (ctx->term) ghostty_terminal_free(ctx->term);
    ctx->term = NULL;
    pthread_mutex_unlock(&ctx->lock);
    pthread_mutex_unlock(&ctx->render_lock);
    pthread_mutex_destroy(&ctx->render_lock);
    pthread_mutex_destroy(&ctx->lock);
    free(ctx);
}

JNIEXPORT jboolean JNICALL Java_com_rexpal_terminal_GhosttyBridge_nativeDecodeSnapshot(
    JNIEnv* env,
    jclass cls,
    jlong handle,
    jbyteArray jdata
) {
    (void)cls;
    RexTerminalCtx* ctx = (RexTerminalCtx*)(intptr_t)handle;
    if (!ctx || !jdata) return JNI_FALSE;

    jsize len = (*env)->GetArrayLength(env, jdata);
    if (len <= 0) return JNI_FALSE;

    jbyte* bytes = (*env)->GetByteArrayElements(env, jdata, NULL);
    if (!bytes) return JNI_FALSE;

    GhosttySnapshotDecoder decoder = NULL;
    GhosttyTerminal decoded_term = NULL;
    bool ok = false;

    if (ghostty_snapshot_decoder_new_buf(NULL, &decoder, (const uint8_t*)bytes, (size_t)len) == GHOSTTY_SUCCESS) {
        bool compress = true;
        ghostty_snapshot_decoder_set(decoder, GHOSTTY_SNAPSHOT_DECODER_OPT_COMPRESS_HISTORY, &compress);
        uint64_t img_limit = 24u * 1024u * 1024u;
        ghostty_snapshot_decoder_set(decoder, GHOSTTY_SNAPSHOT_DECODER_OPT_KITTY_IMAGE_STORAGE_LIMIT, &img_limit);

        if (ghostty_snapshot_decoder_ready(decoder, &decoded_term) == GHOSTTY_SUCCESS && decoded_term != NULL) {
            while (ghostty_snapshot_decoder_next(decoder) == GHOSTTY_SUCCESS) {
                /* Restore remaining scrollback pages and Kitty image pixels */
            }
            ok = true;
        }
        ghostty_snapshot_decoder_free(decoder);
    }

    (*env)->ReleaseByteArrayElements(env, jdata, bytes, JNI_ABORT);

    if (ok && decoded_term) {
        pthread_mutex_lock(&ctx->lock);
        if (ctx->term) {
            ghostty_terminal_free(ctx->term);
        }
        ctx->term = decoded_term;
        apply_saved_colors(ctx);
        pthread_mutex_unlock(&ctx->lock);
        return JNI_TRUE;
    }

    LOGE("Failed to decode GHOSTSNP snapshot (%d bytes)", (int)len);
    return JNI_FALSE;
}

JNIEXPORT void JNICALL Java_com_rexpal_terminal_GhosttyBridge_nativeWriteVt(
    JNIEnv* env,
    jclass cls,
    jlong handle,
    jbyteArray jdata
) {
    (void)cls;
    RexTerminalCtx* ctx = (RexTerminalCtx*)(intptr_t)handle;
    if (!ctx || !jdata) return;

    jsize len = (*env)->GetArrayLength(env, jdata);
    if (len <= 0) return;

    jbyte* bytes = (*env)->GetByteArrayElements(env, jdata, NULL);
    if (!bytes) return;

    pthread_mutex_lock(&ctx->lock);
    if (ctx->term) {
        ghostty_terminal_vt_write(ctx->term, (const uint8_t*)bytes, (size_t)len);
    }
    pthread_mutex_unlock(&ctx->lock);

    (*env)->ReleaseByteArrayElements(env, jdata, bytes, JNI_ABORT);
}

JNIEXPORT void JNICALL Java_com_rexpal_terminal_GhosttyBridge_nativeResize(
    JNIEnv* env,
    jclass cls,
    jlong handle,
    jint cols,
    jint rows,
    jint cellW,
    jint cellH
) {
    (void)env;
    (void)cls;
    RexTerminalCtx* ctx = (RexTerminalCtx*)(intptr_t)handle;
    if (!ctx || cols <= 0 || rows <= 0) return;

    pthread_mutex_lock(&ctx->lock);
    if (ctx->term) {
        ghostty_terminal_resize(
            ctx->term,
            (uint16_t)cols,
            (uint16_t)rows,
            (uint32_t)(cellW > 0 ? cellW : 16),
            (uint32_t)(cellH > 0 ? cellH : 32)
        );
    }
    pthread_mutex_unlock(&ctx->lock);
}

JNIEXPORT void JNICALL Java_com_rexpal_terminal_GhosttyBridge_nativeSetColors(
    JNIEnv* env,
    jclass cls,
    jlong handle,
    jint fgRgb,
    jint bgRgb,
    jint cursorRgb,
    jintArray palette16
) {
    (void)cls;
    RexTerminalCtx* ctx = (RexTerminalCtx*)(intptr_t)handle;
    if (!ctx) return;

    pthread_mutex_lock(&ctx->lock);
    ctx->fg = rgb_from_int(fgRgb);
    ctx->bg = rgb_from_int(bgRgb);
    ctx->cursor = rgb_from_int(cursorRgb);

    if (palette16) {
        jsize n = (*env)->GetArrayLength(env, palette16);
        jint* elems = (*env)->GetIntArrayElements(env, palette16, NULL);
        if (elems) {
            jsize count = n < 256 ? n : 256;
            for (jsize i = 0; i < count; i++) {
                ctx->palette[i] = rgb_from_int(elems[i]);
            }
            (*env)->ReleaseIntArrayElements(env, palette16, elems, JNI_ABORT);
        }
    }
    ctx->has_colors = true;
    apply_saved_colors(ctx);
    pthread_mutex_unlock(&ctx->lock);
}

JNIEXPORT void JNICALL Java_com_rexpal_terminal_GhosttyBridge_nativeScrollDelta(
    JNIEnv* env,
    jclass cls,
    jlong handle,
    jint deltaRows
) {
    (void)env;
    (void)cls;
    RexTerminalCtx* ctx = (RexTerminalCtx*)(intptr_t)handle;
    if (!ctx || deltaRows == 0) return;

    pthread_mutex_lock(&ctx->lock);
    if (ctx->term) {
        GhosttyTerminalScrollViewport sv;
        memset(&sv, 0, sizeof(sv));
        sv.tag = GHOSTTY_TERMINAL_SCROLL_VIEWPORT_DELTA;
        sv.value.delta = (intptr_t)deltaRows;
        ghostty_terminal_scroll_viewport(ctx->term, sv);
    }
    pthread_mutex_unlock(&ctx->lock);
}

JNIEXPORT void JNICALL Java_com_rexpal_terminal_GhosttyBridge_nativeScrollToBottom(
    JNIEnv* env,
    jclass cls,
    jlong handle
) {
    (void)env;
    (void)cls;
    RexTerminalCtx* ctx = (RexTerminalCtx*)(intptr_t)handle;
    if (!ctx) return;

    pthread_mutex_lock(&ctx->lock);
    if (ctx->term) {
        GhosttyTerminalScrollViewport sv;
        memset(&sv, 0, sizeof(sv));
        sv.tag = GHOSTTY_TERMINAL_SCROLL_VIEWPORT_BOTTOM;
        ghostty_terminal_scroll_viewport(ctx->term, sv);
    }
    pthread_mutex_unlock(&ctx->lock);
}

JNIEXPORT jboolean JNICALL Java_com_rexpal_terminal_GhosttyBridge_nativeIsMouseTracking(
    JNIEnv* env,
    jclass cls,
    jlong handle
) {
    (void)env;
    (void)cls;
    RexTerminalCtx* ctx = (RexTerminalCtx*)(intptr_t)handle;
    if (!ctx) return JNI_FALSE;

    bool tracking = false;
    pthread_mutex_lock(&ctx->lock);
    if (ctx->term) {
        ghostty_terminal_get(ctx->term, GHOSTTY_TERMINAL_DATA_MOUSE_TRACKING, &tracking);
    }
    pthread_mutex_unlock(&ctx->lock);
    return tracking ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL Java_com_rexpal_terminal_GhosttyBridge_nativeHyperlinkAt(
    JNIEnv* env,
    jclass cls,
    jlong handle,
    jint col,
    jint row
) {
    (void)cls;
    RexTerminalCtx* ctx = (RexTerminalCtx*)(intptr_t)handle;
    if (!ctx || col < 0 || row < 0) return NULL;

    char* uri_copy = NULL;
    size_t uri_len = 0;

    pthread_mutex_lock(&ctx->lock);
    if (ctx->term) {
        GhosttyGridRef ref = { 0 };
        GhosttyPoint pt;
        memset(&pt, 0, sizeof(pt));
        pt.tag = GHOSTTY_POINT_TAG_VIEWPORT;
        pt.value.coordinate.x = (uint16_t)col;
        pt.value.coordinate.y = (uint32_t)row;

        if (ghostty_terminal_grid_ref(ctx->term, pt, &ref) == GHOSTTY_SUCCESS) {
            size_t needed = 0;
            GhosttyResult res = ghostty_grid_ref_hyperlink_uri(&ref, NULL, 0, &needed);
            if ((res == GHOSTTY_OUT_OF_SPACE || res == GHOSTTY_SUCCESS) && needed > 0 && needed < 8192) {
                uri_copy = (char*)malloc(needed + 1);
                if (uri_copy) {
                    if (ghostty_grid_ref_hyperlink_uri(&ref, (uint8_t*)uri_copy, needed, &uri_len) == GHOSTTY_SUCCESS) {
                        uri_copy[uri_len] = '\0';
                    } else {
                        free(uri_copy);
                        uri_copy = NULL;
                    }
                }
            }
        }
    }
    pthread_mutex_unlock(&ctx->lock);

    if (!uri_copy) return NULL;
    jstring juri = (*env)->NewStringUTF(env, uri_copy);
    free(uri_copy);
    return juri;
}

JNIEXPORT jintArray JNICALL Java_com_rexpal_terminal_GhosttyBridge_nativeReadKittyImage(
    JNIEnv* env,
    jclass cls,
    jlong handle,
    jint imageId
) {
    (void)cls;
    RexTerminalCtx* ctx = (RexTerminalCtx*)(intptr_t)handle;
    if (!ctx) return NULL;

    jint* out_buf = NULL;
    jsize out_len = 0;

    pthread_mutex_lock(&ctx->lock);
    if (ctx->term) {
        GhosttyKittyGraphics graphics = NULL;
        if (ghostty_terminal_get(ctx->term, GHOSTTY_TERMINAL_DATA_KITTY_GRAPHICS, &graphics) == GHOSTTY_SUCCESS && graphics) {
            GhosttyKittyGraphicsImage img = ghostty_kitty_graphics_image(graphics, (uint32_t)imageId);
            if (img) {
                uint32_t w = 0, h = 0;
                GhosttyKittyImageFormat fmt = GHOSTTY_KITTY_IMAGE_FORMAT_RGBA;
                GhosttyString pixels = { 0 };
                if (ghostty_kitty_graphics_image_get(img, GHOSTTY_KITTY_GRAPHICS_IMAGE_DATA_WIDTH, &w) == GHOSTTY_SUCCESS &&
                    ghostty_kitty_graphics_image_get(img, GHOSTTY_KITTY_GRAPHICS_IMAGE_DATA_HEIGHT, &h) == GHOSTTY_SUCCESS &&
                    ghostty_kitty_graphics_image_get(img, GHOSTTY_KITTY_GRAPHICS_IMAGE_DATA_FORMAT, &fmt) == GHOSTTY_SUCCESS &&
                    ghostty_kitty_graphics_image_get(img, GHOSTTY_KITTY_GRAPHICS_IMAGE_DATA_PIXELS, &pixels) == GHOSTTY_SUCCESS &&
                    w > 0 && h > 0 && pixels.ptr != NULL) {

                    size_t count = (size_t)w * (size_t)h;
                    out_len = (jsize)(2 + count);
                    out_buf = (jint*)malloc((size_t)out_len * sizeof(jint));
                    if (out_buf) {
                        out_buf[0] = (jint)w;
                        out_buf[1] = (jint)h;
                        const uint8_t* src = pixels.ptr;
                        if (fmt == GHOSTTY_KITTY_IMAGE_FORMAT_RGBA && pixels.len >= count * 4) {
                            for (size_t i = 0; i < count; i++) {
                                out_buf[2 + i] = (jint)(
                                    ((uint32_t)src[i * 4 + 3] << 24) |
                                    ((uint32_t)src[i * 4 + 0] << 16) |
                                    ((uint32_t)src[i * 4 + 1] << 8) |
                                    (uint32_t)src[i * 4 + 2]
                                );
                            }
                        } else if (fmt == GHOSTTY_KITTY_IMAGE_FORMAT_RGB && pixels.len >= count * 3) {
                            for (size_t i = 0; i < count; i++) {
                                out_buf[2 + i] = (jint)(
                                    0xFF000000u |
                                    ((uint32_t)src[i * 3 + 0] << 16) |
                                    ((uint32_t)src[i * 3 + 1] << 8) |
                                    (uint32_t)src[i * 3 + 2]
                                );
                            }
                        } else {
                            free(out_buf);
                            out_buf = NULL;
                        }
                    }
                }
            }
        }
    }
    pthread_mutex_unlock(&ctx->lock);

    if (!out_buf) return NULL;
    jintArray result = (*env)->NewIntArray(env, out_len);
    if (result) {
        (*env)->SetIntArrayRegion(env, result, 0, out_len, out_buf);
    }
    free(out_buf);
    return result;
}

typedef struct {
    jint* data;
    size_t len;
    size_t cap;
} IntVec;

static void intvec_push(IntVec* v, jint val) {
    if (v->len >= v->cap) {
        size_t next = v->cap == 0 ? 128 : v->cap * 2;
        jint* n = (jint*)realloc(v->data, next * sizeof(jint));
        if (!n) return;
        v->data = n;
        v->cap = next;
    }
    v->data[v->len++] = val;
}

/**
 * Packed frame layout:
 * [0..13] Header (14 ints):
 *   0: cols
 *   1: rows
 *   2: defaultFgArgb
 *   3: defaultBgArgb
 *   4: cursorColorArgb
 *   5: cursorVisible (0/1)
 *   6: cursorX
 *   7: cursorY
 *   8: cursorStyle (GhosttyCursorStyle)
 *   9: scrollTotal
 *  10: scrollOffset
 *  11: scrollLen
 *  12: extraGraphemesIntsCount
 *  13: imagePlacementsCount (each placement = 11 ints)
 *
 * [14 .. 14 + rows*cols*4): per-cell 4 ints:
 *   +0: base codepoint (0 if empty)
 *   +1: fg ARGB
 *   +2: bg ARGB (0 if default bg)
 *   +3: flags (GhosttyStyleFlags | CELL_FLAG_WIDE | CELL_FLAG_TAIL | CELL_FLAG_HYPERLINK)
 *
 * Followed by extraGraphemesIntsCount ints:
 *   repeated [cellIndex, extraCpCount, cp1, cp2, ...]
 *
 * Followed by imagePlacementsCount * 11 ints:
 *   [imageId, viewportCol, viewportRow, offsetX, offsetY, pixelW, pixelH, srcX, srcY, srcW, srcH]
 */
JNIEXPORT jintArray JNICALL Java_com_rexpal_terminal_GhosttyBridge_nativeReadFrame(
    JNIEnv* env,
    jclass cls,
    jlong handle
) {
    (void)cls;
    RexTerminalCtx* ctx = (RexTerminalCtx*)(intptr_t)handle;
    if (!ctx) return NULL;

    pthread_mutex_lock(&ctx->render_lock);
    pthread_mutex_lock(&ctx->lock);
    if (!ctx->term) {
        pthread_mutex_unlock(&ctx->lock);
        pthread_mutex_unlock(&ctx->render_lock);
        return NULL;
    }

    if (ghostty_render_state_begin_update(ctx->render_state, ctx->term) != GHOSTTY_SUCCESS) {
        pthread_mutex_unlock(&ctx->lock);
        pthread_mutex_unlock(&ctx->render_lock);
        return NULL;
    }

    GhosttyTerminalScrollbar scrollbar = { 0 };
    ghostty_terminal_get(ctx->term, GHOSTTY_TERMINAL_DATA_SCROLLBAR, &scrollbar);
    pthread_mutex_unlock(&ctx->lock);

    ghostty_render_state_end_update(ctx->render_state);

    uint16_t cols = 0, rows = 0;
    ghostty_render_state_get(ctx->render_state, GHOSTTY_RENDER_STATE_DATA_COLS, &cols);
    ghostty_render_state_get(ctx->render_state, GHOSTTY_RENDER_STATE_DATA_ROWS, &rows);
    if (cols == 0 || rows == 0) {
        pthread_mutex_unlock(&ctx->render_lock);
        return NULL;
    }

    GhosttyRenderStateColors colors = GHOSTTY_INIT_SIZED(GhosttyRenderStateColors);
    ghostty_render_state_get(ctx->render_state, GHOSTTY_RENDER_STATE_DATA_COLORS, &colors);

    GhosttyRenderStateCursor cursor = GHOSTTY_INIT_SIZED(GhosttyRenderStateCursor);
    ghostty_render_state_get(ctx->render_state, GHOSTTY_RENDER_STATE_DATA_CURSOR, &cursor);

    jint default_fg = argb_from_rgb(colors.foreground);
    jint default_bg = argb_from_rgb(colors.background);
    jint cursor_color = cursor.viewport_has_value && colors.cursor_has_value
        ? argb_from_rgb(colors.cursor)
        : default_fg;

    size_t cell_count = (size_t)cols * (size_t)rows;
    jint* cells_buf = (jint*)calloc(cell_count * 4u, sizeof(jint));
    if (!cells_buf) {
        pthread_mutex_unlock(&ctx->render_lock);
        return NULL;
    }

    IntVec extra_graphemes = { 0 };
    IntVec placements = { 0 };

    if (ghostty_render_state_get(ctx->render_state, GHOSTTY_RENDER_STATE_DATA_ROW_ITERATOR, &ctx->row_iter) == GHOSTTY_SUCCESS) {
        uint16_t r = 0;
        while (ghostty_render_state_row_iterator_next(ctx->row_iter) && r < rows) {
            if (ghostty_render_state_row_get(ctx->row_iter, GHOSTTY_RENDER_STATE_ROW_DATA_CELLS, &ctx->row_cells) == GHOSTTY_SUCCESS) {
                uint16_t c = 0;
                while (ghostty_render_state_row_cells_next(ctx->row_cells) && c < cols) {
                    size_t cell_idx = (size_t)r * (size_t)cols + (size_t)c;
                    size_t base = cell_idx * 4u;

                    GhosttyCell raw_cell = 0;
                    ghostty_render_state_row_cells_get(ctx->row_cells, GHOSTTY_RENDER_STATE_ROW_CELLS_DATA_RAW, &raw_cell);

                    uint32_t cp = 0;
                    GhosttyCellWide wide = GHOSTTY_CELL_WIDE_NARROW;
                    bool has_link = false;
                    ghostty_cell_get(raw_cell, GHOSTTY_CELL_DATA_CODEPOINT, &cp);
                    ghostty_cell_get(raw_cell, GHOSTTY_CELL_DATA_WIDE, &wide);
                    ghostty_cell_get(raw_cell, GHOSTTY_CELL_DATA_HAS_HYPERLINK, &has_link);

                    uint32_t g_len = 0;
                    ghostty_render_state_row_cells_get(ctx->row_cells, GHOSTTY_RENDER_STATE_ROW_CELLS_DATA_GRAPHEMES_LEN, &g_len);
                    if (g_len > 1 && g_len <= 16) {
                        uint32_t cps[16];
                        GhosttyCodepointBuffer gbuf = { .ptr = cps, .cap = 16, .len = 0 };
                        if (ghostty_render_state_row_cells_get(ctx->row_cells, GHOSTTY_RENDER_STATE_ROW_CELLS_DATA_GRAPHEMES_BUF, &gbuf) == GHOSTTY_SUCCESS && gbuf.len > 1) {
                            cp = cps[0];
                            intvec_push(&extra_graphemes, (jint)cell_idx);
                            intvec_push(&extra_graphemes, (jint)(gbuf.len - 1));
                            for (size_t gi = 1; gi < gbuf.len; gi++) {
                                intvec_push(&extra_graphemes, (jint)cps[gi]);
                            }
                        }
                    }

                    GhosttyStyle style;
                    ghostty_style_default(&style);
                    bool has_styling = false;
                    ghostty_render_state_row_cells_get(ctx->row_cells, GHOSTTY_RENDER_STATE_ROW_CELLS_DATA_HAS_STYLING, &has_styling);
                    if (has_styling) {
                        ghostty_render_state_row_cells_get(ctx->row_cells, GHOSTTY_RENDER_STATE_ROW_CELLS_DATA_STYLE, &style);
                    }

                    GhosttyColorRgb fg_rgb;
                    jint fg = default_fg;
                    if (ghostty_render_state_row_cells_get(ctx->row_cells, GHOSTTY_RENDER_STATE_ROW_CELLS_DATA_FG_COLOR, &fg_rgb) == GHOSTTY_SUCCESS) {
                        fg = argb_from_rgb(fg_rgb);
                    }

                    GhosttyColorRgb bg_rgb;
                    jint bg = 0;
                    if (ghostty_render_state_row_cells_get(ctx->row_cells, GHOSTTY_RENDER_STATE_ROW_CELLS_DATA_BG_COLOR, &bg_rgb) == GHOSTTY_SUCCESS) {
                        bg = argb_from_rgb(bg_rgb);
                    }

                    if (style.flags & GHOSTTY_STYLE_FLAG_INVERSE) {
                        jint actual_bg = bg != 0 ? bg : default_bg;
                        bg = fg;
                        fg = actual_bg;
                    }

                    jint flags = (jint)style.flags;
                    if (wide == GHOSTTY_CELL_WIDE_WIDE) flags |= CELL_FLAG_WIDE;
                    if (wide == GHOSTTY_CELL_WIDE_SPACER_TAIL) flags |= CELL_FLAG_TAIL;
                    if (has_link) flags |= CELL_FLAG_HYPERLINK;

                    cells_buf[base + 0] = (jint)cp;
                    cells_buf[base + 1] = fg;
                    cells_buf[base + 2] = bg;
                    cells_buf[base + 3] = flags;
                    c++;
                }
            }
            r++;
        }
    }

    if (ghostty_render_state_get(ctx->render_state, GHOSTTY_RENDER_STATE_DATA_IMAGE_ITERATOR, &ctx->img_iter) == GHOSTTY_SUCCESS) {
        while (ghostty_render_state_image_iterator_next(ctx->img_iter)) {
            GhosttyImageProtocol proto = GHOSTTY_IMAGE_PROTOCOL_KITTY;
            if (ghostty_render_state_image_get(ctx->img_iter, GHOSTTY_RENDER_STATE_IMAGE_DATA_PROTOCOL, &proto) != GHOSTTY_SUCCESS ||
                proto != GHOSTTY_IMAGE_PROTOCOL_KITTY) {
                continue;
            }
            uint32_t img_id = 0, off_x = 0, off_y = 0, pw = 0, ph = 0, sx = 0, sy = 0, sw = 0, sh = 0;
            int32_t vc = 0, vr = 0;
            ghostty_render_state_image_get(ctx->img_iter, GHOSTTY_RENDER_STATE_IMAGE_DATA_IMAGE_ID, &img_id);
            ghostty_render_state_image_get(ctx->img_iter, GHOSTTY_RENDER_STATE_IMAGE_DATA_VIEWPORT_COL, &vc);
            ghostty_render_state_image_get(ctx->img_iter, GHOSTTY_RENDER_STATE_IMAGE_DATA_VIEWPORT_ROW, &vr);
            ghostty_render_state_image_get(ctx->img_iter, GHOSTTY_RENDER_STATE_IMAGE_DATA_CELL_OFFSET_X, &off_x);
            ghostty_render_state_image_get(ctx->img_iter, GHOSTTY_RENDER_STATE_IMAGE_DATA_CELL_OFFSET_Y, &off_y);
            ghostty_render_state_image_get(ctx->img_iter, GHOSTTY_RENDER_STATE_IMAGE_DATA_PIXEL_WIDTH, &pw);
            ghostty_render_state_image_get(ctx->img_iter, GHOSTTY_RENDER_STATE_IMAGE_DATA_PIXEL_HEIGHT, &ph);
            ghostty_render_state_image_get(ctx->img_iter, GHOSTTY_RENDER_STATE_IMAGE_DATA_SOURCE_X, &sx);
            ghostty_render_state_image_get(ctx->img_iter, GHOSTTY_RENDER_STATE_IMAGE_DATA_SOURCE_Y, &sy);
            ghostty_render_state_image_get(ctx->img_iter, GHOSTTY_RENDER_STATE_IMAGE_DATA_SOURCE_WIDTH, &sw);
            ghostty_render_state_image_get(ctx->img_iter, GHOSTTY_RENDER_STATE_IMAGE_DATA_SOURCE_HEIGHT, &sh);

            intvec_push(&placements, (jint)img_id);
            intvec_push(&placements, (jint)vc);
            intvec_push(&placements, (jint)vr);
            intvec_push(&placements, (jint)off_x);
            intvec_push(&placements, (jint)off_y);
            intvec_push(&placements, (jint)pw);
            intvec_push(&placements, (jint)ph);
            intvec_push(&placements, (jint)sx);
            intvec_push(&placements, (jint)sy);
            intvec_push(&placements, (jint)sw);
            intvec_push(&placements, (jint)sh);
        }
    }

    ghostty_render_state_clean(ctx->render_state);
    pthread_mutex_unlock(&ctx->render_lock);

    size_t header_len = 14u;
    size_t cells_ints = cell_count * 4u;
    size_t total_len = header_len + cells_ints + extra_graphemes.len + placements.len;

    jint header[14];
    header[0] = (jint)cols;
    header[1] = (jint)rows;
    header[2] = default_fg;
    header[3] = default_bg;
    header[4] = cursor_color;
    header[5] = (cursor.visible && cursor.viewport_has_value) ? 1 : 0;
    header[6] = (jint)cursor.viewport_x;
    header[7] = (jint)cursor.viewport_y;
    header[8] = (jint)cursor.visual_style;
    header[9] = (jint)scrollbar.total;
    header[10] = (jint)scrollbar.offset;
    header[11] = (jint)scrollbar.len;
    header[12] = (jint)extra_graphemes.len;
    header[13] = (jint)(placements.len / 11u);

    jintArray out = (*env)->NewIntArray(env, (jsize)total_len);
    if (out) {
        jsize pos = 0;
        (*env)->SetIntArrayRegion(env, out, pos, (jsize)header_len, header);
        pos += (jsize)header_len;
        (*env)->SetIntArrayRegion(env, out, pos, (jsize)cells_ints, cells_buf);
        pos += (jsize)cells_ints;
        if (extra_graphemes.len > 0) {
            (*env)->SetIntArrayRegion(env, out, pos, (jsize)extra_graphemes.len, extra_graphemes.data);
            pos += (jsize)extra_graphemes.len;
        }
        if (placements.len > 0) {
            (*env)->SetIntArrayRegion(env, out, pos, (jsize)placements.len, placements.data);
        }
    }

    free(cells_buf);
    free(extra_graphemes.data);
    free(placements.data);
    return out;
}
