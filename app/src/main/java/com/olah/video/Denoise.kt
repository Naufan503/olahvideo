package com.olah.video
import android.content.Context
import android.opengl.GLES20
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect

private const val VS = """attribute vec4 aPosition; varying vec2 v;
void main(){ gl_Position = aPosition; v = aPosition.xy*0.5+0.5; }"""

private const val FS = """precision highp float; varying vec2 v; uniform sampler2D uTex;
uniform vec2 px; uniform float uL, uC, uDetail, uDark;
float Y(vec3 c){ return dot(c, vec3(.299,.587,.114)); }
void main(){
  vec3 c = texture2D(uTex, v).rgb; float y = Y(c);
  float ls = 0.0, lw = 0.0, cw = 0.0; vec3 cs = vec3(0.0);
  float th = mix(0.12, 0.025, uDetail);
  for(int i=-2;i<=2;i++) for(int j=-2;j<=2;j++){
    vec3 a = texture2D(uTex, v + vec2(i,j)*px).rgb; float ay = Y(a); float d = (ay-y)/th;
    float w = exp(-d*d); ls += ay*w; lw += w;
    vec3 b = texture2D(uTex, v + vec2(i,j)*px*2.5).rgb; float e = (Y(b)-y)/0.15;
    float q = exp(-e*e); cs += (b - Y(b))*q; cw += q;
  }
  float k = mix(1.0, 1.0 - smoothstep(0.2, 0.7, y), uDark);
  float ny = mix(y, ls/lw, uL*k);
  vec3 ch = mix(c - y, cs/max(cw, 0.001), uC*k);
  gl_FragColor = vec4(ny + ch, 1.0);
}"""

class Denoise(private val l: Float, private val c: Float, private val detail: Float, private val dark: Float) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean) = object : BaseGlShaderProgram(useHdr, 1) {
        val p = GlProgram(VS, FS).apply {
            setBufferAttribute("aPosition", GlUtil.getNormalizedCoordinateBounds(), GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE)
        }
        var size = Size(1, 1)
        override fun configure(inputWidth: Int, inputHeight: Int) = Size(inputWidth, inputHeight).also { size = it }
        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
            p.use()
            p.setSamplerTexIdUniform("uTex", inputTexId, 0)
            p.setFloatsUniform("px", floatArrayOf(1f / size.width, 1f / size.height))
            p.setFloatUniform("uL", l); p.setFloatUniform("uC", c)
            p.setFloatUniform("uDetail", detail); p.setFloatUniform("uDark", dark)
            p.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        }
        override fun release() { super.release(); p.delete() }
    }
}
