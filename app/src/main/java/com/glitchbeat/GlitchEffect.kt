package com.glitchbeat

import android.content.Context
import android.opengl.GLES20
import androidx.media3.common.util.Size
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Фильтр клипа: экспозиция / контраст / насыщенность / тон (+ тёплый-холодный, вибранс). */
data class Grade(val exp: Float = 0f, val con: Float = 1f, val sat: Float = 1f,
                 val r: Float = 1f, val g: Float = 1f, val b: Float = 1f,
                 val hi: Float = 0f, val sh: Float = 0f, val temp: Float = 0f, val vib: Float = 0f) {
    companion object {
        /** Наши фильтры (аналог «Filter» в Quik, но свои, без чужих LUT). */
        val presets = mapOf(
            "Нейтрал" to Grade(),
            "Кровь" to Grade(-0.05f, 1.35f, 0.85f, 1.25f, 0.8f, 0.8f),
            "Багровый нуар" to Grade(-0.05f, 1.4f, 0.35f, 1.2f, 0.85f, 0.85f),
            "Холодное кино" to Grade(-0.03f, 1.15f, 0.8f, 0.85f, 0.98f, 1.15f),
            "Тёмное фэнтези" to Grade(-0.08f, 1.3f, 0.7f, 1.2f, 0.85f, 0.85f),
            "Неон" to Grade(0f, 1.2f, 1.6f, 1.0f, 0.9f, 1.2f),
            "VHS" to Grade(0.02f, 0.9f, 0.85f, 1.05f, 1f, 0.95f),
            "Бирюза и оранж" to Grade(0f, 1.15f, 1.1f, 1.08f, 1f, 0.92f, temp = 0.25f, vib = 0.2f),
            "Выбеленный" to Grade(0f, 1.3f, 0.5f),
            "Сепия" to Grade(0f, 1.05f, 0.35f, 1.15f, 1f, 0.78f),
            "Ч/Б" to Grade(0f, 1.2f, 0f),
            "Нуар" to Grade(-0.04f, 1.5f, 0f),
            "Выцветший" to Grade(0.05f, 0.8f, 0.75f),
            "Закат" to Grade(0.02f, 1.1f, 1.2f, 1.12f, 0.98f, 0.85f, temp = 0.3f),
            "Лёд" to Grade(0f, 1.1f, 0.8f, 0.9f, 1f, 1.15f, temp = -0.4f),
            "Токсик" to Grade(0f, 1.2f, 1.4f, 0.9f, 1.15f, 0.8f))
    }
}

/** Ручная коррекция клипа («Adjust»): накладывается поверх фильтра. */
data class Adjust(val exp: Float = 0f, val con: Float = 1f, val hi: Float = 0f, val sh: Float = 0f,
                  val temp: Float = 0f, val vib: Float = 0f) {
    companion object {
        /** Кнопка «Авто»: мягкое улучшение. */
        val auto = Adjust(0.02f, 1.1f, -0.25f, 0.25f, 0f, 0.3f)
    }
}

/** Итоговый цвет клипа = фильтр + коррекция. */
fun Clip.effective(): Grade = grade.copy(
    exp = grade.exp + adj.exp, con = grade.con * adj.con,
    temp = grade.temp + adj.temp, vib = grade.vib + adj.vib, hi = adj.hi, sh = adj.sh)

/**
 * Живые параметры для предпросмотра: плеер обновляет их на UI-потоке,
 * шейдер читает на GL-потоке. При экспорте не используется (live = null).
 */
class Live {
    @Volatile var clip: Clip? = null
    @Volatile var t: Float = 0f        // секунды от начала текущего клипа
    @Volatile var fxScale: Float = 1f  // общая сила эффектов (вкладка «Тема → Графика»)
}

/**
 * Один шейдер делает всё: кадрирование (заполнить / вписать, зум, сдвиг, поворот, отражение),
 * эффекты (глитч, панч, вспышка, инверсия, VHS) и цвет. Размер выхода = формат монтажа.
 */
class GlitchEffect(private val clip: Clip, private val outW: Int, private val outH: Int,
                   private val live: Live? = null, private val fxScale: Float = 1f) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram = Prog(clip, outW, outH, live, fxScale)

    private class Prog(val clip0: Clip, val outW: Int, val outH: Int, val live: Live?, val scale0: Float) : BaseGlShaderProgram(false, 1) {
        private val gl = GlProgram(VS, FS).also {
            it.setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE)
        }
        private var inW = 1
        private var inH = 1
        private val tintValues = FloatArray(3)
        private val panValues = FloatArray(2)
        private val flipValues = FloatArray(2)

        override fun configure(w: Int, h: Int): Size { inW = w; inH = h; return Size(outW, outH) }

        override fun drawFrame(tex: Int, pts: Long) {
            try {
                val c = live?.clip ?: clip0
                val fx = c.fx
                val g = c.effective()
                val t = live?.t ?: (pts / 1e6f)
                val sc = live?.fxScale ?: scale0
                val beat = max(fx.beatSec, 0.05f)
                val str = fx.strength * sc
                // hit on the cut + pulse on every beat inside the clip
                val k = str * max(exp(-7f * t), 0.6f * exp(-6f * ((t / beat) % 1f)))
                val duration = (c.lenMs / 1000f).coerceAtLeast(0.001f)
                val progress = (t / duration).coerceIn(0f, 1f)
                val eased = (0.5f - 0.5f * cos(PI.toFloat() * progress)).coerceIn(0f, 1f)
                val strength = c.motionStrength.coerceIn(0f, 0.4f)
                var animatedZoom = c.zoom.coerceAtLeast(1f)
                var animatedPanX = c.panX
                var animatedPanY = c.panY
                when (c.motion) {
                    MotionPreset.NONE -> Unit
                    MotionPreset.PUSH_IN -> animatedZoom *= 1f + strength * eased
                    MotionPreset.PULL_OUT -> animatedZoom *= 1f + strength * (1f - eased)
                    MotionPreset.PAN_LEFT -> { animatedZoom *= 1f + strength * 0.7f; animatedPanX += (eased - 0.5f) * 2f * strength }
                    MotionPreset.PAN_RIGHT -> { animatedZoom *= 1f + strength * 0.7f; animatedPanX -= (eased - 0.5f) * 2f * strength }
                    MotionPreset.PAN_UP -> { animatedZoom *= 1f + strength * 0.7f; animatedPanY += (eased - 0.5f) * 2f * strength }
                    MotionPreset.PAN_DOWN -> { animatedZoom *= 1f + strength * 0.7f; animatedPanY -= (eased - 0.5f) * 2f * strength }
                    MotionPreset.FLOAT -> {
                        animatedZoom *= 1f + strength * 0.45f
                        animatedPanX += sin(progress * 2f * PI.toFloat()) * strength * 0.35f
                        animatedPanY += cos(progress * 2f * PI.toFloat()) * strength * 0.25f
                    }
                    MotionPreset.BEAT_PULSE -> {
                        val pulse = 0.5f + 0.5f * cos(2f * PI.toFloat() * t / beat)
                        animatedZoom *= 1f + strength * pulse * 0.75f
                    }
                    MotionPreset.HANDHELD -> {
                        animatedZoom *= 1f + strength * 0.45f
                        animatedPanX += sin(t * 5.7f) * strength * 0.12f
                        animatedPanY += sin(t * 7.9f + 1.3f) * strength * 0.12f
                    }
                }
                val fadeIn = if (c.fadeInMs > 0L) (t * 1000f / c.fadeInMs).coerceIn(0f, 1f) else 1f
                val fadeOut = if (c.fadeOutMs > 0L) ((duration - t) * 1000f / c.fadeOutMs).coerceIn(0f, 1f) else 1f
                val fade = min(fadeIn, fadeOut).coerceIn(0f, 1f)
                val rot = ((c.rot % 4) + 4) % 4
                val ai = if (rot % 2 == 0) inW.toFloat() / inH else inH.toFloat() / inW
                gl.use(); gl.setSamplerTexIdUniform("uTexSampler", tex, 0)
                fun u(n: String, v: Float) = gl.setFloatUniform(n, v)
                u("uT", t)
                u("uGl", if (fx.type == FxType.GLITCH) k else 0f)
                u("uPu", if (fx.type == FxType.PUNCH) k else 0f)
                u("uFl", if (fx.type == FxType.FLASH) 0.8f * k else 0f)
                u("uInv", if (fx.type == FxType.INVERT && k > 0.4f) 1f else 0f)
                u("uVhs", if (fx.type == FxType.VHS) str.coerceAtMost(1f) else 0f)
                u("uExp", g.exp); u("uCon", g.con); u("uSat", g.sat)
                u("uHi", g.hi); u("uSh", g.sh); u("uTemp", g.temp); u("uVib", g.vib)
                tintValues[0] = g.r; tintValues[1] = g.g; tintValues[2] = g.b
                gl.setFloatsUniform("uTint", tintValues)
                u("uAo", outW.toFloat() / outH); u("uAi", ai)
                u("uZoom", animatedZoom); u("uFit", if (c.fit) 1f else 0f); u("uRot", rot.toFloat())
                u("uFade", fade)
                panValues[0] = animatedPanX; panValues[1] = animatedPanY
                flipValues[0] = if (c.flipH) 1f else 0f
                flipValues[1] = if (c.flipV) 1f else 0f
                gl.setFloatsUniform("uPan", panValues)
                gl.setFloatsUniform("uFlip", flipValues)
                gl.bindAttributesAndUniforms()
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            } catch (e: GlUtil.GlException) { throw VideoFrameProcessingException(e) }
        }

        override fun release() { super.release(); try { gl.delete() } catch (e: GlUtil.GlException) { throw VideoFrameProcessingException(e) } }
    }

    companion object {
        const val VS = """
attribute vec4 aFramePosition;
varying vec2 vT;
void main(){ gl_Position = aFramePosition; vT = aFramePosition.xy * 0.5 + 0.5; }"""
        const val FS = """
precision highp float;
uniform sampler2D uTexSampler;
uniform float uT, uGl, uPu, uFl, uInv, uVhs, uExp, uCon, uSat, uHi, uSh, uTemp, uVib;
uniform float uAo, uAi, uZoom, uFit, uRot, uFade;
uniform vec2 uPan, uFlip;
uniform vec3 uTint;
varying vec2 vT;
float h(vec2 p){ return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }

// q: координаты выхода -0.5..0.5 -> координаты исходной текстуры
vec2 frame(vec2 q){
  float x = q.x * uAo;
  float y = q.y;
  float k = mix(max(1.0, uAo / uAi), min(1.0, uAo / uAi), uFit) * uZoom;   // высота кадра в единицах выхода
  float ex = max(0.0, uAi * k - uAo) * 0.5;
  float ey = max(0.0, k - 1.0) * 0.5;
  x -= clamp(uPan.x * ex, -ex, ex);
  y -= clamp(uPan.y * ey, -ey, ey);
  vec2 p = vec2(x / (uAi * k), y / k) + 0.5;
  if (uFlip.x > 0.5) p.x = 1.0 - p.x;
  if (uFlip.y > 0.5) p.y = 1.0 - p.y;
  vec2 a = p - 0.5;
  if (uRot > 2.5) a = vec2(a.y, -a.x);
  else if (uRot > 1.5) a = -a;
  else if (uRot > 0.5) a = vec2(-a.y, a.x);
  return a + 0.5;
}

void main(){
  vec2 q = (vT - 0.5) / (1.0 + 0.18 * uPu);                      // zoom punch
  if (uGl > 0.001) {
    float row = floor((q.y + 0.5) * 24.0);
    float blk = step(0.65, h(vec2(row, floor(uT * 18.0)))) * uGl;
    q.x += (h(vec2(row, floor(uT * 30.0))) - 0.5) * 0.12 * blk;
  }
  if (uVhs > 0.001) q.x += uVhs * 0.004 * sin(q.y * 60.0 + uT * 8.0);
  vec2 uv = frame(q);
  float shift = 0.025 * uGl + 0.004 * uVhs;
  vec3 c = texture2D(uTexSampler, uv).rgb;
  if (shift > 0.0001) {
    c.r = texture2D(uTexSampler, uv + vec2(shift, 0.0)).r;
    c.b = texture2D(uTexSampler, uv - vec2(shift, 0.0)).b;
  }
  if (uVhs > 0.001) {
    c += (h(vT * 400.0 + uT) - 0.5) * 0.18 * uVhs;
    c *= 1.0 - uVhs * 0.15 * step(0.5, fract(vT.y * 240.0));
  }
  c = mix(c, 1.0 - c, uInv);
  c += uFl;
  c = ((c - 0.5) * uCon + 0.5 + uExp) * uTint;
  c.r *= 1.0 + 0.2 * uTemp; c.b *= 1.0 - 0.2 * uTemp;
  float l = dot(c, vec3(0.299, 0.587, 0.114));
  c += uSh * 0.25 * (1.0 - smoothstep(0.0, 0.5, l)) + uHi * 0.25 * smoothstep(0.5, 1.0, l);
  l = dot(c, vec3(0.299, 0.587, 0.114));
  float mx = max(c.r, max(c.g, c.b)); float mn = min(c.r, min(c.g, c.b));
  c = mix(vec3(l), c, uSat * (1.0 + uVib * (1.0 - (mx - mn))));
  c *= 1.0 - 0.9 * dot(vT - 0.5, vT - 0.5);                        // vignette
  if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) c = vec3(0.0);   // поля при «Вписать»
  c *= uFade;                                                                  // плавный вход / выход клипа
  gl_FragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}"""
    }
}
