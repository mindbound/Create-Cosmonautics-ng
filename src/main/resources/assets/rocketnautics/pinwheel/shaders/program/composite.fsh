#version 330

uniform sampler2D sComposite;

in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

void main() { fragColor = texture(sComposite, texCoord); }