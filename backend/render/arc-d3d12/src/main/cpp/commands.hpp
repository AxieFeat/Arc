#pragma once

#include "dxgi.hpp"
#include "commandBindings.hpp"
#include "rasterBindings.hpp"
#include "retirement.hpp"
#include "transitionBatch.hpp"
#include "uploadPages.hpp"
#include "uavTables.hpp"
#include <cstdint>
#include <initializer_list>
#include <d3d12.h>
#include <d3d12sdklayers.h>

using Resource = ComPtr<ID3D12Resource>;
using Heap = ComPtr<ID3D12DescriptorHeap>;

struct Event {
    HANDLE value = CreateEventW(nullptr, FALSE, FALSE, nullptr);

    Event() {
        if (!value) check(HRESULT_FROM_WIN32(GetLastError()), "CreateEvent");
    }

    ~Event() {
        CloseHandle(value);
    }
};

// Upload heaps stay persistently mapped for their lifetime. A batch releases them only after its fence.
struct UploadPage {
    Resource resource;
    BYTE* mapped;
};

struct Frame {
    ComPtr<ID3D12CommandAllocator> allocator;
    Heap descriptors;
    UINT cursor = 0;
    UINT64 fence = 0;
    std::vector<ComPtr<IUnknown>> retained;
    UploadPages<UploadPage> uploads;
    ComputeUavTables computeTables;
    RayUavTables rayTables;

    void recycleAfterFence() {
        computeTables.recycleAfterFence();
        rayTables.recycleAfterFence();
        retained.clear();
        uploads.recycleAfterFence();
        cursor = 0;
    }
};

struct Allocation {
    ID3D12Resource* resource;
    UINT offset;
    BYTE* data;
};

struct Buffer {
    Resource resource;
    UINT size = 0;
    bool readback = false, unorderedAccess = false;
    UINT64 lastWrite = 0;
    UINT64 contentRevision = 0;
    UINT64 epoch = 0;
    D3D12_RESOURCE_STATES state = D3D12_RESOURCE_STATE_COMMON;
};

struct Commands : Surface {
    static constexpr UINT capacity = 16384;

    ComPtr<ID3D12Device> device;
    ComPtr<ID3D12CommandQueue> queue;
    ComPtr<ID3D12Fence> fence;
    ComPtr<ID3D12GraphicsCommandList> list;
    ComPtr<ID3D12InfoQueue> messages;
    ComPtr<ID3D12DebugDevice> debug;
    Event event;
    Frame batches[frames];
    Frame* frame = nullptr;
    CommandBindings bindings;
    RasterBindings raster;
    UINT64 submitted = 0;
    UINT increment = 0;

    const bool gpuValidation;

    Commands(HWND window, bool validation, bool gpuValidation) : Surface(window), gpuValidation(gpuValidation) {
        if (validation) {
            ComPtr<ID3D12Debug> layer;
            DX(D3D12GetDebugInterface(IID_PPV_ARGS(&layer)));
            layer->EnableDebugLayer();
            if (gpuValidation) {
                ComPtr<ID3D12Debug1> extended;
                DX(layer.As(&extended));
                extended->SetEnableGPUBasedValidation(TRUE);
            }
        }
        DX(D3D12CreateDevice(adapter.Get(), D3D_FEATURE_LEVEL_11_0, IID_PPV_ARGS(&device)));
        if (validation) {
            DX(device.As(&debug));
            DX(device.As(&messages));
        }

        D3D12_FEATURE_DATA_SHADER_MODEL model{D3D_SHADER_MODEL_6_0};
        DX(device->CheckFeatureSupport(D3D12_FEATURE_SHADER_MODEL, &model, sizeof(model)));
        require(model.HighestShaderModel >= D3D_SHADER_MODEL_6_0, "DXIL requires Shader Model 6.0");

        D3D12_COMMAND_QUEUE_DESC desc{};
        desc.Type = D3D12_COMMAND_LIST_TYPE_DIRECT;
        DX(device->CreateCommandQueue(&desc, IID_PPV_ARGS(&queue)));
        createSwapChain(queue.Get());
        DX(device->CreateFence(0, D3D12_FENCE_FLAG_NONE, IID_PPV_ARGS(&fence)));
        increment = device->GetDescriptorHandleIncrementSize(D3D12_DESCRIPTOR_HEAP_TYPE_CBV_SRV_UAV);
        for (auto& batch : batches) {
            DX(device->CreateCommandAllocator(desc.Type, IID_PPV_ARGS(&batch.allocator)));
            batch.descriptors = heap(D3D12_DESCRIPTOR_HEAP_TYPE_CBV_SRV_UAV, capacity);
        }
        DX(device->CreateCommandList(0, desc.Type, batches[0].allocator.Get(), nullptr, IID_PPV_ARGS(&list)));
        DX(list->Close());
    }

    void verify() {
        validate<ID3D12InfoQueue, D3D12_MESSAGE>(messages.Get());
    }

    Heap heap(D3D12_DESCRIPTOR_HEAP_TYPE type, UINT size = 1) {
        D3D12_DESCRIPTOR_HEAP_DESC desc{};
        desc.Type = type;
        desc.NumDescriptors = size;
        if (type == D3D12_DESCRIPTOR_HEAP_TYPE_CBV_SRV_UAV) desc.Flags = D3D12_DESCRIPTOR_HEAP_FLAG_SHADER_VISIBLE;

        Heap result;
        DX(device->CreateDescriptorHeap(&desc, IID_PPV_ARGS(&result)));
        return result;
    }

    Resource allocate(D3D12_HEAP_TYPE type, const D3D12_RESOURCE_DESC& desc, D3D12_RESOURCE_STATES state) {
        Resource result;
        D3D12_HEAP_PROPERTIES props{};
        props.Type = type;
        DX(device->CreateCommittedResource(&props, D3D12_HEAP_FLAG_NONE, &desc, state, nullptr, IID_PPV_ARGS(&result)));
        return result;
    }

    Resource storage(UINT64 size, D3D12_HEAP_TYPE type, D3D12_RESOURCE_FLAGS flags = D3D12_RESOURCE_FLAG_NONE) {
        D3D12_RESOURCE_DESC desc{};
        desc.Dimension = D3D12_RESOURCE_DIMENSION_BUFFER;
        desc.Width = size;
        desc.Height = desc.DepthOrArraySize = desc.MipLevels = desc.SampleDesc.Count = 1;
        desc.Layout = D3D12_TEXTURE_LAYOUT_ROW_MAJOR;
        desc.Flags = flags;
        const auto initial = type == D3D12_HEAP_TYPE_UPLOAD ? D3D12_RESOURCE_STATE_GENERIC_READ :
            type == D3D12_HEAP_TYPE_READBACK ? D3D12_RESOURCE_STATE_COPY_DEST : D3D12_RESOURCE_STATE_COMMON;
        return allocate(type, desc, initial);
    }

    void wait(UINT64 serial) {
        if (fence->GetCompletedValue() < serial) {
            DX(fence->SetEventOnCompletion(serial, event.value));
            if (WaitForSingleObject(event.value, INFINITE) != WAIT_OBJECT_0) check(E_FAIL, "D3D12 fence");
        }
        if (fence->GetCompletedValue() == UINT64_MAX) check(device->GetDeviceRemovedReason(), "D3D12 device removed");
    }

    void record() {
        if (frame) return;
        auto& next = batches[submitted % frames];
        wait(next.fence);
        next.recycleAfterFence();
        DX(next.allocator->Reset());
        DX(list->Reset(next.allocator.Get(), nullptr));
        list->SetDescriptorHeaps(1, next.descriptors.GetAddressOf());
        bindings = {};
        raster = {};
        frame = &next;
    }

    void graphicsSignature(ID3D12RootSignature* signature) {
        bindings.graphics.bindSignature(signature, [&] { list->SetGraphicsRootSignature(signature); });
    }

    void computeSignature(ID3D12RootSignature* signature) {
        bindings.compute.bindSignature(signature, [&] { list->SetComputeRootSignature(signature); });
    }

    void setPipeline(ID3D12PipelineState* state) {
        bindings.pipeline.bind({state, false}, [&] { list->SetPipelineState(state); });
    }

    template<class Word, std::size_t Size>
    void graphicsConstants(UINT slot, const std::array<Word, Size>& data) {
        bindings.graphics.bindConstants(slot, data, [&] { list->SetGraphicsRoot32BitConstants(slot, UINT(Size), data.data(), 0); });
    }

    template<class Word, std::size_t Size>
    void computeConstants(UINT slot, const std::array<Word, Size>& data) {
        bindings.compute.bindConstants(slot, data, [&] { list->SetComputeRoot32BitConstants(slot, UINT(Size), data.data(), 0); });
    }

    void graphicsTable(UINT slot, UINT first) {
        bindings.graphics.bindTable(slot, first, [&] { list->SetGraphicsRootDescriptorTable(slot, gpuDescriptor(first)); });
    }

    void computeTable(UINT slot, UINT first) {
        bindings.compute.bindTable(slot, first, [&] { list->SetComputeRootDescriptorTable(slot, gpuDescriptor(first)); });
    }

    void submit() {
        if (!frame) return;
        DX(list->Close());
        ID3D12CommandList* commands[] = {list.Get()};
        queue->ExecuteCommandLists(1, commands);
        DX(queue->Signal(fence.Get(), submitted + 1));
        frame->fence = ++submitted;
        frame = nullptr;
    }

    void finish() {
        submit();
        wait(submitted);
        for (auto& batch : batches) batch.recycleAfterFence();
        verify();
    }

    D3D12_CPU_DESCRIPTOR_HANDLE cpuDescriptor(UINT slot) const {
        auto handle = frame->descriptors->GetCPUDescriptorHandleForHeapStart();
        handle.ptr += SIZE_T(slot) * increment;
        return handle;
    }

    D3D12_GPU_DESCRIPTOR_HANDLE gpuDescriptor(UINT slot) const {
        auto handle = frame->descriptors->GetGPUDescriptorHandleForHeapStart();
        handle.ptr += UINT64(slot) * increment;
        return handle;
    }

    void rawUav(ID3D12Resource* resource, UINT first, UINT words, D3D12_CPU_DESCRIPTOR_HANDLE destination) const {
        D3D12_UNORDERED_ACCESS_VIEW_DESC view{};
        view.Format = DXGI_FORMAT_R32_TYPELESS;
        view.ViewDimension = D3D12_UAV_DIMENSION_BUFFER;
        view.Buffer.Flags = D3D12_BUFFER_UAV_FLAG_RAW;
        view.Buffer.FirstElement = first;
        view.Buffer.NumElements = words;
        device->CreateUnorderedAccessView(resource, nullptr, &view, destination);
    }

    std::vector<ComPtr<IUnknown>>* retirementQueue() {
        if (frame) return &frame->retained;
        if (submitted && fence->GetCompletedValue() < submitted) return &batches[(submitted - 1) % frames].retained;
        return nullptr;
    }

    void retire(std::initializer_list<IUnknown*> resources) {
        retainUntilFence(retirementQueue(), [&](auto keep) { for (auto* resource : resources) keep(resource); });
    }

    template<class Registry, class Collect>
    bool releaseEntry(Registry& registry, UINT id, Collect collect) {
        return releaseAfterFence(registry, id, [this] { return retirementQueue(); }, collect);
    }

    Allocation stage(UINT bytes, UINT alignment) {
        record();
        const auto slice = frame->uploads.reserve(bytes, alignment, [this](UINT size) {
            auto resource = storage(size, D3D12_HEAP_TYPE_UPLOAD);
            BYTE* mapped = nullptr;
            D3D12_RANGE empty{};
            DX(resource->Map(0, &empty, reinterpret_cast<void**>(&mapped)));
            return UploadPage{std::move(resource), mapped};
        });
        return {slice.page.resource.Get(), slice.offset, slice.page.mapped + slice.offset};
    }

    static D3D12_RESOURCE_BARRIER makeTransition(ID3D12Resource* resource, D3D12_RESOURCE_STATES before, D3D12_RESOURCE_STATES after) {
        D3D12_RESOURCE_BARRIER change{};
        change.Type = D3D12_RESOURCE_BARRIER_TYPE_TRANSITION;
        change.Transition = {resource, D3D12_RESOURCE_BARRIER_ALL_SUBRESOURCES, before, after};
        return change;
    }

    void barrier(ID3D12Resource* resource, D3D12_RESOURCE_STATES before, D3D12_RESOURCE_STATES after) {
        if (before != after) {
            const auto change = makeTransition(resource, before, after);
            list->ResourceBarrier(1, &change);
        }
    }

    template<unsigned Capacity, class Collect>
    void transitions(Collect collect) {
        batchTransitions<D3D12_RESOURCE_BARRIER, Capacity>(collect, [this](UINT count, const auto* changes) {
            list->ResourceBarrier(count, changes);
        });
    }

    template<class Add>
    void prepareBuffer(Buffer& buffer, D3D12_RESOURCE_STATES state, Add add) {
        if (buffer.readback) {
            require(state == D3D12_RESOURCE_STATE_COPY_DEST, "Invalid access to readback memory");
            buffer.lastWrite = submitted + 1;
        } else {
            // A GPU copy, CPU upload or possible shader write invalidates an indexed BLAS refit.
            if ((state == D3D12_RESOURCE_STATE_COPY_DEST || state == D3D12_RESOURCE_STATE_UNORDERED_ACCESS) &&
                    buffer.contentRevision != UINT64_MAX) ++buffer.contentRevision;
            trackBufferTransition(submitted, buffer.epoch, D3D12_RESOURCE_STATE_COMMON, buffer.state, state, [&](auto before, auto after) {
                add(makeTransition(buffer.resource.Get(), before, after));
            });
        }
    }

    ID3D12Resource* use(Buffer& buffer, D3D12_RESOURCE_STATES state) {
        record();
        prepareBuffer(buffer, state, [this](const auto& change) { list->ResourceBarrier(1, &change); });
        return buffer.resource.Get();
    }

    void shutdown() {
        list.Reset();
        for (auto& batch : batches) batch = {};
        swap.Reset();
        fence.Reset();
        queue.Reset();
        if (debug) DX(debug->ReportLiveDeviceObjects(D3D12_RLDO_FLAGS(D3D12_RLDO_DETAIL | D3D12_RLDO_IGNORE_INTERNAL)));
        verify();
    }
};
