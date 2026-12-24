// Scale2x for opaque RGB emulator frames. Render at exactly 2x, then use nearest.
#ifdef GL_ES
  #ifdef GL_FRAGMENT_PRECISION_HIGH
    precision highp float;
  #else
    precision mediump float;
  #endif
#endif

#if defined(VERTEX)
  #if __VERSION__ >= 130
    in vec4 VertexCoord;
    in vec2 TexCoord;
    out vec2 uv;
  #else
    attribute vec4 VertexCoord;
    attribute vec2 TexCoord;
    varying vec2 uv;
  #endif
  uniform mat4 MVPMatrix;

  void main() {
    gl_Position = MVPMatrix * VertexCoord;
    uv = TexCoord;
  }

#elif defined(FRAGMENT)
  #if __VERSION__ >= 130
    in vec2 uv;
    out vec4 FragColor;
    #define SAMPLE texture
  #else
    varying vec2 uv;
    #define FragColor gl_FragColor
    #define SAMPLE texture2D
  #endif

  uniform sampler2D Texture;
  uniform vec2 TextureSize;
  uniform vec2 InputSize;

  // Half a code value separates even adjacent RGB888 values. Ignore XRGB padding.
  bool sameRGB(vec3 a, vec3 b) {
    return all(lessThan(abs(a - b), vec3(0.5 / 255.0)));
  }

  void main() {
    vec2 pos = uv * TextureSize;
    vec2 dir = 2.0 * step(vec2(0.5), fract(pos)) - 1.0;
    vec2 p = floor(pos) + 0.5;
    vec2 invSize = 1.0 / TextureSize;

    // Clamp at the visible frame, which may be smaller than the GL texture.
    vec2 nearUV = clamp(p + dir, vec2(0.5), InputSize - 0.5) * invSize;
    vec2 farUV  = clamp(p - dir, vec2(0.5), InputSize - 0.5) * invSize;
    vec2 midUV  = p * invSize;
    vec3 center = SAMPLE(Texture, midUV).rgb;
    vec3 xNear  = SAMPLE(Texture, vec2(nearUV.x, midUV.y)).rgb;
    vec3 yNear  = SAMPLE(Texture, vec2(midUV.x, nearUV.y)).rgb;
    vec3 xFar   = SAMPLE(Texture, vec2(farUV.x, midUV.y)).rgb;
    vec3 yFar   = SAMPLE(Texture, vec2(midUV.x, farUV.y)).rgb;

    // Each output quadrant uses the same Scale2x rule, reflected by dir.
    bool corner = sameRGB(xNear, yNear) &&
                  !sameRGB(xNear, xFar) && !sameRGB(yNear, yFar);
    FragColor = vec4(corner ? xNear : center, 1.0);
  }
#endif
