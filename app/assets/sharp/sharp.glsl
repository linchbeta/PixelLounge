// Sharp fractional scaling. Draw directly to the viewport with GL_LINEAR.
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
  uniform vec2 OutputSize;

  void main() {
    vec2 src = uv * TextureSize;
    vec2 scale = OutputSize / InputSize;
    vec2 edge = floor(src + 0.5);
    // Distance to the closest source boundary in output pixels. On highp
    // hardware, restore exact output centres to avoid interpolation drift.
    #if !defined(GL_ES) || defined(GL_FRAGMENT_PRECISION_HIGH)
      vec2 centre = floor(src * scale) + 0.5;
      // Subtract in a shared integer lattice before dividing, so fractional
      // scaling also preserves boundaries that coincide with the output grid.
      vec2 distancePx = (centre * InputSize - edge * OutputSize) / InputSize;
    #else
      vec2 distancePx = (src - edge) * scale;
    #endif
    // Only a pixel straddling the boundary may receive both colours.
    vec2 pos = edge + clamp(distancePx, vec2(-0.5), vec2(0.5));
    pos = clamp(pos, vec2(0.5), InputSize - 0.5);
    FragColor = vec4(SAMPLE(Texture, pos / TextureSize).rgb, 1.0);
  }
#endif
