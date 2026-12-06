#version 330

in vec4 vertexColor;
in vec2 texCoord;
in vec3 objPos; // the mesh position: unit sphere or cube, in the planet's own axes

out vec4 fragColor;

uniform sampler2D Sampler0; // Albedo
uniform sampler2D Sampler1; // Normal Map (Object Space)
uniform vec3 LightDir;
// Where the surface normal comes from: 0 the normal map (the baked sets), 1 a sphere's shape, 2 a cube's faces.
// Textures without a normal map (a biome map, a custom planet's image) use the mesh's own shape.
uniform int NormalSource;

vec3 surfaceNormal(vec4 normSample) {
    if (NormalSource == 1) return normalize(objPos);
    if (NormalSource == 2) {
        vec3 a = abs(objPos);
        if (a.x >= a.y && a.x >= a.z) return vec3(sign(objPos.x), 0.0, 0.0);
        if (a.y >= a.z) return vec3(0.0, sign(objPos.y), 0.0);
        return vec3(0.0, 0.0, sign(objPos.z));
    }
    return normalize(normSample.rgb * 2.0 - 1.0);
}

void main() {
    vec4 albedo = texture(Sampler0, texCoord);
    vec4 normSample = texture(Sampler1, texCoord);

    vec3 mapNormal = surfaceNormal(normSample);

    vec3 light = normalize(LightDir);
    float normalDiffuse = dot(mapNormal, light);

    float shade = 0.3;

    if (normalDiffuse > 0.4) {
        shade = 1.0;
    } else if (normalDiffuse > -0.1) {
        shade = 0.62;
    }

    fragColor = vec4(
            albedo.rgb * shade,
            albedo.a * vertexColor.a
    );
}