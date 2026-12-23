#pragma once
#include "deviceProfile.hpp"
#include "rgbaRows.hpp"
#include "mappedRead.hpp"
#include "packetWords.hpp"
#include <bit>
#include <jni.h>

namespace {
    struct PendingArrayRead { };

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

    void readInts(JNIEnv* env, jintArray array, jint* output, std::size_t size) {
        if (size) env->GetIntArrayRegion(array, 0, jsize(size), output);
        if (env->ExceptionCheck()) throw PendingArrayRead{};
    }

    jbyteArray outputBytes(JNIEnv* env, std::uint64_t size) {
        require(size <= std::uint64_t(std::numeric_limits<jsize>::max()), "Readback exceeds JVM byte-array capacity");
        auto result = env->NewByteArray(jsize(size));
        if (!result) throw PendingArrayRead{};
        return result;
    }

    void writeBytes(JNIEnv* env, jbyteArray result, std::size_t offset, std::size_t bytes, const BYTE* source) {
        if (bytes) env->SetByteArrayRegion(result, jsize(offset), jsize(bytes), reinterpret_cast<const jbyte*>(source));
        if (env->ExceptionCheck()) throw PendingArrayRead{};
    }

}

#define JNI_CALL(type, name, ...) extern "C" JNIEXPORT type JNICALL ARC_METHOD(name)(JNIEnv* env, jobject, ##__VA_ARGS__) try
#define FAILURE(value) catch (const std::exception& e) { env->ThrowNew(env->FindClass("java/lang/IllegalStateException"), e.what()); return value; }

template<typename... Options>
jstring openDevice(JNIEnv* env, jlong hwnd, jboolean debug, Options... options) {
    require(!current, "A Direct3D device is already active");
    auto device = std::make_unique<Device>(reinterpret_cast<HWND>(hwnd), debug, options...);
    return publishDeviceProfile(current, std::move(device), [&](const char* profile) { return env->NewStringUTF(profile); });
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
    return gpu().capture([&](const BYTE* source, UINT pitch, UINT width, UINT height) {
        const auto pixels = std::uint64_t(width) * height;
        require(pixels <= std::uint64_t(std::numeric_limits<jsize>::max()) / 4, "Capture exceeds JVM byte-array capacity");
        auto output = outputBytes(env, pixels * 4);
        readRgbaRows(source, pitch, std::size_t(width) * 4, height, [&](std::size_t offset, std::size_t bytes, const BYTE* rows) {
            writeBytes(env, output, offset, bytes, rows);
        });
        return output;
    });
} catch (const PendingArrayRead&) { return nullptr; } FAILURE(nullptr)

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
    require(offset >= 0 && size >= 0, "Invalid readback range");
    return gpu().read(id, offset, size, [&](const BYTE* source, UINT length) {
        auto output = outputBytes(env, length);
        writeBytes(env, output, 0, length, source);
        return output;
    });
} catch (const PendingArrayRead&) { return nullptr; } FAILURE(nullptr)

JNI_CALL(void, readInto, jint id, jint offset, jbyteArray output, jint destinationOffset, jint size) {
    require(output && offset >= 0 && validReadbackDestination(env->GetArrayLength(output), destinationOffset, size),
        "Invalid destination or source range");
    if (size == 0) return;
    gpu().read(id, offset, size, [&](const BYTE* source, UINT length) {
        writeBytes(env, output, destinationOffset, length, source);
    });
} catch (const PendingArrayRead&) { } FAILURE()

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
            if (env->ExceptionCheck()) throw PendingArrayRead{};
        });
    };
    gpu().texture(id, width, height, depth, std::cref(upload));
} catch (const PendingArrayRead&) {
    // The JVM already has the original exception; do not replace it or record a partial upload.
} FAILURE()

JNI_CALL(void, draw, jintArray command, jintArray layout, jfloatArray constants) {
    require(command && layout && constants, "Missing draw packet");
    static_assert(sizeof(Draw) == 30 * sizeof(jint) && sizeof(Attribute) == 5 * sizeof(jint));
    std::array<jint, sizeof(Draw) / sizeof(jint)> commandWords;
    Constants data;
    require(std::size_t(env->GetArrayLength(command)) == commandWords.size() &&
        std::size_t(env->GetArrayLength(constants)) == data.size(), "Invalid draw packet");
    std::array<Attribute, 32> attributes;
    const auto active = readPacketRecords<jint>(attributes, env->GetArrayLength(layout), [&](jint* words, std::size_t size) {
        readInts(env, layout, words, size);
    });
    readInts(env, command, commandWords.data(), commandWords.size());
    env->GetFloatArrayRegion(constants, 0, jsize(data.size()), data.data());
    if (!env->ExceptionCheck()) gpu().draw(std::bit_cast<Draw>(commandWords), active, data);
} catch (const PendingArrayRead&) { } FAILURE()

JNI_CALL(void, kernel, jint id, jbyteArray code) {
    gpu().kernel(id, bytes(env, code));
} FAILURE()

JNI_CALL(void, dispatch, jint id, jintArray groups, jintArray bindings, jintArray constants) {
    require(groups && bindings && constants, "Missing dispatch packet");
    static_assert(sizeof(Storage) == 3 * sizeof(jint));
    std::array<jint, 3> dimensions;
    std::array<jint, std::tuple_size_v<Constants>> values{};
    const auto length = env->GetArrayLength(bindings);
    const auto count = env->GetArrayLength(constants);
    require(env->GetArrayLength(groups) == 3 && length > 0 && std::size_t(count) <= values.size(), "Invalid dispatch packet");
    std::array<Storage, 8> resources;
    const auto active = readPacketRecords<jint>(resources, length, [&](jint* words, std::size_t size) { readInts(env, bindings, words, size); });
    readInts(env, groups, dimensions.data(), dimensions.size());
    readInts(env, constants, values.data(), count);
    auto counts = std::bit_cast<std::array<UINT, 3>>(dimensions);
    gpu().dispatch(id, counts.data(), active, std::bit_cast<Constants>(values));
} catch (const PendingArrayRead&) { } FAILURE()

JNI_CALL(void, release, jint id) {
    gpu().release(id);
} FAILURE()
