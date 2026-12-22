package arc.demo

internal const val SKY = """
    #version 410
    uniform vec3 zenith;
    uniform vec3 mist;
    uniform float stars;
    in vec2 uv;
    out vec4 result;

    void main() {
        vec2 p = uv - vec2(.62,.44);
        vec3 c = mix(mist,zenith,smoothstep(.03,1.15,uv.y + .58*length(p)));
        c += .045*exp(-9.0*dot(p,p));
        c *= 1.0 - .52*dot(p,p);
        vec2 tile = uv * vec2(108.0,68.0);
        vec3 h = fract(floor(tile).xyx * vec3(.1031,.11369,.13787));
        h += dot(h,h.yzx + 19.19);
        vec3 r = fract((h.xxy + h.yzz)*h.zyx);
        float d = length(fract(tile) - .2 - .6*r.xy);
        c += stars * pow(r.z,12.0) * (.8*exp(-230.0*d*d) + .18*exp(-42.0*d*d));
        result = vec4(c,1);
    }
"""

internal fun stageVertex(instanced: Boolean): String {
    val model = if (instanced) {
        (0..3).joinToString("\n") { "layout(location = ${5 + it}) in vec4 column$it;" }
    } else {
        "uniform mat4 model;"
    }
    val local = if (instanced) "mat4 model = mat4(column0,column1,column2,column3);" else ""

    return """
        #version 410
        layout(location = 0) in vec3 position;
        layout(location = 1) in vec2 finish;
        layout(location = 2) in vec4 tint;
        layout(location = 3) in vec3 normal;
        $model
        uniform mat4 camera;
        out vec3 world;
        out vec3 axis;
        out vec3 pigment;
        out vec2 surface;
        out vec3 localPoint;

        void main() {
            $local
            world = (model * vec4(position,1)).xyz;
            axis = transpose(inverse(mat3(model))) * normal;
            pigment = tint.rgb;
            surface = finish;
            localPoint = position;
            gl_Position = camera * vec4(world,1);
        }
    """
}

private const val DISPLAY = """
    if (surface.y < 0.0) {
        vec2 uv = vec2(atan(localPoint.z, localPoint.x)/6.2831853+.5, acos(clamp(normalize(localPoint).y,-1.,1.))/3.141592);
        float cell = texture(cells,uv).r;
        vec2 edge = abs(fract(uv*vec2(textureSize(cells,0))) - .5);
        float fill = 1.0-smoothstep(.4,.51,max(edge.x,edge.y));
        color = mix(vec3(.015,.07,.14), vec3(.045,.31,.4),fill) + vec3(.12,.88,.72)*cell*fill + rim*.38;
    }
"""

internal fun stageFragment(count: Int, mapped: Boolean): String {
    val inputs = (0 until count).joinToString("\n") { "uniform sampler2D depth$it;\nuniform mat4 light$it;" }
    val test = (0 until count).joinToString("\n") { "if (lit < 0.0) lit = shadow(depth$it,light$it*probe);" }

    return """
        #version 410
        $inputs
        ${if (mapped) "uniform sampler2D cells;" else ""}
        uniform vec3 eye;
        uniform vec3 sun;
        uniform vec3 mist;
        uniform vec3 lamp;
        uniform float power;
        uniform float softness;
        in vec3 world;
        in vec3 axis;
        in vec3 pigment;
        in vec2 surface;
        in vec3 localPoint;
        out vec4 result;

        float shadow(sampler2D map, vec4 clip) {
            vec3 p = .5 + .5 * clip.xyz;
            if (max(abs(p.x-.5),abs(p.y-.5)) > .495) return -1.0;
            vec2 stepSize = softness / vec2(textureSize(map,0));
            float sum = 0.0;
            for (int j=-1;j<=1;++j) {
                for (int i=-1;i<=1;++i) {
                    sum += step(p.z-.0005,texture(map,p.xy+vec2(i,j)*stepSize).r);
                }
            }
            return sum / 9.0;
        }

        void main() {
            vec3 n = normalize(axis);
            vec3 v = normalize(eye-world);
            float spec = surface.x;
            float facing = max(dot(n,sun),0.);
            vec4 probe = vec4(world + n*(.012 + .014*softness),1);
            float lit = -1.;
            $test
            if (lit < 0.) lit = 1.;
            vec3 sky = mix(vec3(.27,.26,.38),vec3(.62,.73,.92),n.y*.5+.5);
            vec3 bounce = vec3(.25,.13,.09)*max(-n.y,0.);
            vec3 light = vec3(1.,.89,.73)*lit*facing;
            vec3 l = lamp - world;
            vec3 bulb = vec3(1.,.54,.21)*power/(.45+dot(l,l));
            float rim = pow(1.-clamp(dot(n,v),0.,1.),3.);
            vec3 color = pigment*(sky + bounce + .78*light + max(dot(n,normalize(l)),0.)*bulb);
            float shine = pow(max(dot(n,normalize(sun+v)),0.),12.+spec*145.);
            color += lit*shine*spec*1.25*vec3(1.,.9,.7);
            color += spec*bulb*pow(max(dot(n,normalize(normalize(l)+v)),0.),48.);
            vec3 reflection = reflect(-v,n);
            color += spec*pigment*(.4*smoothstep(-.2,.3,reflection.y) - .22);
            color += (.09+.54*spec)*rim*vec3(.66,.84,1.);
            color = mix(color,pigment*(1.+.45*surface.y),clamp(surface.y,0.,1.));
            ${if (mapped) DISPLAY else ""}
            result = vec4(mix(color,mist,smoothstep(12.,44.,length(world-eye))*.8),1);
        }
    """
}
