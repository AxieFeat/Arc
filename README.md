# Arc Engine

![Latest version](https://img.shields.io/maven-metadata/v?metadataUrl=https%3A%2F%2Frepo.arial.su%2Fsnapshots%2Farc%2Fengine%2Farc-core%2Fmaven-metadata.xml&label=Latest%20version&style=for-the-badge&color=6366f1)

[English](README.md) | [Русский](README_ru.md)

[Development roadmap (Russian)](docs/roadmap/README.md) · [Vertical slices](docs/roadmap/slices/README.md)

Arc Engine is a flexible 3D/2D game engine designed to be implementation-agnostic, allowing it to work with virtually any technology and platform.

### Features
- Modern Kotlin API
- Implementation-agnostic architecture
- Ready-to-use OpenGL and Vulkan implementations. Also can be used with Google ANGLE.
- Module-based design for easy extension and customization.
- Lightweight and simple - create games with minimal code and shader knowledge
- Multiple engine implementations in one game*
- Extensive extension system (Audio, Input, Display, Font, Model, Profiler)

\* Only one implementation can be used at runtime

The voxel scene lives in [demos/terrain](demos/terrain).
![House](media/house.png)
#### [12 API examples and launch commands](demos/README.md)

[Engine audit and verification results (Russian)](docs/GRAPHICS_AUDIT_RU.md) · [Screenshots](DEMO.md)

### API guides

- [Scoped rendering, resource ownership, instanced geometry and GPU timing](docs/graphics-passes.md)
- [Camera ray picking and hierarchical frustum culling](docs/ray-picking.md)
- [Model animation DSL and playback](docs/model-animation.md) · [Cube face culling](docs/model-face-culling.md)
- [Independent gamepad input and callback scopes](docs/gamepad-input.md)
- [OpenAL audio playback and shared voices](arc-extensions/arc-audio/README.md)
- [WebGPU renderer](backend/render/arc-webgpu/README.md) · [Vulkan renderer](backend/render/arc-vulkan/README.md)
- [Measured optimization and verification results](docs/optimization-report.md)


### Project Structure
- **arc-core**: Main engine API interfaces
- **arc-common**: Common implementation of core features (math, window, etc.)
- **arc-extra**: Extra utilities and helpers for engine usage
- **arc-opengl**: OpenGL-based engine implementation
- **arc-opengles**: OpenGLES-based engine implementation. In fact created for Google ANGLE.
- **[arc-vulkan](backend/render/arc-vulkan/README.md)**: Vulkan-based engine implementation
- **arc-extensions**: Various engine extensions
  - **arc-audio**: Audio system with OpenAL implementation
  - **arc-display**: Virtual displays system
  - **arc-font**: Font render system
  - **arc-input**: Input engine system with GLFW implementation
  - **arc-model**: LWAM models system
  - **arc-profiler**: Simple profiling system
- **arc-annotations**: Utility annotations for better API understanding
- **arc-annotation-processor**: Processor for annotations
- [demos](demos/README.md) contains one module per example. The original `:arc-demo:runDemo` task remains available.

### Requirements
- JDK 21 or higher
- Any lang for JVM (Kotlin is very recommended)
- OpenGL/OpenGLES/Direct3D/Vulkan/Metal compatible graphics card

### Setup

1. Specify the Arc repository:
> Method 1: Via a third-party repository that contains Arc Engine
> ```kotlin
> repositories {
>     maven("https://repo.arial.su/snapshots")
> }
> ```

> Method 2: Via GitHub Packages
> ```kotlin
> repositories {
>     maven("https://maven.pkg.github.com/AxieFeat/Arc") {
>         credentials {
>             // GitHub Packages requires authentication :(
>
>             username = System.getenv("GITHUB_ACTOR") // System environment variable with your GitHub login
>             password = System.getenv("GITHUB_TOKEN") // System environment variable with your GitHub token
>         }
>     }
> }
> ```

> Method 3: Via JitPack
> ```kotlin
> repositories {
>     maven("https://jitpack.io")
> }
> ```
> JitPack don't recommend for this project.

2. Add the dependency to your project:
> Use a version that has actually been published. The badge shows published Maven metadata, not necessarily the latest Git commit.
> Snapshots from main/master use the first seven commit characters; other branches append their last path segment
> (for example, commit `abc1234…` on `feat/optimization` is published as `abc1234-optimization`).
> Tagged releases from main/master use the tag without its leading `v` and the releases repository;
> tags from other branches keep the branch suffix in snapshots.
```kotlin
val arcVersion = "<published-version>"

dependencies {
    // Use the API in an existing game.
    implementation("arc.engine:arc-core:$arcVersion")


    // Or if you want to create your own game - select a backend implementation of engine.
    implementation("arc.engine:arc-opengl:$arcVersion") // For OpenGL
    implementation("arc.engine:arc-vulkan:$arcVersion") // For Vulkan

    // If you are using JitPack, you can use the following dependency:
    implementation("com.github.AxieFeat.Arc:arc-core:<first 7 symbols of commit hash>")
    // Same for other modules, just replace `arc-core` with the desired module name.
}
```

3. Add desired extensions:
```kotlin
dependencies {
    implementation("arc.engine:arc-input-glfw:$arcVersion") // For control's via GLFW.
    implementation("arc.engine:arc-audio-openal:$arcVersion") // For sound system.
    // Add other extensions as needed
}
```

### Basic Usage Example
Here's a simple example that renders a colored triangle:

```kotlin
// Note: Required imports from arc.* packages are omitted for brevity
// See the full example in demos/terrain.

fun main() {
    // Bootstrap the implementations
    ArcObjectProvider.install()
    ArcObjectProvider.bootstrap()

    // Choose one backend. Use Vulkan.preload() for Vulkan.
    OpenGL.preload()

    // Find the application in the current context
    val application: Application = Application.find()
    application.init()

    // Get shader and compile it
    val shader: ShaderInstance = getShaderInstance()
    shader.compileShaders()

    val renderContext: RenderContext = application.renderContext

    // Create buffer with our vertices
    val buffer: VertexBuffer = createBuffer(application)

    while (!application.window.shouldClose()) {
        // Begin render frame
        renderContext.beginFrame()

        shader.bind()
        renderContext.drawer.draw(buffer)
        shader.unbind()

        // End frame
        renderContext.endFrame()
    }

    buffer.cleanup()
    shader.cleanup()
    application.close()
}

private fun getShaderInstance(): ShaderInstance {
    val vertexShader = """
        #version 410

        layout (location = 0) in vec3 Position;
        layout (location = 1) in vec4 Color;

        out vec4 vertexColor;

        void main()
        {
            gl_Position = vec4(Position, 1.0);

            vertexColor = Color;
        }
        """.trimIndent().asRuntimeAsset()

    val fragmentShader = """
        #version 410

        in vec4 vertexColor;
        out vec4 FragColor;

        void main()
        {
            FragColor = vertexColor;
        }
        """.trimIndent().asRuntimeAsset()

    return ShaderInstance.of(
        vertexShader,
        fragmentShader
    )
}

private fun createBuffer(application: Application): VertexBuffer {
    val buffer: DrawBuffer = application.renderContext.drawer.begin(
        DrawerMode.TRIANGLES,
        VertexFormat.builder()
            .add(VertexFormatElement.POSITION)
            .add(VertexFormatElement.COLOR)
            .build()
    )

    buffer.addVertex(0f, 0.5f, 0f).setColor(Color.BLUE)
    buffer.addVertex(-0.5f, -0.5f, 0f).setColor(Color.RED)
    buffer.addVertex(0.5f, -0.5f, 0f).setColor(Color.GREEN)

    return buffer.use { it.build() }
}
```

For lighting, ray tracing, input and audio examples, see [demos](demos/README.md).

# Engine Philosophy

The engine does not imply direct use of LWJGL methods and internal implementations, for this reason all implementations
are **internal** classes. Users should use **only the functionality of `arc-core`** *(or other core modules)*. Using
internal implementations is highly undesirable, and dependencies like `arc.engine:arc-opengl` should
be specified only in the GAME, to initialize the OpenGL (in this case) context with a single line.

### Project Structure

(*Utility modules `arc-annotations` and `arc-annotation-processor` are excluded here*)

***arc-core*** - The main API of the engine, it consists of interfaces that are subsequently implemented by other
modules. It's important to understand that the API in this module should be generic and suitable for any rendering technology,
and you CANNOT use naming in this module that would refer to any specific implementation.

***arc-common*** - Basic implementation of arc-core, which contains functions common to all rendering technologies. For example, it
implements mathematics, window, and sound. If you create a class that is not abstract and serves only to
implement an interface from arc-core - make it `internal`. It is also not desirable to use naming
that would somehow refer to any specific implementation.

***arc-opengl*** - Engine implementation using OpenGL. In this module, it is desirable to write code
that will relate only to OpenGL. In this module, you should use naming
that refers to the fact that classes relate to OpenGL (For example, the prefix Gl at the beginning of class names). Also, if possible,
all classes should be `internal`.

***arc-opengles*** - Engine implementation using OpenGLES. In fact this module created for using with Google ANGLE. In this module, it is desirable to write code
that will relate only to OpenGLES. In this module, you should use naming
that refers to the fact that classes relate to OpenGLES (For example, the prefix Gles at the beginning of class names). Also, if possible,
all classes should be `internal`.

***arc-vulkan*** - Engine implementation using Vulkan. In this module, it is desirable to write code
that will relate only to Vulkan. In this module, you should use naming
that refers to the fact that classes relate to Vulkan (For example, the prefix Vk at the beginning of class names). Also, if possible,
all classes should be `internal`.

***arc-extensions*** - Various extensions for the engine. If possible, it is necessary to divide extensions into a similar structure
as the engine itself. That is, a `core` module with description through interfaces, a `common` module with generalized implementations, and all other
modules (For example, `opengl`, `vulkan`, `openal`, `glfw`, etc.), which will be implemented through a specific technology.
