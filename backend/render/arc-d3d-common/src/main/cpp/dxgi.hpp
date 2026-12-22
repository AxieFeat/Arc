#pragma once

#include "surfaceTarget.hpp"

#define NOMINMAX
#define WIN32_LEAN_AND_MEAN
#include <windows.h>
#include <dxgi1_6.h>
#include <wrl/client.h>
#include <array>
#include <cstdio>
#include <functional>
#include <map>
#include <memory>
#include <sstream>
#include <span>
#include <stdexcept>
#include <unordered_map>
#include <vector>

using Microsoft::WRL::ComPtr;
using Bytes = std::vector<unsigned char>;
using PixelUpload = std::function<void(BYTE*, UINT)>;

inline void require(bool valid, const char* message) {
    if (!valid) throw std::invalid_argument(message);
}

inline void check(HRESULT result, const char* step) {
    if (SUCCEEDED(result)) return;

    std::ostringstream error;
    error << step << " failed, HRESULT 0x" << std::hex << std::uppercase << unsigned(result);
    throw std::runtime_error(error.str());
}

#define DX(call) check((call), #call)

constexpr auto colorFormat = DXGI_FORMAT_R8G8B8A8_UNORM;
constexpr auto depthFormat = DXGI_FORMAT_D24_UNORM_S8_UINT;
constexpr UINT frames = 2;

struct Surface : SurfaceTarget {
    HWND window;
    ComPtr<IDXGIFactory4> factory;
    ComPtr<IDXGIAdapter1> adapter;
    ComPtr<IDXGISwapChain3> swap;
    bool tearing = false;
    std::string renderer;

    explicit Surface(HWND hwnd) : window(hwnd) {
        if (!IsWindow(hwnd)) check(E_HANDLE, "HWND");

        DX(CreateDXGIFactory2(0, IID_PPV_ARGS(&factory)));
        ComPtr<IDXGIFactory5> options;
        BOOL allow = FALSE;
        tearing = SUCCEEDED(factory.As(&options)) &&
            SUCCEEDED(options->CheckFeatureSupport(DXGI_FEATURE_PRESENT_ALLOW_TEARING, &allow, sizeof(allow))) && allow;

        ComPtr<IDXGIFactory6> preference;
        factory.As(&preference);
        for (UINT index = 0; ; ++index) {
            ComPtr<IDXGIAdapter1> candidate;
            const auto result = preference
                ? preference->EnumAdapterByGpuPreference(index, DXGI_GPU_PREFERENCE_HIGH_PERFORMANCE, IID_PPV_ARGS(&candidate))
                : factory->EnumAdapters1(index, &candidate);
            check(result, "DXGI hardware adapter selection");

            DXGI_ADAPTER_DESC1 desc{};
            DX(candidate->GetDesc1(&desc));
            if (desc.Flags & DXGI_ADAPTER_FLAG_SOFTWARE) continue;

            adapter = candidate;
            char name[512]{};
            WideCharToMultiByte(CP_UTF8, 0, desc.Description, -1, name, sizeof(name), nullptr, nullptr);
            renderer = name;
            break;
        }
    }

    void createSwapChain(IUnknown* presenter) {
        DXGI_SWAP_CHAIN_DESC1 desc{};
        desc.Width = desc.Height = 1;
        desc.Format = colorFormat;
        desc.BufferUsage = DXGI_USAGE_RENDER_TARGET_OUTPUT;
        desc.BufferCount = frames;
        desc.SampleDesc.Count = 1;
        desc.SwapEffect = DXGI_SWAP_EFFECT_FLIP_DISCARD;
        desc.Flags = tearing ? DXGI_SWAP_CHAIN_FLAG_ALLOW_TEARING : 0;

        ComPtr<IDXGISwapChain1> chain;
        DX(factory->CreateSwapChainForHwnd(presenter, window, &desc, nullptr, nullptr, &chain));
        DX(factory->MakeWindowAssociation(window, DXGI_MWA_NO_ALT_ENTER));
        DX(chain.As(&swap));
    }

    template<class Targets, class Synchronize, class Create>
    void prepareTarget(UINT w, UINT h, Targets& targets, Synchronize synchronize, Create create) {
        ensureTarget(w, h, targets, synchronize, [this, w, h] {
            DX(swap->ResizeBuffers(frames, w, h, colorFormat, tearing ? DXGI_SWAP_CHAIN_FLAG_ALLOW_TEARING : 0));
        }, create);
    }

    template<class T>
    void flip(T* device, bool vsync) {
        const auto result = swap->Present(vsync ? 1 : 0, !vsync && tearing ? DXGI_PRESENT_ALLOW_TEARING : 0);
        if (result == DXGI_ERROR_DEVICE_REMOVED || result == DXGI_ERROR_DEVICE_RESET) {
            check(device->GetDeviceRemovedReason(), "DXGI device removed");
        }
        check(result, "IDXGISwapChain::Present");
    }

    Bytes pixels(const void* source, UINT pitch) const {
        Bytes result(size_t(width) * height * 4);
        for (UINT y = 0; y < height; ++y) {
            memcpy(result.data() + y * width * 4, static_cast<const BYTE*>(source) + y * pitch, width * 4);
        }
        return result;
    }
};

// Fixed-width packet shared with D3dDrawer. Resource names are local to the current device.
struct Draw {
    UINT program, target, texture, linear, state;
    UINT vertex, offset, stride, secondVertex, secondOffset, secondStride;
    UINT index, indexOffset, indexSize, first, count;
    INT baseVertex;
    UINT instanceCount, firstInstance;
    INT x, y, width, height, left, top, right, bottom;
    UINT indirect, indirectOffset, topology;
};

struct Attribute {
    UINT location, stream, offset, format, stepRate;
};

struct Storage {
    UINT buffer, start, words;
};

using Constants = std::array<float, 48>;

template<class Element>
std::vector<Element> elements(std::span<const Attribute> attributes) {
    std::vector<Element> result;
    result.reserve(attributes.size());
    for (const auto& a : attributes) {
        Element element{};
        element.SemanticName = "TEXCOORD";
        element.SemanticIndex = a.location;
        element.Format = DXGI_FORMAT(a.format);
        element.InputSlot = a.stream;
        element.AlignedByteOffset = a.offset;
        element.InputSlotClass = decltype(element.InputSlotClass)(a.stepRate);
        element.InstanceDataStepRate = a.stepRate;
        result.push_back(element);
    }
    return result;
}

template<class Queue, class Message>
void validate(Queue* queue) {
    if (!queue) return;

    std::string errors;
    for (UINT64 i = 0; i < queue->GetNumStoredMessagesAllowedByRetrievalFilter(); ++i) {
        SIZE_T size = 0;
        DX(queue->GetMessage(i, nullptr, &size));
        Bytes storage(size);
        auto* message = reinterpret_cast<Message*>(storage.data());
        DX(queue->GetMessage(i, message, &size));
        const std::string text(message->pDescription);
        if (text.starts_with("Live ")) std::fprintf(stderr, "%s\n", text.c_str());
        const bool live = text.starts_with("Live ID3D") && !text.starts_with("Live ID3D11Device at ") &&
            !text.starts_with("Live ID3D12Device at ") && text.find("Refcount: 0") == std::string::npos;
        if (message->Severity <= 1 || live) errors += text;
    }
    queue->ClearStoredMessages();
    if (!errors.empty()) throw std::runtime_error(errors);
}

template<class Raster, class Depth, class Blend>
void pipeline(UINT state, Raster& raster, Depth& depth, Blend& blend) {
    raster.FillMode = decltype(raster.FillMode)(3);
    raster.CullMode = decltype(raster.CullMode)(1 + (state & 3));
    raster.FrontCounterClockwise = (state & 512) == 0;
    raster.DepthClipEnable = TRUE;
    depth.DepthEnable = (state & 4) != 0;
    depth.DepthWriteMask = decltype(depth.DepthWriteMask)((state >> 3) & 1);
    // Bits 10..12 encode Arc's NEVER..ALWAYS; both Direct3D comparison enums start at 1.
    depth.DepthFunc = decltype(depth.DepthFunc)(((state >> 10) & 7) + 1);

    auto& target = blend.RenderTarget[0];
    target.BlendEnable = (state & 16) != 0;
    target.SrcBlend = decltype(target.SrcBlend)(2);
    target.DestBlend = decltype(target.DestBlend)(6);
    target.BlendOp = decltype(target.BlendOp)(1);
    target.SrcBlendAlpha = target.SrcBlend;
    target.DestBlendAlpha = target.DestBlend;
    target.BlendOpAlpha = target.BlendOp;
    target.RenderTargetWriteMask = (state >> 5) & 15;
}
