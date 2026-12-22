#pragma once
#include "rgbaRows.hpp"
#include <jni.h>

namespace {
    struct PendingPixelRead { };

    thread_local std::unique_ptr<Device> current;

    Device& gpu() {
        require(current != nullptr, "No active Direct3D device on this thread");
        return *current;
    }

    Bytes bytes(JNIEnv* env, jbyteArray array) {
        if (!array) return {};
        Bytes data(env->GetArrayLength(array));
        env->GetByteArrayRegion(array, 0, jsize(data.size()), reinterpret_cast<jbyte*>(data.data()));
        return data;
    }

    jbyteArray result(JNIEnv* env, const Bytes& data) {
        auto array = env->NewByteArray(jsize(data.size()));
        if (array) env->SetByteArrayRegion(array, 0, jsize(data.size()), reinterpret_cast<const jbyte*>(data.data()));
        return array;
    }
}

#define JNI_CALL(type, name, ...) extern "C" JNIEXPORT type JNICALL ARC_METHOD(name)(JNIEnv* env, jobject, ##__VA_ARGS__) try
#define FAILURE(value) catch (const std::exception& e) { env->ThrowNew(env->FindClass("java/lang/IllegalStateException"), e.what()); return value; }

template<typename... Options>
jstring openDevice(JNIEnv* env, jlong hwnd, jboolean debug, Options... options) {
    require(!current, "A Direct3D device is already active");
    auto device = std::make_unique<Device>(reinterpret_cast<HWND>(hwnd), debug, options...);
    auto info = device->profile();
    current = std::move(device);
    return env->NewStringUTF(info.c_str());
}

JNI_CALL(void, close) {
    auto device = std::move(current);
    if (device) device->close();
} FAILURE()

JNI_CALL(void, begin, jint width, jint height) {
    require(width > 0 && height > 0, "Empty surface");
    gpu().begin(width, height);
} FAILURE()

JNI_CALL(void, present, jboolean vsync) {
    gpu().present(vsync);
} FAILURE()

JNI_CALL(jbyteArray, capture) {
    return result(env, gpu().capture());
} FAILURE(nullptr)

JNI_CALL(void, clear, jint id, jint flags, jfloat r, jfloat g, jfloat b, jfloat a) {
    const float color[] = {r, g, b, a};
    gpu().clear(id, flags, color);
} FAILURE()

JNI_CALL(void, program, jint id, jbyteArray vs, jbyteArray ps) {
    gpu().program(id, bytes(env, vs), bytes(env, ps));
} FAILURE()

JNI_CALL(void, buffer, jint id, jint size, jint flags) {
    gpu().buffer(id, size, flags);
} FAILURE()

JNI_CALL(void, write, jint id, jint offset, jobject data) {
    auto* address = env->GetDirectBufferAddress(data);
    auto length = env->GetDirectBufferCapacity(data);
    require(address && length > 0 && length <= INT_MAX, "Expected direct buffer");
    gpu().write(id, offset, address, UINT(length));
} FAILURE()

JNI_CALL(void, copy, jint src, jint dst, jint size, jint from, jint to) {
    gpu().copy(src, dst, size, from, to);
} FAILURE()

JNI_CALL(jboolean, ready, jint id) {
    return gpu().ready(id);
} FAILURE(false)

JNI_CALL(jbyteArray, read, jint id, jint offset, jint size) {
    return result(env, gpu().read(id, offset, size));
} FAILURE(nullptr)

JNI_CALL(void, texture, jint id, jint width, jint height, jboolean depth, jbyteArray pixels) {
    require(width > 0 && height > 0, "Invalid texture dimensions");
    if (!pixels) {
        gpu().texture(id, width, height, depth, {});
        return;
    }
    const auto bytes = std::uint64_t(width) * height * 4;
    require(bytes == std::uint64_t(env->GetArrayLength(pixels)), "Invalid texture size");
    const auto upload = [&](BYTE* destination, UINT pitch) {
        writeRgbaRows(destination, pitch, std::size_t(width) * 4, height, [&](std::size_t offset, std::size_t size, BYTE* target) {
            env->GetByteArrayRegion(pixels, jsize(offset), jsize(size), reinterpret_cast<jbyte*>(target));
            if (env->ExceptionCheck()) throw PendingPixelRead{};
        });
    };
    gpu().texture(id, width, height, depth, std::cref(upload));
} catch (const PendingPixelRead&) {
    // The JVM already has the original exception; do not replace it or record a partial upload.
} FAILURE()

JNI_CALL(void, draw, jintArray command, jintArray layout, jfloatArray constants) {
    Draw draw{};
    Constants data{};
    constexpr auto attributeWords = sizeof(Attribute) / sizeof(jint);
    auto length = env->GetArrayLength(layout);
    require(size_t(env->GetArrayLength(command)) * 4 == sizeof(draw) &&
        size_t(env->GetArrayLength(constants)) == data.size() && length % attributeWords == 0, "Invalid draw packet");
    env->GetIntArrayRegion(command, 0, sizeof(draw) / 4, reinterpret_cast<jint*>(&draw));
    env->GetFloatArrayRegion(constants, 0, data.size(), data.data());
    std::vector<Attribute> attributes(length / attributeWords);
    env->GetIntArrayRegion(layout, 0, length, reinterpret_cast<jint*>(attributes.data()));
    gpu().draw(draw, attributes, data);
} FAILURE()

JNI_CALL(void, kernel, jint id, jbyteArray code) {
    gpu().kernel(id, bytes(env, code));
} FAILURE()

JNI_CALL(void, dispatch, jint id, jintArray groups, jintArray bindings, jintArray constants) {
    UINT dimensions[3]{};
    Constants values{};
    auto length = env->GetArrayLength(bindings);
    auto count = env->GetArrayLength(constants);
    require(env->GetArrayLength(groups) == 3 && length > 0 && length <= 24 && length % 3 == 0 &&
        size_t(count) <= values.size(), "Invalid dispatch packet");
    std::vector<Storage> resources(length / 3);
    env->GetIntArrayRegion(groups, 0, 3, reinterpret_cast<jint*>(dimensions));
    env->GetIntArrayRegion(bindings, 0, length, reinterpret_cast<jint*>(resources.data()));
    env->GetIntArrayRegion(constants, 0, count, reinterpret_cast<jint*>(values.data()));
    gpu().dispatch(id, dimensions, resources, values);
} FAILURE()

JNI_CALL(void, release, jint id) {
    gpu().release(id);
} FAILURE()
