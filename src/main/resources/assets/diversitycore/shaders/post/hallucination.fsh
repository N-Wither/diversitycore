#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;
layout(std140) uniform DiversityHallucination {
    vec4 intensity; // x: fade, y: animated channel offset scale, z: hue in turns
};
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    // Keep the crosshair area clear and separate red/blue more towards the edges.
    vec2 radial = texCoord - 0.5;
    vec2 shift = radial * (0.006 + 0.030 * dot(radial, radial)) * intensity.y;
    vec2 border = 0.5 / vec2(textureSize(InSampler, 0));
    vec4 base = texture(InSampler, texCoord);
    vec3 split = vec3(
        texture(InSampler, clamp(texCoord + shift, border, 1.0 - border)).r,
        base.g,
        texture(InSampler, texCoord - shift).b
    );
    // Each channel follows the same smooth wave, a third of a turn apart.
    vec3 phase = fract(intensity.z + vec3(0.0, 2.0 / 3.0, 1.0 / 3.0));
    vec3 rainbow = smoothstep(1.0, 2.0, abs(phase * 6.0 - 3.0));
    vec3 tinted = mix(split * (0.90 + 0.10 * rainbow), rainbow, 0.16);
    fragColor = vec4(mix(split, tinted, intensity.x), base.a);
}
