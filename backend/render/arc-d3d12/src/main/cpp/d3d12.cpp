#include "commands.hpp"
#include "sampledDescriptor.hpp"
#include "readbackReady.hpp"
#include "rasterPipelines.hpp"

struct Texture {
    Resource image, depth;
    Heap rtv, dsv;
    SampledDescriptor sampled;
    UINT storageWidth = 0, storageHeight = 0;
    D3D12_RESOURCE_STATES state = D3D12_RESOURCE_STATE_COMMON;
};

struct Program {
    Bytes vertex, pixel;
    RasterPipelines<ComPtr<ID3D12PipelineState>> pipelines;
};

#include "rays.hpp"

struct Device : Rays {
    ComPtr<ID3D12RootSignature> roots[2];
    ComPtr<ID3D12CommandSignature> indirect;
    SampledDescriptor nullSampled;
    std::unordered_map<UINT, Program> programs;
    ComPtr<ID3D12RootSignature> computeRoot;
    std::unordered_map<UINT, ComPtr<ID3D12PipelineState>> kernels;

    Device(HWND window, bool validation, bool gpuValidation) : Rays(window, validation, gpuValidation) {
        for (UINT i = 0; i < 2; ++i) roots[i] = signature(i != 0);

        D3D12_INDIRECT_ARGUMENT_DESC argument{};
        argument.Type = D3D12_INDIRECT_ARGUMENT_TYPE_DRAW_INDEXED;
        D3D12_COMMAND_SIGNATURE_DESC desc{};
        desc.ByteStride = sizeof(D3D12_DRAW_INDEXED_ARGUMENTS);
        desc.NumArgumentDescs = 1;
        desc.pArgumentDescs = &argument;
        DX(device->CreateCommandSignature(&desc, nullptr, IID_PPV_ARGS(&indirect)));
        verify();
    }

    std::string profile() const {
        return renderer + " SM6.0 DXIL" + (features == 3 ? " DXR1.1 SM6.5" : features == 2 ? " DXR1.0 SM6.3" : " no DXR")
            + (gpuValidation ? " GBV" : "");
    }

    void close() {
        finish();
        textures.clear();
        buffers.clear();
        programs.clear();
        kernels.clear();
        computeRoot.Reset();
        indirect.Reset();
        for (auto& root : roots) root.Reset();
        resetRays();
        shutdown();
    }

    ComPtr<ID3D12RootSignature> signature(bool linear) {
        D3D12_DESCRIPTOR_RANGE range{D3D12_DESCRIPTOR_RANGE_TYPE_SRV, 1, 0, 0, 0};
        D3D12_ROOT_PARAMETER parameters[2]{};
        parameters[0].ParameterType = D3D12_ROOT_PARAMETER_TYPE_32BIT_CONSTANTS;
        parameters[0].Constants = {0, 0, sizeof(Constants) / 4};
        parameters[1].ParameterType = D3D12_ROOT_PARAMETER_TYPE_DESCRIPTOR_TABLE;
        parameters[1].DescriptorTable = {1, &range};
        parameters[1].ShaderVisibility = D3D12_SHADER_VISIBILITY_PIXEL;

        D3D12_STATIC_SAMPLER_DESC sampler{};
        sampler.Filter = linear ? D3D12_FILTER_MIN_MAG_MIP_LINEAR : D3D12_FILTER_MIN_MAG_MIP_POINT;
        sampler.AddressU = sampler.AddressV = sampler.AddressW = D3D12_TEXTURE_ADDRESS_MODE_CLAMP;
        sampler.ComparisonFunc = D3D12_COMPARISON_FUNC_NEVER;
        sampler.ShaderVisibility = D3D12_SHADER_VISIBILITY_PIXEL;
        sampler.MaxAnisotropy = 1;

        D3D12_ROOT_SIGNATURE_DESC desc{2, parameters, 1, &sampler, D3D12_ROOT_SIGNATURE_FLAG_ALLOW_INPUT_ASSEMBLER_INPUT_LAYOUT};
        ComPtr<ID3DBlob> code, error;
        auto hr = D3D12SerializeRootSignature(&desc, D3D_ROOT_SIGNATURE_VERSION_1, &code, &error);
        check(hr, error ? static_cast<const char*>(error->GetBufferPointer()) : "D3D12SerializeRootSignature");
        ComPtr<ID3D12RootSignature> result;
        DX(device->CreateRootSignature(0, code->GetBufferPointer(), code->GetBufferSize(), IID_PPV_ARGS(&result)));
        return result;
    }

    void transition(Texture& texture, D3D12_RESOURCE_STATES state) {
        prepareTexture(texture, state, [this](const auto& change) { list->ResourceBarrier(1, &change); });
    }

    void begin(UINT w, UINT h) {
        prepareTarget(w, h, textures, [this] { finish(); }, [this, w, h] { texture(0, w, h, true, {}); });
        record();
    }

    void present(bool vsync) {
        auto& target = textures.at(0);
        ComPtr<ID3D12Resource> back;
        DX(swap->GetBuffer(swap->GetCurrentBackBufferIndex(), IID_PPV_ARGS(&back)));
        transitions<2>([&](auto add) {
            prepareTexture(target, D3D12_RESOURCE_STATE_COPY_SOURCE, add);
            add(makeTransition(back.Get(), D3D12_RESOURCE_STATE_PRESENT, D3D12_RESOURCE_STATE_COPY_DEST));
        });
        list->CopyResource(back.Get(), target.image.Get());
        barrier(back.Get(), D3D12_RESOURCE_STATE_COPY_DEST, D3D12_RESOURCE_STATE_PRESENT);
        submit();
        flip(device.Get(), vsync);
        verify();
    }

    D3D12_TEXTURE_COPY_LOCATION footprint(ID3D12Resource* buffer, UINT offset, UINT w, UINT h) {
        D3D12_TEXTURE_COPY_LOCATION location{};
        location.pResource = buffer;
        location.Type = D3D12_TEXTURE_COPY_TYPE_PLACED_FOOTPRINT;
        constexpr UINT alignment = D3D12_TEXTURE_DATA_PITCH_ALIGNMENT;
        const auto pitch = (w * 4 + alignment - 1) & ~(alignment - 1);
        location.PlacedFootprint = {offset, {colorFormat, w, h, 1, pitch}};
        return location;
    }

    template<class Copy>
    auto capture(Copy copy) {
        record();
        auto& target = textures.at(0);
        transition(target, D3D12_RESOURCE_STATE_COPY_SOURCE);
        auto dst = footprint(nullptr, 0, width, height);
        UINT pitch = dst.PlacedFootprint.Footprint.RowPitch;
        auto staging = storage(UINT64(pitch) * height, D3D12_HEAP_TYPE_READBACK);
        dst.pResource = staging.Get();
        D3D12_TEXTURE_COPY_LOCATION src{};
        src.pResource = target.image.Get();
        src.Type = D3D12_TEXTURE_COPY_TYPE_SUBRESOURCE_INDEX;
        retire({staging.Get()}); // Keep the destination alive even if submitting or waiting fails.
        list->CopyTextureRegion(&dst, 0, 0, 0, &src, nullptr);
        finish();

        void* address = nullptr;
        DX(staging->Map(0, nullptr, &address));
        D3D12_RANGE empty{};
        return readThenUnmap([&] { staging->Unmap(0, &empty); }, [&] {
            return copy(static_cast<const BYTE*>(address), pitch, width, height);
        });
    }

    void clear(UINT id, UINT flags, const float* color) {
        auto& target = textures.at(id);
        transition(target, D3D12_RESOURCE_STATE_RENDER_TARGET);
        if (flags & 1) list->ClearRenderTargetView(target.rtv->GetCPUDescriptorHandleForHeapStart(), color, 0, nullptr);
        if ((flags & 6) && target.dsv) {
            list->ClearDepthStencilView(target.dsv->GetCPUDescriptorHandleForHeapStart(),
                D3D12_CLEAR_FLAGS(flags >> 1), 1, 0, 0, nullptr);
        }
    }

    void program(UINT id, const Bytes& vs, const Bytes& ps) {
        programs.emplace(id, Program{vs, ps, {}});
    }

    void buffer(UINT id, UINT bytes, UINT flags) {
        const bool readback = flags & 4;
        const bool unorderedAccess = flags & 16;
        auto access = unorderedAccess ? D3D12_RESOURCE_FLAG_ALLOW_UNORDERED_ACCESS : D3D12_RESOURCE_FLAG_NONE;
        auto resource = storage(bytes, readback ? D3D12_HEAP_TYPE_READBACK : D3D12_HEAP_TYPE_DEFAULT, access);
        buffers.emplace(id, Buffer{resource, bytes, readback, unorderedAccess});
    }

    void write(UINT id, UINT offset, const void* data, UINT size) {
        auto upload = stage(size, 1);
        memcpy(upload.data, data, size);
        auto dst = use(buffers.at(id), D3D12_RESOURCE_STATE_COPY_DEST);
        list->CopyBufferRegion(dst, offset, upload.resource, upload.offset, size);
    }

    void copy(UINT src, UINT dst, UINT size, UINT from, UINT to) {
        auto source = use(buffers.at(src), D3D12_RESOURCE_STATE_COPY_SOURCE);
        if (src == dst) {
            auto temp = storage(size, D3D12_HEAP_TYPE_DEFAULT);
            retire({temp.Get()}); // No command may reference this temporary before its fence owner is registered.
            barrier(temp.Get(), D3D12_RESOURCE_STATE_COMMON, D3D12_RESOURCE_STATE_COPY_DEST);
            list->CopyBufferRegion(temp.Get(), 0, source, from, size);
            barrier(temp.Get(), D3D12_RESOURCE_STATE_COPY_DEST, D3D12_RESOURCE_STATE_COPY_SOURCE);
            source = temp.Get();
            from = 0;
        }
        auto destination = use(buffers.at(dst), D3D12_RESOURCE_STATE_COPY_DEST);
        list->CopyBufferRegion(destination, to, source, from, size);
    }

    bool ready(UINT id) {
        const auto lastWrite = buffers.at(id).lastWrite;
        return readbackReady(fence->GetCompletedValue(), lastWrite, [this] {
            check(device->GetDeviceRemovedReason(), "D3D12 device removed");
        });
    }

    template<class Copy>
    auto read(UINT id, UINT offset, UINT size, Copy copy) {
        auto& buffer = buffers.at(id);
        require(buffer.readback && buffer.lastWrite <= submitted, "Submit readback first");
        require(size <= buffer.size && offset <= buffer.size - size, "Read exceeds allocation");
        wait(buffer.lastWrite);
        D3D12_RANGE range{offset, offset + size};
        BYTE* address = nullptr;
        DX(buffer.resource->Map(0, &range, reinterpret_cast<void**>(&address)));
        D3D12_RANGE empty{};
        return readThenUnmap([&] { buffer.resource->Unmap(0, &empty); }, [&] { return copy(address + offset, size); });
    }

    D3D12_TEXTURE_COPY_LOCATION stageTexture(UINT w, UINT h, const PixelUpload& upload) {
        auto source = footprint(nullptr, 0, w, h);
        const auto pitch = source.PlacedFootprint.Footprint.RowPitch;
        const auto bytes = UINT64(pitch) * h;
        require(bytes <= UINT_MAX, "Texture upload is too large");
        const auto allocation = stage(UINT(bytes), D3D12_TEXTURE_DATA_PLACEMENT_ALIGNMENT);
        upload(allocation.data, pitch);
        source.pResource = allocation.resource;
        source.PlacedFootprint.Offset = allocation.offset;
        return source;
    }

    void texture(UINT id, UINT w, UINT h, bool depth, const PixelUpload& upload) {
        D3D12_RESOURCE_DESC desc{};
        desc.Dimension = D3D12_RESOURCE_DIMENSION_TEXTURE2D;
        desc.Width = w;
        desc.Height = h;
        desc.DepthOrArraySize = desc.MipLevels = desc.SampleDesc.Count = 1;
        desc.Format = colorFormat;
        if (!upload) desc.Flags = D3D12_RESOURCE_FLAG_ALLOW_RENDER_TARGET;

        Texture target;
        target.image = allocate(D3D12_HEAP_TYPE_DEFAULT, desc, target.state);
        if (!upload) {
            target.rtv = heap(D3D12_DESCRIPTOR_HEAP_TYPE_RTV);
            device->CreateRenderTargetView(target.image.Get(), nullptr, target.rtv->GetCPUDescriptorHandleForHeapStart());
        }
        if (depth) {
            desc.Format = depthFormat;
            desc.Flags = D3D12_RESOURCE_FLAG_ALLOW_DEPTH_STENCIL;
            target.depth = allocate(D3D12_HEAP_TYPE_DEFAULT, desc, D3D12_RESOURCE_STATE_DEPTH_WRITE);
            target.dsv = heap(D3D12_DESCRIPTOR_HEAP_TYPE_DSV);
            device->CreateDepthStencilView(target.depth.Get(), nullptr, target.dsv->GetCPUDescriptorHandleForHeapStart());
        }

        // Reading the Java array, allocating descriptors and registering ownership can all fail.
        // No command may reference this texture before these operations succeed.
        const auto source = upload ? stageTexture(w, h, upload) : D3D12_TEXTURE_COPY_LOCATION{};
        const auto [entry, added] = textures.try_emplace(id, std::move(target));
        require(added, "Texture handle already exists");
        if (upload) {
            auto& owned = entry->second;
            D3D12_TEXTURE_COPY_LOCATION destination{};
            destination.Type = D3D12_TEXTURE_COPY_TYPE_SUBRESOURCE_INDEX;
            destination.pResource = owned.image.Get();
            transition(owned, D3D12_RESOURCE_STATE_COPY_DEST);
            list->CopyTextureRegion(&destination, 0, 0, 0, &source, nullptr);
            transition(owned, D3D12_RESOURCE_STATE_PIXEL_SHADER_RESOURCE);
        }
    }

    ID3D12PipelineState* state(const Draw& d, std::span<const Attribute> layout, bool depth) {
        auto& program = programs.at(d.program);
        static_assert(sizeof(Attribute) == 5 * sizeof(UINT)); // The bridge packet is five contiguous 32-bit words.
        const auto topology = d.topology == D3D_PRIMITIVE_TOPOLOGY_LINELIST || d.topology == D3D_PRIMITIVE_TOPOLOGY_LINESTRIP
            ? D3D12_PRIMITIVE_TOPOLOGY_TYPE_LINE : D3D12_PRIMITIVE_TOPOLOGY_TYPE_TRIANGLE;
        const auto effective = RasterPipelineState::of(d.state, topology, d.linear != 0, depth);
        const RasterPipelineView view{effective, std::as_bytes(layout)};
        return program.pipelines.resolve(view, [&] {
            auto inputs = elements<D3D12_INPUT_ELEMENT_DESC>(layout);
            D3D12_GRAPHICS_PIPELINE_STATE_DESC desc{};
            desc.pRootSignature = roots[effective.linear].Get();
            desc.VS = {program.vertex.data(), program.vertex.size()};
            desc.PS = {program.pixel.data(), program.pixel.size()};
            desc.InputLayout = {inputs.data(), UINT(inputs.size())};
            desc.PrimitiveTopologyType = topology;
            desc.SampleMask = UINT_MAX;
            desc.SampleDesc.Count = 1;
            desc.NumRenderTargets = 1;
            desc.RTVFormats[0] = colorFormat;
            if (effective.depth) desc.DSVFormat = depthFormat;
            pipeline(effective.flags, desc.RasterizerState, desc.DepthStencilState, desc.BlendState);
            ComPtr<ID3D12PipelineState> value;
            DX(device->CreateGraphicsPipelineState(&desc, IID_PPV_ARGS(&value)));
            return value;
        }).Get();
    }

    void vertex(UINT slot, UINT id, UINT offset, UINT stride) {
        auto& buffer = buffers.at(id);
        const auto input = InputView::buffer(buffer.resource.Get(), buffer.size, offset, stride);
        // Copies and UAV dispatches can change the resource state even if the same view is still bound.
        auto* resource = use(buffer, D3D12_RESOURCE_STATE_GENERIC_READ);
        raster.vertices[slot].bind(input, [&] {
            D3D12_VERTEX_BUFFER_VIEW view{resource->GetGPUVirtualAddress() + input.offset, input.size, input.format};
            list->IASetVertexBuffers(slot, 1, &view);
        });
    }

    void bind(UINT texture) {
        auto* source = texture ? &textures.at(texture) : nullptr;
        // A cached descriptor is still valid after rendering to the texture; the resource state is not.
        if (source) transition(*source, D3D12_RESOURCE_STATE_PIXEL_SHADER_RESOURCE);

        auto& sampled = source ? source->sampled : nullSampled;
        auto slot = sampled.resolve(submitted + 1, frame->cursor, capacity, [&](UINT index) {
            auto cpu = cpuDescriptor(index);
            if (source) {
                device->CreateShaderResourceView(source->image.Get(), nullptr, cpu);
            } else {
                D3D12_SHADER_RESOURCE_VIEW_DESC nullView{};
                nullView.Format = colorFormat;
                nullView.ViewDimension = D3D12_SRV_DIMENSION_TEXTURE2D;
                nullView.Shader4ComponentMapping = D3D12_DEFAULT_SHADER_4_COMPONENT_MAPPING;
                nullView.Texture2D.MipLevels = 1;
                device->CreateShaderResourceView(nullptr, &nullView, cpu);
            }
        });
        graphicsTable(1, slot);
    }

    void draw(const Draw& d, std::span<const Attribute> layout, const Constants& data) {
        auto& target = textures.at(d.target);
        require(target.rtv != nullptr, "Drawing requires a render target");
        transition(target, D3D12_RESOURCE_STATE_RENDER_TARGET);
        raster.targets.bind({target.image.Get(), target.depth.Get()}, [&] {
            auto rtv = target.rtv->GetCPUDescriptorHandleForHeapStart();
            auto dsv = target.dsv ? target.dsv->GetCPUDescriptorHandleForHeapStart() : D3D12_CPU_DESCRIPTOR_HANDLE{};
            list->OMSetRenderTargets(1, &rtv, FALSE, target.dsv ? &dsv : nullptr);
        });
        graphicsSignature(roots[d.linear != 0].Get());
        setPipeline(state(d, layout, target.depth != nullptr));
        graphicsConstants(0, data);
        bind(d.texture);
        raster.viewport.bind({d.x, d.y, d.width, d.height}, [&] {
            D3D12_VIEWPORT viewport{float(d.x), float(d.y), float(d.width), float(d.height), 0, 1};
            list->RSSetViewports(1, &viewport);
        });
        raster.scissor.bind({d.left, d.top, d.right, d.bottom}, [&] {
            D3D12_RECT scissor{d.left, d.top, d.right, d.bottom};
            list->RSSetScissorRects(1, &scissor);
        });
        raster.topology.bind(d.topology, [&] { list->IASetPrimitiveTopology(D3D_PRIMITIVE_TOPOLOGY(d.topology)); });
        vertex(0, d.vertex, d.offset, d.stride);
        if (d.secondVertex) vertex(1, d.secondVertex, d.secondOffset, d.secondStride);
        if (d.index) {
            auto& index = buffers.at(d.index);
            const auto input = InputView::indices(index.resource.Get(), index.size, d.indexOffset, d.indexSize);
            auto* resource = use(index, D3D12_RESOURCE_STATE_GENERIC_READ);
            raster.index.bind(input, [&] {
                D3D12_INDEX_BUFFER_VIEW view{resource->GetGPUVirtualAddress() + input.offset, input.size,
                    input.format == 2 ? DXGI_FORMAT_R16_UINT : DXGI_FORMAT_R32_UINT};
                list->IASetIndexBuffer(&view);
            });
        }
        if (d.indirect) {
            auto arguments = use(buffers.at(d.indirect), D3D12_RESOURCE_STATE_GENERIC_READ);
            list->ExecuteIndirect(indirect.Get(), 1, arguments, d.indirectOffset, nullptr, 0);
        } else if (d.index) {
            list->DrawIndexedInstanced(d.count, d.instanceCount, 0, d.baseVertex, d.firstInstance);
        } else {
            list->DrawInstanced(d.count, d.instanceCount, d.first, d.firstInstance);
        }
    }

    void kernel(UINT id, const Bytes& code) {
        if (!computeRoot) {
            D3D12_DESCRIPTOR_RANGE range{D3D12_DESCRIPTOR_RANGE_TYPE_UAV, ComputeUavTables::width, 0, 0, 0};
            D3D12_ROOT_PARAMETER parameters[2]{};
            parameters[0].ParameterType = D3D12_ROOT_PARAMETER_TYPE_32BIT_CONSTANTS;
            parameters[0].Constants = {0, 0, sizeof(Constants) / 4};
            parameters[1].ParameterType = D3D12_ROOT_PARAMETER_TYPE_DESCRIPTOR_TABLE;
            parameters[1].DescriptorTable = {1, &range};
            D3D12_ROOT_SIGNATURE_DESC root{2, parameters, 0, nullptr, D3D12_ROOT_SIGNATURE_FLAG_NONE};
            ComPtr<ID3DBlob> blob;
            DX(D3D12SerializeRootSignature(&root, D3D_ROOT_SIGNATURE_VERSION_1, &blob, nullptr));
            DX(device->CreateRootSignature(0, blob->GetBufferPointer(), blob->GetBufferSize(), IID_PPV_ARGS(&computeRoot)));
        }
        D3D12_COMPUTE_PIPELINE_STATE_DESC desc{};
        desc.pRootSignature = computeRoot.Get();
        desc.CS = {code.data(), code.size()};
        ComPtr<ID3D12PipelineState> result;
        DX(device->CreateComputePipelineState(&desc, IID_PPV_ARGS(&result)));
        kernels.emplace(id, std::move(result));
    }

    void dispatch(UINT id, const UINT* groups, std::span<const Storage> slots, const Constants& data) {
        require(frame && !slots.empty() && slots.size() <= ComputeUavTables::width, "Invalid D3D12 compute bindings");
        auto* pipeline = kernels.at(id).Get();
        std::array<Buffer*, ComputeUavTables::width> bound{};
        ComputeUavTables::Key views{};
        for (std::size_t i = 0; i < slots.size(); ++i) {
            const auto& slot = slots[i];
            auto& buffer = buffers.at(slot.buffer);
            require(buffer.unorderedAccess && !buffer.readback, "Compute requires an unordered-access buffer");
            bound[i] = &buffer;
            views[i] = UavView::raw(buffer.resource.Get(), buffer.size, slot.start, slot.words);
        }
        const auto table = frame->computeTables.bind(views, frame->cursor, capacity, [&](UINT first) {
            auto cpu = cpuDescriptor(first);
            for (std::size_t i = 0; i < bound.size(); ++i) {
                if (bound[i]) rawUav(bound[i]->resource.Get(), views[i].first, views[i].words, cpu);
                else rawUav(nullptr, 0, 1, cpu);
                cpu.ptr += increment;
            }
        }, [&] {
            transitions<ComputeUavTables::width>([&](auto add) {
                for (std::size_t i = 0; i < slots.size(); ++i) prepareBuffer(*bound[i], D3D12_RESOURCE_STATE_UNORDERED_ACCESS, add);
            });
        });

        computeSignature(computeRoot.Get());
        setPipeline(pipeline);
        computeConstants(0, data);
        computeTable(1, table);
        list->Dispatch(groups[0], groups[1], groups[2]);
        D3D12_RESOURCE_BARRIER written{};
        written.Type = D3D12_RESOURCE_BARRIER_TYPE_UAV;
        list->ResourceBarrier(1, &written);
    }

    void release(UINT id) {
        if (releaseRay(id)) return;
        if (releaseEntry(kernels, id, [](auto& kernel, auto keep) { keep(kernel.Get()); })) return;
        if (releaseEntry(buffers, id, [](auto& buffer, auto keep) { keep(buffer.resource.Get()); })) return;
        if (releaseEntry(textures, id, [](auto& texture, auto keep) {
            keep(texture.image.Get());
            keep(texture.depth.Get());
        })) return;
        releaseEntry(programs, id, [](auto& shader, auto keep) {
            shader.pipelines.each([&](const auto& pso) { keep(pso.Get()); });
        });
    }
};

#define ARC_METHOD(name) Java_arc_d3d12_Native_##name
#include "bridge.hpp"
#include "dxr.hpp"
#include "readyBridge.hpp"
#include "uploadBridge.hpp"

extern "C" __declspec(dllexport) std::int32_t arc_d3d12_ready_v1(
        std::int32_t id, std::int32_t* output, char* error, std::int32_t capacity) noexcept {
    return static_cast<std::int32_t>(readyBridge::query(id, output, error, capacity, [](std::uint32_t buffer) {
        return gpu().ready(buffer);
    }));
}

// Only the explicitly selected FFM upload route uses this export; the JNI write remains unchanged.
extern "C" __declspec(dllexport) std::int32_t arc_d3d12_write_v1(
        std::int32_t id, std::int32_t offset, const void* input, std::int32_t size, char* error, std::int32_t capacity) noexcept {
    return static_cast<std::int32_t>(uploadBridge::submit(id, offset, input, size, error, capacity,
        [](std::uint32_t buffer, std::uint32_t destination, const void* bytes, std::uint32_t length) {
            auto& target = gpu();
            // Refuse an invalid destination before reserving native upload space or recording commands.
            const auto& allocation = target.buffers.at(buffer);
            require(uploadBridge::validRange(allocation.size, allocation.readback, destination, length), "Invalid D3D12 upload range");
            target.write(buffer, destination, bytes, length);
        }));
}

JNI_CALL(jstring, createDevice, jlong hwnd, jboolean debug, jboolean validation) {
    return openDevice(env, hwnd, debug, validation);
} FAILURE(nullptr)
