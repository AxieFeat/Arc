package arc.demo

private const val HEADER = """
    #version 460
    #extension GL_EXT_ray_tracing : require
    struct Hit { vec4 data; float distance; };
"""

internal const val MISS = HEADER + """
    layout(location = 0) rayPayloadInEXT Hit hit;

    void main() {
        hit.data = vec4(0);
    }
"""

internal const val CLOSEST = HEADER + """
    layout(location = 0) rayPayloadInEXT Hit hit;

    void main() {
        vec3 p = gl_ObjectRayOriginEXT + gl_HitTEXT * gl_ObjectRayDirectionEXT;
        vec3 n = gl_InstanceCustomIndexEXT == 1 ? vec3(0,1,0) : normalize(transpose(mat3(gl_WorldToObjectEXT))*p);
        hit.distance = gl_HitTEXT;
        hit.data = vec4(n, float(gl_InstanceCustomIndexEXT & 15));
    }
"""

internal const val GENERATION = HEADER + """
    layout(binding = 0) uniform accelerationStructureEXT scene;
    layout(binding = 1, rgba8) uniform writeonly image2D destination;
    layout(binding = 2, std430) buffer History { vec4 accumulation[]; };
    layout(location = 0) rayPayloadEXT Hit hit;
    layout(push_constant) uniform Parameters {
        uint seed;
        uint previous;
        uint samples;
        uint bounces;
        float lightX;
        float radius;
        float shift;
        float aspect;
        vec4 eye;
        vec4 front;
        vec4 right;
        vec4 vertical;
    };

    float random(inout uint state) {
        state = state * 747796405u + 2891336453u;
        uint word = ((state >> ((state >> 28u) + 4u)) ^ state) * 277803737u;
        return float(((word >> 22u) ^ word) & 0x00ffffff) / 16777216.0;
    }

    vec3 studio(vec3 d) {
        vec3 c = mix(vec3(.58,.65,.82),vec3(.13,.25,.46),smoothstep(-.04,.22,d.y));
        if (d.y>.35 && d.z>.0 && abs(d.x+.3)<.24) c += 4.;
        return c;
    }

    vec3 path(vec3 o, vec3 d, inout uint state) {
        vec3 sum = vec3(0), weight = vec3(1);
        for (uint bounce=0; bounce<bounces; ++bounce) {
            traceRayEXT(scene,gl_RayFlagsOpaqueEXT,255,0,0,0,o,.001,d,100.,0);
            int id = int(hit.data.w);
            if (id==0) {
                sum += weight*studio(d);
                break;
            }
            if (id==1 && hit.distance>16.) {
                sum += weight*studio(d);
                break;
            }
            if (id==6) {
                sum += weight*vec3(.075,3.8,4.7);
                break;
            }
            vec3 n = hit.data.xyz;
            o += d*hit.distance + n*.004;
            vec3 albedo = id==1 ? vec3(.23,.36,.53) : id==2 ? vec3(.87,.86,.75) :
                id==3 ? vec3(.95,.18,.036) : id==4 ? vec3(.09,.12,.19) : vec3(.025,.046,.09);
            float a = random(state)*6.2831853;
            float r = sqrt(random(state));
            vec3 light = vec3(lightX,6.,3.) + vec3(cos(a),0,sin(a))*radius*r;
            vec3 delta = light-o;
            float dist = length(delta);
            vec3 l = delta/dist;
            traceRayEXT(scene,gl_RayFlagsTerminateOnFirstHitEXT,255,0,0,0,o,.001,l,dist-.002,0);
            if (hit.data.w==0.) {
                float spec = pow(max(dot(reflect(d,n),l),0.),64.);
                vec3 brdf = albedo*max(dot(l,n),0.) + (id==5 ? 2. : .14)*spec;
                sum += weight*brdf*vec3(34,28,21)/(dist*dist);
            }
            if (id==5) {
                d = reflect(d,n);
                weight *= vec3(.11,.2,.29) + .55*pow(1.-abs(dot(n,d)),3.);
            } else {
                a = random(state)*6.2831853;
                r = sqrt(random(state));
                vec3 x = normalize(cross(n,abs(n.y)>.9 ? vec3(1,0,0) : vec3(0,1,0)));
                d = (x*cos(a) + cross(n,x)*sin(a))*r + n*sqrt(1.-r*r);
                weight *= albedo;
            }
        }
        return sum;
    }

    void main() {
        ivec2 pixel = ivec2(gl_LaunchIDEXT.xy);
        uint index = gl_LaunchIDEXT.y * gl_LaunchSizeEXT.x + gl_LaunchIDEXT.x;
        vec3 sum = previous == 0 ? vec3(0) : accumulation[index].rgb;
        for (uint i=0; i<samples; ++i) {
            uint state = seed ^ (index*1664525u + (previous+i)*1013904223u);
            float x = random(state);
            vec2 uv = (vec2(pixel)+vec2(x,random(state)))/vec2(gl_LaunchSizeEXT.xy)*2.-1.;
            vec3 d = normalize(front.xyz*3.4+right.xyz*(uv.x-shift)*aspect+vertical.xyz*uv.y);
            sum += path(eye.xyz,d,state);
        }
        float weight = float(previous+samples);
        accumulation[index] = vec4(sum,weight);
        vec3 color = sum/weight;
        imageStore(destination,pixel,vec4(sqrt(color/(1.+color)),1.));
    }
"""
