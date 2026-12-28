#include "dxgi.hpp"
#include "attachmentBindings.hpp"
#include "bufferCopy.hpp"
#include "constantUpload.hpp"
#include "layoutCache.hpp"
#include "pipelineBindings.hpp"
#include <variant>
#include "rawBufferViews.hpp"
#include <bit>
#include <d3d11_4.h>
#include <d3dcompiler.h>

namespace {
    struct Texture {
        ComPtr<ID3D11Texture2D> image;
        ComPtr<ID3D11ShaderResourceView> srv;
        ComPtr<ID3D11RenderTargetView> rtv;
        ComPtr<ID3D11DepthStencilView> depth;
    };

    using RawViews = d3d11::RawBufferViews<ComPtr<ID3D11UnorderedAccessView>>;

    struct Buffer {
        ComPtr<ID3D11Buffer> resource;
        std::unique_ptr<RawViews> views;
    };

    struct Program {
        ComPtr<ID3DBlob> code;
        ComPtr<ID3D11VertexShader> vertex;
        ComPtr<ID3D11PixelShader> pixel;
        d3d::LayoutCache<std::monostate, ComPtr<ID3D11InputLayout>> layouts;
    };

    struct State {
        ComPtr<ID3D11RasterizerState> raster;
        ComPtr<ID3D11DepthStencilState> depth;
        ComPtr<ID3D11BlendState> blend;
    };

    ComPtr<ID3DBlob> compile(const Bytes& source, const char* entry, const char* profile) {
        ComPtr<ID3DBlob> shader, errors;
        auto hr = D3DCompile(source.data(), source.size(), nullptr, nullptr, nullptr, entry, profile,
            D3DCOMPILE_ENABLE_STRICTNESS | D3DCOMPILE_OPTIMIZATION_LEVEL3, 0, &shader, &errors);
        check(hr, errors ? static_cast<const char*>(errors->GetBufferPointer()) : entry);
        return shader;
    }
}

struct Device : Surface {
    ComPtr<ID3D11Device> device;
    ComPtr<ID3D11DeviceContext> context;
    d3d11::AttachmentBindings attachments;
    d3d11::PipelineBindings bindings;
    ComPtr<ID3D11InfoQueue> messages;
    ComPtr<ID3D11Debug> debug;
    D3D_FEATURE_LEVEL level{};
    ComPtr<ID3D11SamplerState> sampler[2];
    ComPtr<ID3D11Buffer> constants;
    d3d11::ConstantUpload<std::tuple_size_v<Constants>> constantsData;
    ComPtr<ID3D11Buffer> copyScratch;
    UINT copyScratchSize = 0;
    std::unordered_map<UINT, Buffer> buffers;
    std::unordered_map<UINT, Texture> textures;
    std::unordered_map<UINT, Program> programs;
    std::unordered_map<UINT, State> states;
    std::unordered_map<UINT, ComPtr<ID3D11ComputeShader>> kernels;

    Device(HWND window, bool validation, int limit) : Surface(window) {
        const D3D_FEATURE_LEVEL levels[] = {
            D3D_FEATURE_LEVEL_11_1, D3D_FEATURE_LEVEL_11_0, D3D_FEATURE_LEVEL_10_1, D3D_FEATURE_LEVEL_10_0
        };
        UINT first = 0;
        while (first < std::size(levels) && levels[first] > limit) ++first;
        require(first < std::size(levels), "Direct3D 11 requires at least FL10.0");
        auto create = [&](UINT start) {
            return D3D11CreateDevice(adapter.Get(), D3D_DRIVER_TYPE_UNKNOWN, nullptr,
                validation ? D3D11_CREATE_DEVICE_DEBUG : 0, levels + start, UINT(std::size(levels)) - start,
                D3D11_SDK_VERSION, &device, &level, &context);
        };
        auto hr = create(first);
        // Older runtimes reject the entire list when they encounter FL11.1.
        if (hr == E_INVALIDARG && first == 0) hr = create(1);
        check(hr, "D3D11CreateDevice");
        if (validation) {
            DX(device.As(&debug));
            DX(device.As(&messages));
        }
        createSwapChain(device.Get());

        D3D11_BUFFER_DESC cb{};
        cb.ByteWidth = sizeof(Constants);
        cb.Usage = D3D11_USAGE_DYNAMIC;
        cb.BindFlags = D3D11_BIND_CONSTANT_BUFFER;
        cb.CPUAccessFlags = D3D11_CPU_ACCESS_WRITE;
        DX(device->CreateBuffer(&cb, nullptr, &constants));

        for (UINT i = 0; i < 2; ++i) {
            D3D11_SAMPLER_DESC desc{};
            desc.Filter = i ? D3D11_FILTER_MIN_MAG_MIP_LINEAR : D3D11_FILTER_MIN_MAG_MIP_POINT;
            desc.AddressU = desc.AddressV = desc.AddressW = D3D11_TEXTURE_ADDRESS_CLAMP;
            desc.ComparisonFunc = D3D11_COMPARISON_NEVER;
            DX(device->CreateSamplerState(&desc, &sampler[i]));
        }
        verify();
    }

    std::string profile() const {
        if (downlevel()) return renderer + (level == D3D_FEATURE_LEVEL_10_0 ? " FL10.0" : " FL10.1") + " SM4.0 DXBC";
        return renderer + (level == D3D_FEATURE_LEVEL_11_1 ? " FL11.1" : " FL11.0") + " SM5.0 DXBC";
    }

    bool downlevel() const {
        return level < D3D_FEATURE_LEVEL_11_0;
    }

    void verify() {
        validate<ID3D11InfoQueue, D3D11_MESSAGE>(messages.Get());
    }

    void finish() {
        D3D11_QUERY_DESC desc{D3D11_QUERY_EVENT, 0};
        ComPtr<ID3D11Query> event;
        DX(device->CreateQuery(&desc, &event));
        context->End(event.Get());
        context->Flush();
        HRESULT status;
        while ((status = context->GetData(event.Get(), nullptr, 0, D3D11_ASYNC_GETDATA_DONOTFLUSH)) == S_FALSE) {
            SwitchToThread();
        }
        check(status, "ID3D11DeviceContext::GetData");
    }

    void clearState() {
        context->ClearState();
        attachments = {};
        bindings = {};
    }

    void close() {
        clearState();
        finish();
        swap.Reset();
        programs.clear();
        textures.clear();
        buffers.clear();
        states.clear();
        kernels.clear();
        constants.Reset();
        copyScratch.Reset();
        for (auto& s : sampler) s.Reset();
        context->Flush();
        context.Reset();
        if (debug) DX(debug->ReportLiveDeviceObjects(D3D11_RLDO_DETAIL));
        verify();
    }

    void begin(UINT w, UINT h) {
        prepareTarget(w, h, textures, [this] {
            clearState();
            finish();
        }, [this, w, h] { texture(0, w, h, true, {}); });
    }

    void present(bool vsync) {
        unbindTarget();
        ComPtr<ID3D11Texture2D> back;
        DX(swap->GetBuffer(0, IID_PPV_ARGS(&back)));
        context->CopyResource(back.Get(), textures.at(0).image.Get());
        flip(device.Get(), vsync);
        verify();
    }

    template<class Copy>
    auto capture(Copy copy) {
        const auto& image = textures.at(0).image;
        ComPtr<ID3D11Texture2D> staging;
        D3D11_TEXTURE2D_DESC desc{};
        image->GetDesc(&desc);
        desc.BindFlags = 0;
        desc.Usage = D3D11_USAGE_STAGING;
        desc.CPUAccessFlags = D3D11_CPU_ACCESS_READ;
        DX(device->CreateTexture2D(&desc, nullptr, &staging));
        context->CopyResource(staging.Get(), image.Get());

        D3D11_MAPPED_SUBRESOURCE mapped{};
        DX(context->Map(staging.Get(), 0, D3D11_MAP_READ, 0, &mapped));
        auto data = readThenUnmap([&] { context->Unmap(staging.Get(), 0); }, [&] {
            return copy(static_cast<const BYTE*>(mapped.pData), mapped.RowPitch, width, height);
        });
        verify();
        return data;
    }

    void clear(UINT id, UINT flags, const float* color) {
        auto& target = textures.at(id);
        unbind();
        if (flags & 1) context->ClearRenderTargetView(target.rtv.Get(), color);
        if ((flags & 6) && target.depth) context->ClearDepthStencilView(target.depth.Get(), flags >> 1, 1, 0);
    }

    void program(UINT id, const Bytes& vs, const Bytes& ps) {
        Program p;
        p.code = compile(vs, "VSMain", downlevel() ? "vs_4_0" : "vs_5_0");
        auto fragment = compile(ps, "PSMain", downlevel() ? "ps_4_0" : "ps_5_0");
        DX(device->CreateVertexShader(p.code->GetBufferPointer(), p.code->GetBufferSize(), nullptr, &p.vertex));
        DX(device->CreatePixelShader(fragment->GetBufferPointer(), fragment->GetBufferSize(), nullptr, &p.pixel));
        programs.emplace(id, std::move(p));
    }

    void buffer(UINT id, UINT bytes, UINT flags) {
        D3D11_BUFFER_DESC desc{};
        desc.ByteWidth = bytes;
        if (flags & 1) desc.BindFlags |= D3D11_BIND_VERTEX_BUFFER;
        if (flags & 2) desc.BindFlags |= D3D11_BIND_INDEX_BUFFER;
        if (flags & 4) {
            desc.Usage = D3D11_USAGE_STAGING;
            desc.CPUAccessFlags = D3D11_CPU_ACCESS_READ;
        }
        if (flags & 8) desc.MiscFlags |= D3D11_RESOURCE_MISC_DRAWINDIRECT_ARGS;
        if (flags & 16) {
            desc.BindFlags |= D3D11_BIND_UNORDERED_ACCESS;
            desc.MiscFlags |= D3D11_RESOURCE_MISC_BUFFER_ALLOW_RAW_VIEWS;
        }
        ComPtr<ID3D11Buffer> resource;
        DX(device->CreateBuffer(&desc, nullptr, &resource));
        Buffer buffer{std::move(resource), (flags & 16) ? std::make_unique<RawViews>(bytes) : nullptr};
        require(buffers.try_emplace(id, std::move(buffer)).second, "Buffer handle already exists");
    }

    void write(UINT id, UINT offset, const void* data, UINT size) {
        D3D11_BOX range{offset, 0, 0, offset + size, 1, 1};
        context->UpdateSubresource(buffers.at(id).resource.Get(), 0, &range, data, 0, 0);
    }

    ID3D11Buffer* scratch(UINT bytes) {
        if (bytes > copyScratchSize) {
            D3D11_BUFFER_DESC desc{};
            desc.ByteWidth = std::bit_ceil(bytes);
            ComPtr<ID3D11Buffer> buffer;
            DX(device->CreateBuffer(&desc, nullptr, &buffer));
            copyScratch = std::move(buffer);
            copyScratchSize = desc.ByteWidth;
        }
        return copyScratch.Get();
    }

    void copy(UINT src, UINT dst, UINT size, UINT from, UINT to) {
        const auto region = [this](ID3D11Buffer* source, UINT start, ID3D11Buffer* destination, UINT offset, UINT bytes) {
            D3D11_BOX range{start, 0, 0, start + bytes, 1, 1};
            context->CopySubresourceRegion(destination, 0, offset, 0, 0, source, 0, &range);
        };
        d3d11::copyBufferRange(buffers.at(src).resource.Get(), from, buffers.at(dst).resource.Get(), to, size,
            [this](UINT bytes) { return scratch(bytes); }, region);
    }

    bool ready(UINT id) {
        auto buffer = buffers.at(id).resource.Get();
        D3D11_MAPPED_SUBRESOURCE mapped{};
        auto hr = context->Map(buffer, 0, D3D11_MAP_READ, D3D11_MAP_FLAG_DO_NOT_WAIT, &mapped);
        if (hr == DXGI_ERROR_WAS_STILL_DRAWING) return false;
        check(hr, "Map readback");
        context->Unmap(buffer, 0);
        return true;
    }

    template<class Copy>
    auto read(UINT id, UINT offset, UINT size, Copy copy) {
        auto resource = buffers.at(id).resource.Get();
        D3D11_BUFFER_DESC desc{};
        resource->GetDesc(&desc);
        require(size <= desc.ByteWidth && offset <= desc.ByteWidth - size, "Read exceeds allocation");

        D3D11_MAPPED_SUBRESOURCE mapped{};
        DX(context->Map(resource, 0, D3D11_MAP_READ, 0, &mapped));
        return readThenUnmap([&] { context->Unmap(resource, 0); }, [&] {
            return copy(static_cast<const BYTE*>(mapped.pData) + offset, size);
        });
    }

    void texture(UINT id, UINT w, UINT h, bool depth, const PixelUpload& upload) {
        Texture t;
        D3D11_TEXTURE2D_DESC desc{};
        desc.Width = w;
        desc.Height = h;
        desc.ArraySize = desc.MipLevels = desc.SampleDesc.Count = 1;
        desc.Format = colorFormat;
        desc.BindFlags = D3D11_BIND_SHADER_RESOURCE;
        if (!upload) desc.BindFlags |= D3D11_BIND_RENDER_TARGET;

        Bytes pixels;
        if (upload) {
            pixels.resize(std::size_t(w) * h * 4);
            upload(pixels.data(), w * 4);
        }
        D3D11_SUBRESOURCE_DATA data{pixels.data(), w * 4, 0};
        DX(device->CreateTexture2D(&desc, !upload ? nullptr : &data, &t.image));
        DX(device->CreateShaderResourceView(t.image.Get(), nullptr, &t.srv));
        if (!upload) DX(device->CreateRenderTargetView(t.image.Get(), nullptr, &t.rtv));

        if (depth) {
            desc.Format = depthFormat;
            desc.BindFlags = D3D11_BIND_DEPTH_STENCIL;
            ComPtr<ID3D11Texture2D> attachment;
            DX(device->CreateTexture2D(&desc, nullptr, &attachment));
            DX(device->CreateDepthStencilView(attachment.Get(), nullptr, &t.depth));
        }
        require(textures.try_emplace(id, std::move(t)).second, "Texture handle already exists");
    }

    void clearSample() {
        ID3D11ShaderResourceView* empty = nullptr;
        context->PSSetShaderResources(0, 1, &empty);
    }

    void unbindTarget() {
        attachments.target(nullptr, nullptr, [this] { clearSample(); }, [this] { context->OMSetRenderTargets(0, nullptr, nullptr); });
    }

    void unbind() {
        attachments.sample(nullptr, [this] { clearSample(); });
        unbindTarget();
    }

    State& state(UINT key) {
        if (auto it = states.find(key); it != states.end()) return it->second;

        D3D11_RASTERIZER_DESC raster{};
        D3D11_DEPTH_STENCIL_DESC depth{};
        D3D11_BLEND_DESC blend{};
        pipeline(key, raster, depth, blend);
        raster.ScissorEnable = TRUE;
        State s;
        DX(device->CreateRasterizerState(&raster, &s.raster));
        DX(device->CreateDepthStencilState(&depth, &s.depth));
        DX(device->CreateBlendState(&blend, &s.blend));
        return states.emplace(key, std::move(s)).first->second;
    }

    void uploadConstants(const Constants& data) {
        constantsData.update(data, [&] {
            D3D11_MAPPED_SUBRESOURCE mapped{};
            DX(context->Map(constants.Get(), 0, D3D11_MAP_WRITE_DISCARD, 0, &mapped));
            memcpy(mapped.pData, data.data(), sizeof(data));
            context->Unmap(constants.Get(), 0);
        });
    }

    void vertices(ID3D11Buffer* first, UINT stride, UINT offset, ID3D11Buffer* second, UINT secondStride, UINT secondOffset) {
        const d3d11::VertexStreams streams{{first, second}, {stride, secondStride}, {offset, secondOffset}};
        bindings.vertices.bind(streams, [&] {
            ID3D11Buffer* resources[] = {first, second};
            context->IASetVertexBuffers(0, 2, resources, streams.strides.data(), streams.offsets.data());
        });
    }

    void indices(ID3D11Buffer* buffer, DXGI_FORMAT format, UINT offset) {
        bindings.indices.bind({buffer, UINT(format), offset}, [&] { context->IASetIndexBuffer(buffer, format, offset); });
    }

    void draw(const Draw& d, std::span<const Attribute> layout, const Constants& data) {
        auto& p = programs.at(d.program);
        auto& target = textures.at(d.target);
        auto* sampled = d.texture ? &textures.at(d.texture) : nullptr;
        require(target.rtv != nullptr && (!sampled || sampled->image.Get() != target.image.Get()), "Invalid or conflicting render target");
        auto& s = state(d.state);
        attachments.target(target.image.Get(), target.depth.Get(), [this] { clearSample(); }, [&] {
            context->OMSetRenderTargets(1, target.rtv.GetAddressOf(), target.depth.Get());
        });
        bindings.blend.bind(s.blend.Get(), [&] { context->OMSetBlendState(s.blend.Get(), nullptr, UINT_MAX); });
        bindings.depth.bind(s.depth.Get(), [&] { context->OMSetDepthStencilState(s.depth.Get(), 0); });
        bindings.raster.bind(s.raster.Get(), [&] { context->RSSetState(s.raster.Get()); });
        bindings.viewport.bind({d.x, d.y, d.width, d.height}, [&] {
            const D3D11_VIEWPORT viewport{float(d.x), float(d.y), float(d.width), float(d.height), 0, 1};
            context->RSSetViewports(1, &viewport);
        });
        bindings.scissor.bind({d.left, d.top, d.right, d.bottom}, [&] {
            const D3D11_RECT scissor{d.left, d.top, d.right, d.bottom};
            context->RSSetScissorRects(1, &scissor);
        });

        auto& format = p.layouts.resolve({{}, std::as_bytes(layout)}, [&] {
            auto input = elements<D3D11_INPUT_ELEMENT_DESC>(layout);
            ComPtr<ID3D11InputLayout> value;
            DX(device->CreateInputLayout(input.data(), UINT(input.size()), p.code->GetBufferPointer(),
                p.code->GetBufferSize(), &value));
            return value;
        });
        bindings.layout.bind(format.Get(), [&] { context->IASetInputLayout(format.Get()); });
        bindings.topology.bind(d.topology, [&] { context->IASetPrimitiveTopology(D3D11_PRIMITIVE_TOPOLOGY(d.topology)); });
        vertices(buffers.at(d.vertex).resource.Get(), d.stride, d.offset,
            d.secondVertex ? buffers.at(d.secondVertex).resource.Get() : nullptr, d.secondStride, d.secondOffset);
        if (d.index) indices(buffers.at(d.index).resource.Get(), d.indexSize == 2 ? DXGI_FORMAT_R16_UINT : DXGI_FORMAT_R32_UINT, d.indexOffset);

        uploadConstants(data);
        bindings.vertexShader.bind(p.vertex.Get(), [&] { context->VSSetShader(p.vertex.Get(), nullptr, 0); });
        bindings.pixelShader.bind(p.pixel.Get(), [&] { context->PSSetShader(p.pixel.Get(), nullptr, 0); });
        bindings.vertexConstants.bind(constants.Get(), [&] { context->VSSetConstantBuffers(0, 1, constants.GetAddressOf()); });
        bindings.pixelConstants.bind(constants.Get(), [&] { context->PSSetConstantBuffers(0, 1, constants.GetAddressOf()); });
        attachments.sample(sampled ? sampled->image.Get() : nullptr, [&] {
            if (sampled) context->PSSetShaderResources(0, 1, sampled->srv.GetAddressOf());
            else clearSample();
        });
        const auto& sampling = sampler[d.linear != 0];
        bindings.sampler.bind(sampling.Get(), [&] { context->PSSetSamplers(0, 1, sampling.GetAddressOf()); });

        if (d.indirect) context->DrawIndexedInstancedIndirect(buffers.at(d.indirect).resource.Get(), d.indirectOffset);
        else if (d.index) context->DrawIndexedInstanced(d.count, d.instanceCount, 0, d.baseVertex, d.firstInstance);
        else context->DrawInstanced(d.count, d.instanceCount, d.first, d.firstInstance);
    }

    void kernel(UINT id, const Bytes& source) {
        auto code = compile(source, "CSMain", "cs_5_0");
        ComPtr<ID3D11ComputeShader> result;
        DX(device->CreateComputeShader(code->GetBufferPointer(), code->GetBufferSize(), nullptr, &result));
        kernels.emplace(id, std::move(result));
    }

    void dispatch(UINT id, const UINT* groups, std::span<const Storage> slots, const Constants& data) {
        constexpr unsigned capacity = D3D11_PS_CS_UAV_REGISTER_COUNT;
        require(!slots.empty() && slots.size() <= capacity, "Invalid D3D11 compute slot count");
        auto* kernel = kernels.at(id).Get();
        ComPtr<ID3D11UnorderedAccessView> views[capacity];
        ID3D11UnorderedAccessView* unordered[capacity]{};
        for (size_t i = 0; i < slots.size(); ++i) {
            const auto& slot = slots[i];
            auto& buffer = buffers.at(slot.buffer);
            require(buffer.views != nullptr, "Compute requires an unordered-access buffer");
            views[i] = buffer.views->resolve(slot.start, slot.words, [&](UINT first, UINT words) {
                D3D11_UNORDERED_ACCESS_VIEW_DESC desc{};
                desc.Format = DXGI_FORMAT_R32_TYPELESS;
                desc.ViewDimension = D3D11_UAV_DIMENSION_BUFFER;
                desc.Buffer = {first, words, D3D11_BUFFER_UAV_FLAG_RAW};
                ComPtr<ID3D11UnorderedAccessView> view;
                DX(device->CreateUnorderedAccessView(buffer.resource.Get(), &desc, &view));
                return view;
            });
            unordered[i] = views[i].Get();
        }
        // Views must not alias an active vertex/index binding. Always preserve this hazard handling on a cache hit.
        vertices(nullptr, 0, 0, nullptr, 0, 0);
        indices(nullptr, DXGI_FORMAT_R16_UINT, 0);
        uploadConstants(data);
        bindings.computeShader.bind(kernel, [&] { context->CSSetShader(kernel, nullptr, 0); });
        bindings.computeConstants.bind(constants.Get(), [&] { context->CSSetConstantBuffers(0, 1, constants.GetAddressOf()); });
        context->CSSetUnorderedAccessViews(0, UINT(slots.size()), unordered, nullptr);
        context->Dispatch(groups[0], groups[1], groups[2]);
        ID3D11UnorderedAccessView* unbound[capacity]{};
        context->CSSetUnorderedAccessViews(0, UINT(slots.size()), unbound, nullptr);
    }

    void release(UINT id) {
        kernels.erase(id);
        buffers.erase(id);
        textures.erase(id);
        programs.erase(id);
    }
};

#define ARC_METHOD(name) Java_arc_d3d11_Native_##name
#include "bridge.hpp"

JNI_CALL(jstring, createDevice, jlong hwnd, jboolean debug, jint limit) {
    return openDevice(env, hwnd, debug, limit);
} FAILURE(nullptr)

JNI_CALL(jboolean, downlevel) {
    return gpu().downlevel();
} FAILURE(false)

#include "panamaBridge.hpp"
