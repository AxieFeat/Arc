package arc.demo

import arc.graphics.BufferDescription
import arc.graphics.BufferUsage
import arc.graphics.FeaturePolicy
import arc.graphics.MemoryUsage
import arc.raytracing.RayTracingInstance
import arc.raytracing.rayTracing
import arc.raytracing.vk.vulkanRayTracing
import korlibs.math.geom.Matrix4
import kotlin.math.sin
import korlibs.math.geom.Vector3F as V


fun main() {
    runDemo(configure = { rayTracing(query = FeaturePolicy.REQUIRED) }) {
        ownTarget = true
        val rays = own(device.vulkanRayTracing())
        val sphere = raySphere()
        val floor = rayQuad()
        val scene = own(rays.createScene())
        val query = own(rays.createQuery(QUERY))
        val raysOut = own(RayOutput(this, Int.SIZE_BYTES))
        val parameters = raysOut.parameters
        val sample = if (verifying) {
            val usage = setOf(BufferUsage.TRANSFER_DESTINATION)
            own(device.createBuffer(BufferDescription(Int.SIZE_BYTES.toLong(), usage, MemoryUsage.READBACK)))
        } else null
        if (sample != null) {
            afterFrame {
                val hit = sample.read().first().toInt()
                check(hit == if (alternate) 1 else 2) { "Unexpected hit $hit for mask ${parameters[0]}" }
            }
        }

        var moving: RayTracingInstance? = null
        var bounces = 3
        var gloss = 0.72f
        panel.scene("Mercury", "RAY QUERY", "Space   Mask foreground")
        panel.slider("Reflections", 3f, 0f, 5f, 1f) { bounces = it.toInt() }
        panel.slider("Reflectance", gloss, 0f, 1f) { gloss = it }
        panel.animation()
        panel.button("Toggle mask") { alternate = !alternate }

        onFrame { time ->
            val t = time * 0.97f
            val transform = pose(V(0.54f * sin(t), 1.1f + 0.2f * sin(2 * t), 0.6f)).scaled(0.83f, 0.83f, 0.83f)
            if (moving == null) {
                val orb = rays.createGeometry(sphere)
                scene.add(rays.createGeometry(floor), Matrix4.IDENTITY.scaled(40f, 1f, 40f), 3, 1)
                scene.add(orb, pose(V(0f, 1.13f, -1.08f)).scaled(1.13f, 1.13f, 1.13f), 1, 1)
                moving = scene.add(orb, transform, 2, 2)
                for (i in 0..11) {
                    val radius = 0.24f + 0.4f * (i % 3)
                    val p = radial(i * TAU / 12) * 2.75f + up * radius
                    if (p.z > 1.6f) continue
                    scene.add(orb, pose(p).scaled(radius, radius, radius), 4 + i, 1)
                }
                scene.build()
            } else {
                checkNotNull(moving).transform = transform
            }

            scene.update()
            camera.track(0f, 0.159f, 6.68f, up * 1.04f)
            raysOut.prepare()
            parameters[0] = if (alternate) 1 else 3
            parameters[1] = bounces
            parameters[2] = gloss.toBits()
            parameters[3] = panel.offset.toBits()
            parameters[4] = output.aspect.toBits()
            query.traceRays(scene, raysOut.image, raysOut.storage, parameters)
            if (sample != null) {
                val pixel = output.height / 2 * output.width + ((1f + panel.offset) * output.width / 2).toInt()
                raysOut.storage.copyTo(sample, sample.size, pixel.toLong() * Int.SIZE_BYTES)
            }

            output.present(raysOut.image)
            panel.caption = "Mask 0x0${parameters[0]}    /    ${rays.stats.geometryBuilds} BLAS"
        }
    }
}

private const val QUERY = """
    #version 460
    #extension GL_EXT_ray_query : require
    layout(local_size_x = 8, local_size_y = 8) in;
    layout(binding = 0) uniform accelerationStructureEXT scene;
    layout(binding = 1, rgba8) uniform writeonly image2D destination;
    layout(binding = 2, std430) writeonly buffer Hits { uint ids[]; };
    layout(push_constant) uniform Parameters {
        uint mask;
        int depth;
        float gloss;
        float shift;
        float aspect;
        vec4 eye;
        vec4 front;
        vec4 right;
        vec4 vertical;
    };

    vec3 studio(vec3 d) {
        vec3 c = mix(vec3(.48,.68,.85),vec3(.03,.07,.19),smoothstep(-.13,.53,d.y));
        c += vec3(1.,.72,.46)*pow(max(dot(d,normalize(vec3(-.6,.8,-.4))),0.),14.);
        if (d.y > .38 && abs(d.x) < .24 && d.z > 0.) c += 2.;
        return c;
    }

    void main() {
        ivec2 pixel = ivec2(gl_GlobalInvocationID.xy);
        ivec2 extent = imageSize(destination);
        if (any(greaterThanEqual(pixel,extent))) return;
        vec2 p = (vec2(pixel) + .5) * 2. / vec2(extent) - 1.;
        vec3 o = eye.xyz;
        vec3 d = normalize(front.xyz*3. + right.xyz*(p.x-shift)*aspect + vertical.xyz*p.y);
        vec3 color = vec3(0);
        vec3 weight = vec3(1);
        vec3 light = normalize(vec3(-.55,1,.48));
        rayQueryEXT ray;
        for (int i=0;i<=depth;++i) {
            rayQueryInitializeEXT(ray,scene,gl_RayFlagsOpaqueEXT,mask,o,.001,d,70.);
            while (rayQueryProceedEXT(ray)) {}
            uint id = rayQueryGetIntersectionTypeEXT(ray,true) == gl_RayQueryCommittedIntersectionNoneEXT
                ? 0u : rayQueryGetIntersectionInstanceCustomIndexEXT(ray,true);
            if (i==0) ids[pixel.y*extent.x + pixel.x] = id;
            if (id==0) {
                color += weight*studio(d);
                break;
            }
            o += d*rayQueryGetIntersectionTEXT(ray,true);
            mat4x3 inverseModel = rayQueryGetIntersectionWorldToObjectEXT(ray,true);
            vec3 n = id==3 ? vec3(0,1,0) : normalize(inverseModel*vec4(o,1));
            vec3 base = id==2 ? vec3(1.,.48,.13) : id%2==1 ? vec3(.08,.51,.63) : vec3(.86,.2,.26);
            if (id==3) {
                vec2 tile = abs(fract(o.xz*.84)-.5);
                base = mix(vec3(.12,.19,.28),vec3(.32,.44,.55),smoothstep(.48,.496,max(tile.x,tile.y)));
            }
            o += .004*n;
            rayQueryInitializeEXT(ray,scene,gl_RayFlagsTerminateOnFirstHitEXT | gl_RayFlagsOpaqueEXT,mask,o,.001,light,40.);
            while (rayQueryProceedEXT(ray)) {}
            float visible = rayQueryGetIntersectionTypeEXT(ray,true)==gl_RayQueryCommittedIntersectionNoneEXT ? 1. : 0.;
            float fresnel = pow(1.-clamp(dot(n,-d),0.,1.),4.);
            float mirror = mix(gloss*(id==3 ? .34 : .79),1.,fresnel);
            if (i==depth) mirror=0.;
            vec3 diffuse = base*(vec3(.22,.27,.39)+visible*max(dot(light,n),0.)*vec3(1.,.9,.78));
            color += weight*((1.-mirror)*diffuse + visible*pow(max(dot(reflect(d,n),light),0.),160.));
            weight *= mirror*mix(vec3(1),base,.46);
            d = reflect(d,n);
        }
        imageStore(destination,pixel,vec4(sqrt(clamp(color,0.,1.)),1));
    }
"""
