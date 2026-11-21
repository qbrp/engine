#version 150

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in vec3 Offset;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform mat4 BillboardMat;
uniform vec3 CameraOffset;
uniform vec3 HiddenPos;

out vec4 vertexColor;
out vec2 texCoord0;

void main() {
    vec3 hiddenOffset = Position - HiddenPos;
    bool hidden = hiddenOffset.x == 0.0 && hiddenOffset.z == 0.0
        && (hiddenOffset.y == 0.0 || hiddenOffset.y == 1.0);
    if (hidden) {
        gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
    } else {
        vec3 anchor = Position + vec3(0.5, 0.07, 0.5) - CameraOffset;
        vec3 offset = (BillboardMat * vec4(Offset, 0.0)).xyz;
        gl_Position = ProjMat * ModelViewMat * vec4(anchor + offset, 1.0);
    }
    vertexColor = Color;
    texCoord0 = UV0;
}
