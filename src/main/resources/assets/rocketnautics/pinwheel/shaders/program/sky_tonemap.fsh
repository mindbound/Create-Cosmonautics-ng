#version 450

// Writes the Modern sky, built in the RGBA16F sky_hdr buffer, to the 8-bit main target.
// Values up to SHOULDER pass unchanged, so the skybox, planet textures and anything else that was already in range look
// as before; above it each channel rolls off smoothly towards 1 instead of clipping. Clipping one channel while the
// others keep rising is what drew hard bright bands along atmosphere limbs and around stars. A little noise, under
// one 8-bit step, breaks up banding in the dark gradients (night sides, thin atmosphere edges).

uniform sampler2D sSky;

in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

const float SHOULDER = 0.8;

vec3 shoulder(vec3 c) {
    // Same value and slope as the identity at SHOULDER, then 1 - exp falloff: never reaches 1, never overshoots.
    vec3 over = max(c - SHOULDER, 0.0);
    vec3 rolled = SHOULDER + (1.0 - SHOULDER) * (1.0 - exp(-over / (1.0 - SHOULDER)));
    return mix(c, rolled, step(SHOULDER, c));
}

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

void main() {
    vec3 c = max(texture(sSky, texCoord).rgb, 0.0);
    c = shoulder(c);
    // Triangular noise in [-1, 1] / 255.
    float n = hash12(gl_FragCoord.xy) + hash12(gl_FragCoord.yx + 17.0) - 1.0;
    c += n / 255.0;
    fragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
