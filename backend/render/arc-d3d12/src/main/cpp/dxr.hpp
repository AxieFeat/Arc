#pragma once

#include "rayFeatureBridge.hpp"

extern "C" __declspec(dllexport) std::int32_t arc_d3d12_ray_features_v1(
        std::int32_t* output, char* error, std::int32_t capacity) noexcept {
    return static_cast<std::int32_t>(rayFeatureBridge::query(output, error, capacity, [] {
        return static_cast<std::int32_t>(gpu().features);
    }));
}

JNI_CALL(void, storageImage, jint id, jint width, jint height) {
    gpu().storageImage(id, width, height);
} FAILURE()

JNI_CALL(jlongArray, acceleration, jint id, jboolean top, jboolean update, jintArray inputs) {
    std::vector<UINT> words(env->GetArrayLength(inputs));
    if (!words.empty()) env->GetIntArrayRegion(inputs, 0, jsize(words.size()), reinterpret_cast<jint*>(words.data()));
    const auto stats = gpu().acceleration(id, top, update, words);
    auto result = env->NewLongArray(3);
    if (result) env->SetLongArrayRegion(result, 0, 3, reinterpret_cast<const jlong*>(stats.data()));
    return result;
} FAILURE(nullptr)

JNI_CALL(void, rayProgram, jint id, jbyteArray code, jobjectArray names, jint recursion) {
    std::vector<std::wstring> stages;
    for (jsize i = 0; i < env->GetArrayLength(names); ++i) {
        auto text = static_cast<jstring>(env->GetObjectArrayElement(names, i));
        const auto size = env->GetStringLength(text);
        auto& name = stages.emplace_back(size, L'\0');
        env->GetStringRegion(text, 0, size, reinterpret_cast<jchar*>(name.data()));
        env->DeleteLocalRef(text);
    }
    gpu().rayProgram(id, bytes(env, code), stages, recursion);
} FAILURE()

JNI_CALL(void, trace, jint program, jint scene, jint output, jint storage, jintArray parameters) {
    require(parameters != nullptr, "Missing DXR parameters");
    const auto data = readRayParameters<jint>(env->GetArrayLength(parameters), [&](jint* words, std::size_t count) {
        env->GetIntArrayRegion(parameters, 0, jsize(count), words);
    });
    if (!env->ExceptionCheck()) gpu().trace(program, scene, output, storage, data);
} FAILURE()
