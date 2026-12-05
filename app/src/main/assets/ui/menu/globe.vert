attribute vec3 a_position;
attribute vec2 a_texCoord0;
uniform mat4 u_projTrans;
uniform vec3 u_globe;
uniform float u_turns;
varying mediump vec2 v_uv;
varying lowp vec4 v_ocean;
varying lowp vec3 v_landDelta;
varying lowp vec3 v_lines;

void main() {
    gl_Position = u_projTrans * vec4(u_globe.xy + a_position.xy * u_globe.z, 0.0, 1.0);
    v_uv = a_texCoord0 + vec2(u_turns, 0.0);
    float r = length(a_position.xy);
    float sunward = smoothstep(-0.8, 1.0, dot(a_position.xy / max(r, .001), vec2(.88, .47)));
    vec3 halo = mix(vec3(.060, .19, .31), vec3(.31, .68, .92), sunward);
    float edge = max(0.0, r - 1.0);
    float haloAlpha = (.48 * exp(-edge * 230.0) + .19 * exp(-edge * 44.0))
            * (.23 + .77 * sunward) * (1.0 - smoothstep(1.06, 1.105, r));
    if (a_position.z < -1.0) {
        v_ocean = vec4(halo, haloAlpha);
        v_landDelta = vec3(0.0);
        v_lines = vec3(0.0);
        return;
    }

    float light = smoothstep(-.55, .90, dot(a_position, vec3(.70, .52, .43)));
    vec3 sea = mix(vec3(.007, .041, .076), vec3(.027, .090, .148), light);
    vec3 land = mix(vec3(.010, .050, .092), vec3(.032, .105, .164), light);
    v_landDelta = land - sea;
    vec3 rim = halo * (.15 + .52 * sunward) * smoothstep(.974, .999, r);
    v_ocean = vec4(sea + rim, mix(1.0, haloAlpha, smoothstep(.997, 1.0, r)));
    v_lines = mix(vec3(.25, .48, .65), vec3(.64, .84, .98), light)
            * smoothstep(.025, .32, a_position.z);
}
