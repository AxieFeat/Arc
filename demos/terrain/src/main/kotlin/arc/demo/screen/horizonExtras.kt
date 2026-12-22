package arc.demo.screen

internal const val HORIZON = """
    #version 410
    uniform mat4 view;
    uniform mat4 projection;
    uniform float daylight;
    in vec2 uv;
    out vec4 result;

    void main() {
        vec2 focal = vec2(projection[0][0], projection[1][1]);
        vec3 ray = normalize(transpose(mat3(view))*vec3((uv*2.-1.)/focal,-1.));
        vec3 sky = mix(vec3(1.,.75,.52),vec3(.16,.43,.75),smoothstep(.0,.48,ray.y));
        vec3 sun = normalize(vec3(.47,.092,-1.));
        float angle = length(ray-sun);
        sky += vec3(1.,.6,.24)*exp(-9.*angle) + vec3(.6)*(1.-smoothstep(.049,.052,angle));
        float a = atan(ray.x,-ray.z);
        for (int i=0;i<3;i++) {
            float t = float(i);
            float mountain = .044*sin(7.*a+t*4.)+.022*cos(14.*a+t)+.008*sin(49.*a+t*4.);
            float h = mountain+.058-t*.055;
            vec3 ridge = mix(vec3(.81,.59,.56),vec3(.38,.48,.62),t*.5);
            sky = mix(sky,ridge,1.-smoothstep(h,h+.003,ray.y));
        }
        sky = mix(sky,vec3(.66,.65,.69),1.-smoothstep(-.23,-.025,ray.y));
        result = vec4(mix(vec3(.016,.03,.095),sky,daylight),1.);
    }
"""
