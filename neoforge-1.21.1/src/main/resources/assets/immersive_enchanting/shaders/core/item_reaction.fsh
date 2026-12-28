#version 150

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;

in vec4 vertexColor;
in vec2 texCoord0;

out vec4 fragColor;

void main() {
    vec4 tex = texture(Sampler0, texCoord0);
    if (tex.a < 0.1) {
        discard;
    }
    // Preserve item bevel/detail via luminance while keeping strong, strictly ordered lane/miss hue on both
    // very dark (netherite) and very bright (white book page) materials.
    float luma = dot(tex.rgb, vec3(0.299, 0.587, 0.114));
    vec3 shaded = vertexColor.rgb * mix(0.76, 1.16, luma);
    float alpha = clamp(vertexColor.a * tex.a, 0.0, 0.94);
    // Trace the alpha boundary by one texel. Interior detail remains visible during dense chords.
    vec2 dx = vec2(1.0 / float(textureSize(Sampler0, 0).x), 0.0);
    vec2 dy = vec2(0.0, 1.0 / float(textureSize(Sampler0, 0).y));
    float interior = min(min(texture(Sampler0, texCoord0 + dx).a, texture(Sampler0, texCoord0 - dx).a),
                         min(texture(Sampler0, texCoord0 + dy).a, texture(Sampler0, texCoord0 - dy).a));
    alpha *= mix(1.0, 0.08, interior);
    fragColor = vec4(shaded, alpha) * ColorModulator;
}
