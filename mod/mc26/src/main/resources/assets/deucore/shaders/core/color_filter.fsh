#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;

layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;

layout(location = 0) out vec4 fragColor;

// vertexColor: r = Helligkeit, g = Kontrast, b = Saettigung, a = Farbton, jeweils 0.5 = unveraendert
void main() {
    vec3 c = texture(Sampler0, texCoord0).rgb;

    // Farbton: Drehung um die Grauachse
    float hue = (vertexColor.a * 2.0 - 1.0) * 3.14159265;
    float cs = cos(hue);
    float sn = sin(hue);
    vec3 k = vec3(0.57735027);
    c = c * cs + cross(k, c) * sn + k * dot(k, c) * (1.0 - cs);

    // Saettigung: zwischen Grau und der Farbe
    float luma = dot(c, vec3(0.2126, 0.7152, 0.0722));
    c = mix(vec3(luma), c, vertexColor.b * 2.0);

    // Kontrast um das mittlere Grau, Helligkeit als Verschiebung
    c = (c - 0.5) * (vertexColor.g * 2.0) + 0.5;
    c += (vertexColor.r * 2.0 - 1.0) * 0.5;

    fragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
