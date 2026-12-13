#version 150

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;

in vec2 texCoord0;
out vec4 fragColor;

void main() {
    vec4 source = texture(Sampler0, texCoord0);
    if (source.a <= 0.001) {
        discard;
    }

    // Luminance-weighted black-and-white image, like an old CCTV monitor.
    float luminance = dot(source.rgb, vec3(0.299, 0.587, 0.114));
    vec3 monochrome = vec3(luminance);
    fragColor = vec4(monochrome, source.a) * ColorModulator;
}
