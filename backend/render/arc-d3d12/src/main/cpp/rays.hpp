#pragma once

#include "rayBuildKey.hpp"
#include "rayParameters.hpp"

struct Structure {
    Resource resource;
    UINT64 size = 0;
    std::optional<RayBuildKey> previous;
};

struct RayProgram {
    ComPtr<ID3D12PipelineState> query;
    ComPtr<ID3D12StateObject> pipeline;
    Resource table;
};

struct Rays : Commands {
    ComPtr<ID3D12Device5> rayDevice;
    ComPtr<ID3D12GraphicsCommandList4> rayList;
    ComPtr<ID3D12RootSignature> rayRoot;
    std::unordered_map<UINT, Buffer> buffers;
    std::unordered_map<UINT, Texture> textures;
    std::unordered_map<UINT, Structure> structures;
    std::unordered_map<UINT, RayProgram> rayPrograms;
    Resource scratch;
    UINT64 scratchSize = 0;
    UINT features = 0;
    D3D12_FEATURE_DATA_D3D12_OPTIONS5 options{};
    D3D12_FEATURE_DATA_SHADER_MODEL model{D3D_SHADER_MODEL_6_5};

    Rays(HWND window, bool validation, bool gpuValidation) : Commands(window, validation, gpuValidation) {
        if (FAILED(device->CheckFeatureSupport(D3D12_FEATURE_D3D12_OPTIONS5, &options, sizeof(options)))) return;
        if (options.RaytracingTier < D3D12_RAYTRACING_TIER_1_0) return;
        if (FAILED(device->CheckFeatureSupport(D3D12_FEATURE_SHADER_MODEL, &model, sizeof(model)))) {
            model.HighestShaderModel = D3D_SHADER_MODEL_6_3;
            if (FAILED(device->CheckFeatureSupport(D3D12_FEATURE_SHADER_MODEL, &model, sizeof(model)))) return;
        }
        if (FAILED(device.As(&rayDevice)) || FAILED(list.As(&rayList))) return;
        if (model.HighestShaderModel >= D3D_SHADER_MODEL_6_3) features |= 2;
        if (options.RaytracingTier >= D3D12_RAYTRACING_TIER_1_1 && model.HighestShaderModel >= D3D_SHADER_MODEL_6_5) features |= 1;
    }

    void resetRays() {
        structures.clear();
        rayPrograms.clear();
        scratch.Reset();
        rayRoot.Reset();
        rayDevice.Reset();
        rayList.Reset();
    }

    bool releaseRay(UINT id) {
        if (releaseEntry(structures, id, [](auto& structure, auto keep) { keep(structure.resource.Get()); })) return true;
        return releaseEntry(rayPrograms, id, [](auto& program, auto keep) {
            keep(program.query.Get());
            keep(program.pipeline.Get());
            keep(program.table.Get());
        });
    }

    void storageImage(UINT id, UINT width, UINT height) {
        D3D12_RESOURCE_DESC desc{};
        desc.Dimension = D3D12_RESOURCE_DIMENSION_TEXTURE2D;
        desc.Width = width;
        desc.Height = height;
        desc.DepthOrArraySize = desc.MipLevels = desc.SampleDesc.Count = 1;
        desc.Format = colorFormat;
        desc.Flags = D3D12_RESOURCE_FLAG_ALLOW_UNORDERED_ACCESS;
        Texture target;
        target.image = allocate(D3D12_HEAP_TYPE_DEFAULT, desc, target.state);
        target.storageWidth = width;
        target.storageHeight = height;
        require(textures.try_emplace(id, std::move(target)).second, "Texture handle already exists");
    }

    template<class Add>
    void prepareTexture(Texture& texture, D3D12_RESOURCE_STATES state, Add add) {
        trackTransition(texture.state, state, [&](auto before, auto after) { add(makeTransition(texture.image.Get(), before, after)); });
    }

    void synchronize() {
        D3D12_RESOURCE_BARRIER written{};
        written.Type = D3D12_RESOURCE_BARRIER_TYPE_UAV;
        list->ResourceBarrier(1, &written);
    }

    void instances(D3D12_BUILD_RAYTRACING_ACCELERATION_STRUCTURE_INPUTS& input, const std::vector<UINT>& words) {
        require(words.size() % 14 == 0, "Invalid DXR instance description");
        input.Type = D3D12_RAYTRACING_ACCELERATION_STRUCTURE_TYPE_TOP_LEVEL;
        input.NumDescs = UINT(words.size() / 14);
        if (!input.NumDescs) return;

        constexpr auto stride = sizeof(D3D12_RAYTRACING_INSTANCE_DESC);
        require(input.NumDescs <= UINT_MAX / stride, "DXR instance upload is too large");
        auto upload = stage(UINT(input.NumDescs * stride), D3D12_RAYTRACING_INSTANCE_DESCS_BYTE_ALIGNMENT);
        auto entries = reinterpret_cast<D3D12_RAYTRACING_INSTANCE_DESC*>(upload.data);
        for (UINT i = 0; i < input.NumDescs; ++i) {
            const auto* entry = words.data() + i * 14;
            auto& desc = entries[i];
            desc = {};
            memcpy(desc.Transform, entry, sizeof(desc.Transform));
            desc.InstanceID = entry[12] & 0xffffff;
            desc.InstanceMask = entry[12] >> 24;
            desc.Flags = D3D12_RAYTRACING_INSTANCE_FLAG_TRIANGLE_CULL_DISABLE;
            desc.AccelerationStructure = structures.at(entry[13]).resource->GetGPUVirtualAddress();
        }
        input.InstanceDescs = upload.resource->GetGPUVirtualAddress() + upload.offset;
    }

    void triangles(D3D12_BUILD_RAYTRACING_ACCELERATION_STRUCTURE_INPUTS& input,
                   D3D12_RAYTRACING_GEOMETRY_DESC& geometry, const std::vector<UINT>& words) {
        require(words.size() == 9, "Invalid DXR geometry description");
        input.Type = D3D12_RAYTRACING_ACCELERATION_STRUCTURE_TYPE_BOTTOM_LEVEL;
        input.NumDescs = 1;
        input.pGeometryDescs = &geometry;
        geometry.Type = D3D12_RAYTRACING_GEOMETRY_TYPE_TRIANGLES;
        auto& desc = geometry.Triangles;
        auto vertices = use(buffers.at(words[0]), D3D12_RESOURCE_STATE_GENERIC_READ);
        desc.VertexBuffer = {vertices->GetGPUVirtualAddress() + words[1], words[2]};
        desc.VertexCount = words[3];
        desc.VertexFormat = DXGI_FORMAT_R32G32B32_FLOAT;
        if (words[4]) {
            require(words[6] == 2 || words[6] == 4, "Invalid DXR index format");
            auto indices = use(buffers.at(words[4]), D3D12_RESOURCE_STATE_GENERIC_READ);
            desc.IndexBuffer = indices->GetGPUVirtualAddress() + words[5];
            desc.IndexFormat = words[6] == 2 ? DXGI_FORMAT_R16_UINT : DXGI_FORMAT_R32_UINT;
            desc.IndexCount = words[7];
        }
    }

    std::array<UINT64, 3> acceleration(UINT id, bool top, bool update, const std::vector<UINT>& words) {
        require(features && frame, "DXR build requires an active frame");
        D3D12_BUILD_RAYTRACING_ACCELERATION_STRUCTURE_DESC build{};
        D3D12_RAYTRACING_GEOMETRY_DESC geometry{};
        auto& input = build.Inputs;
        if (top) instances(input, words);
        else triangles(input, geometry, words);

        const bool dynamic = top || words[8] != 0;
        input.Flags = dynamic ? D3D12_RAYTRACING_ACCELERATION_STRUCTURE_BUILD_FLAG_ALLOW_UPDATE |
            D3D12_RAYTRACING_ACCELERATION_STRUCTURE_BUILD_FLAG_PREFER_FAST_BUILD :
            D3D12_RAYTRACING_ACCELERATION_STRUCTURE_BUILD_FLAG_PREFER_FAST_TRACE;
        auto& result = structures[id];
        const auto key = top ? RayBuildKey::instances(input.NumDescs, UINT(input.Flags)) :
            RayBuildKey::triangles(input.NumDescs, UINT(input.Flags), geometry,
                words[4], words[5], words[4] ? buffers.at(words[4]).contentRevision : 0);
        D3D12_RAYTRACING_ACCELERATION_STRUCTURE_PREBUILD_INFO sizes{};
        rayDevice->GetRaytracingAccelerationStructurePrebuildInfo(&input, &sizes);
        require(sizes.ResultDataMaxSizeInBytes > 0, "Invalid DXR acceleration structure size");
        const bool refit = key.canRefit(result.previous, update, dynamic, result.size, sizes.ResultDataMaxSizeInBytes);
        Resource replacement, nextScratch;
        if (result.size < sizes.ResultDataMaxSizeInBytes) {
            D3D12_RESOURCE_DESC desc{};
            desc.Dimension = D3D12_RESOURCE_DIMENSION_BUFFER;
            desc.Width = sizes.ResultDataMaxSizeInBytes;
            desc.Height = desc.DepthOrArraySize = desc.MipLevels = desc.SampleDesc.Count = 1;
            desc.Layout = D3D12_TEXTURE_LAYOUT_ROW_MAJOR;
            desc.Flags = D3D12_RESOURCE_FLAG_ALLOW_UNORDERED_ACCESS;
            replacement = allocate(D3D12_HEAP_TYPE_DEFAULT, desc, D3D12_RESOURCE_STATE_RAYTRACING_ACCELERATION_STRUCTURE);
        }

        const auto bytes = std::max<UINT64>(256, refit ? sizes.UpdateScratchDataSizeInBytes : sizes.ScratchDataSizeInBytes);
        if (scratchSize < bytes) nextScratch = storage(bytes, D3D12_HEAP_TYPE_DEFAULT, D3D12_RESOURCE_FLAG_ALLOW_UNORDERED_ACCESS);

        // Allocate and retain both resources before changing a previously built structure. A failed
        // scratch allocation must not leave the old build key attached to an uninitialized replacement.
        if (replacement || nextScratch) retire({replacement ? result.resource.Get() : nullptr, nextScratch ? scratch.Get() : nullptr});
        if (replacement) {
            result.resource = std::move(replacement);
            result.size = sizes.ResultDataMaxSizeInBytes;
        }
        if (nextScratch) {
            scratch = std::move(nextScratch);
            scratchSize = bytes;
        }
        // COMMON promotes to UAV on a buffer. Subsequent builds reuse it after the UAV barrier.
        build.DestAccelerationStructureData = result.resource->GetGPUVirtualAddress();
        build.ScratchAccelerationStructureData = scratch->GetGPUVirtualAddress();
        if (refit) {
            input.Flags |= D3D12_RAYTRACING_ACCELERATION_STRUCTURE_BUILD_FLAG_PERFORM_UPDATE;
            build.SourceAccelerationStructureData = build.DestAccelerationStructureData;
        }
        rayList->BuildRaytracingAccelerationStructure(&build, 0, nullptr);
        synchronize();
        result.previous = key;
        return {result.size, scratchSize, refit ? 1u : 0u};
    }

    void createRayRoot() {
        if (rayRoot) return;
        D3D12_DESCRIPTOR_RANGE range{D3D12_DESCRIPTOR_RANGE_TYPE_UAV, RayUavTables::width, 0, 0, 0};
        D3D12_ROOT_PARAMETER parameters[3]{};
        parameters[0].ParameterType = D3D12_ROOT_PARAMETER_TYPE_SRV;
        parameters[0].Descriptor.ShaderRegister = 0;
        parameters[1].ParameterType = D3D12_ROOT_PARAMETER_TYPE_32BIT_CONSTANTS;
        parameters[1].Constants = {0, 0, UINT(rayParameterWords)};
        parameters[2].ParameterType = D3D12_ROOT_PARAMETER_TYPE_DESCRIPTOR_TABLE;
        parameters[2].DescriptorTable = {1, &range};
        D3D12_ROOT_SIGNATURE_DESC root{3, parameters, 0, nullptr, D3D12_ROOT_SIGNATURE_FLAG_NONE};
        ComPtr<ID3DBlob> blob;
        DX(D3D12SerializeRootSignature(&root, D3D_ROOT_SIGNATURE_VERSION_1, &blob, nullptr));
        DX(device->CreateRootSignature(0, blob->GetBufferPointer(), blob->GetBufferSize(), IID_PPV_ARGS(&rayRoot)));
    }

    static constexpr UINT stride = D3D12_RAYTRACING_SHADER_TABLE_BYTE_ALIGNMENT;

    void rayProgram(UINT id, const Bytes& code, const std::vector<std::wstring>& stages, UINT recursion) {
        RayProgram result;
        require(features & (stages.empty() ? 1 : 2), "Requested DXR capability unavailable");
        createRayRoot();
        if (stages.empty()) {
            D3D12_COMPUTE_PIPELINE_STATE_DESC desc{};
            desc.pRootSignature = rayRoot.Get();
            desc.CS = {code.data(), code.size()};
            DX(device->CreateComputePipelineState(&desc, IID_PPV_ARGS(&result.query)));
        } else {
            require(stages.size() == 3 || stages.size() == 4, "Expected generation, miss, closest hit and optional any hit");
            D3D12_DXIL_LIBRARY_DESC library{};
            library.DXILLibrary = {code.data(), code.size()};
            D3D12_HIT_GROUP_DESC hit{};
            hit.Type = D3D12_HIT_GROUP_TYPE_TRIANGLES;
            hit.HitGroupExport = L"ArcTriangles";
            hit.ClosestHitShaderImport = stages[2].c_str();
            if (stages.size() == 4) hit.AnyHitShaderImport = stages[3].c_str();

            D3D12_RAYTRACING_SHADER_CONFIG shader{32, 8};
            D3D12_RAYTRACING_PIPELINE_CONFIG pipeline{recursion};
            D3D12_GLOBAL_ROOT_SIGNATURE global{rayRoot.Get()};
            D3D12_STATE_SUBOBJECT parts[] = {
                {D3D12_STATE_SUBOBJECT_TYPE_DXIL_LIBRARY, &library},
                {D3D12_STATE_SUBOBJECT_TYPE_HIT_GROUP, &hit},
                {D3D12_STATE_SUBOBJECT_TYPE_RAYTRACING_SHADER_CONFIG, &shader},
                {D3D12_STATE_SUBOBJECT_TYPE_RAYTRACING_PIPELINE_CONFIG, &pipeline},
                {D3D12_STATE_SUBOBJECT_TYPE_GLOBAL_ROOT_SIGNATURE, &global}
            };
            D3D12_STATE_OBJECT_DESC desc{D3D12_STATE_OBJECT_TYPE_RAYTRACING_PIPELINE, 5, parts};
            DX(rayDevice->CreateStateObject(&desc, IID_PPV_ARGS(&result.pipeline)));
            ComPtr<ID3D12StateObjectProperties> properties;
            DX(result.pipeline.As(&properties));
            std::array<BYTE, stride * 3> table{};
            const wchar_t* names[] = {stages[0].c_str(), stages[1].c_str(), hit.HitGroupExport};
            for (UINT i = 0; i < 3; ++i) {
                auto shaderId = properties->GetShaderIdentifier(names[i]);
                require(shaderId != nullptr, "Missing DXR shader export");
                memcpy(table.data() + i * stride, shaderId, D3D12_SHADER_IDENTIFIER_SIZE_IN_BYTES);
            }
            result.table = storage(table.size(), D3D12_HEAP_TYPE_UPLOAD);
            void* data = nullptr;
            D3D12_RANGE empty{};
            DX(result.table->Map(0, &empty, &data));
            memcpy(data, table.data(), table.size());
            result.table->Unmap(0, nullptr);
            require(result.table->GetGPUVirtualAddress() % stride == 0, "Misaligned DXR shader table");
        }
        rayPrograms.emplace(id, std::move(result));
    }

    template<class Word>
    void trace(UINT program, UINT scene, UINT output, UINT storageId, const std::array<Word, rayParameterWords>& data) {
        static_assert(sizeof(Word) == 4);
        require(frame, "DXR requires an active command batch");
        auto& shader = rayPrograms.at(program);
        auto& target = textures.at(output);
        auto& memory = buffers.at(storageId);
        auto& top = structures.at(scene);
        require(top.resource && top.previous && top.previous->topLevel, "DXR requires a built top-level scene");
        require(target.storageWidth && target.storageHeight, "DXR output must be a storage image");
        require(memory.unorderedAccess && !memory.readback, "DXR requires an unordered-access buffer");
        const auto words = memory.size / 4;
        const RayUavTables::Key views{UavView::of(target.image.Get()), UavView::raw(memory.resource.Get(), memory.size, 0, words)};
        const auto table = frame->rayTables.bind(views, frame->cursor, capacity, [&](UINT first) {
            auto cpu = cpuDescriptor(first);
            device->CreateUnorderedAccessView(target.image.Get(), nullptr, nullptr, cpu);
            cpu.ptr += increment;
            rawUav(memory.resource.Get(), 0, words, cpu);
        }, [&] {
            transitions<RayUavTables::width>([&](auto add) {
                prepareTexture(target, D3D12_RESOURCE_STATE_UNORDERED_ACCESS, add);
                prepareBuffer(memory, D3D12_RESOURCE_STATE_UNORDERED_ACCESS, add);
            });
        });
        auto address = top.resource->GetGPUVirtualAddress();
        computeSignature(rayRoot.Get());
        bindings.compute.bindResource(0, address, [&] { list->SetComputeRootShaderResourceView(0, address); });
        computeConstants(1, data);
        computeTable(2, table);
        if (shader.query) {
            setPipeline(shader.query.Get());
            list->Dispatch(queryGroups(target.storageWidth), queryGroups(target.storageHeight), 1);
        } else {
            const auto start = shader.table->GetGPUVirtualAddress();
            D3D12_DISPATCH_RAYS_DESC desc{};
            desc.RayGenerationShaderRecord = {start, stride};
            desc.MissShaderTable = {start + stride, stride, stride};
            desc.HitGroupTable = {start + 2 * stride, stride, stride};
            desc.Width = target.storageWidth;
            desc.Height = target.storageHeight;
            desc.Depth = 1;
            bindings.pipeline.bind({shader.pipeline.Get(), true}, [&] { rayList->SetPipelineState1(shader.pipeline.Get()); });
            rayList->DispatchRays(&desc);
        }
        synchronize();
    }
};
