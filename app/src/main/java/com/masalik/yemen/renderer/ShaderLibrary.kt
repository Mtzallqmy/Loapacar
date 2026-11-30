package com.masalik.yemen.renderer

import android.opengl.GLES30
import android.util.Log

class ShaderLibrary {

    val worldProgram: Int
    val skyProgram: Int
    val mirrorProgram: Int
    val vignetteProgram: Int
    val uVignetteStrength: Int
    val uVignetteAspect: Int

    // World shader uniform locations
    val uMvpMatrix: Int
    val uModelMatrix: Int
    val uInstanced: Int
    val uViewProjection: Int
    val uBaseColor: Int
    val uEmissive: Int
    val uSunDir: Int
    val uSunColor: Int
    val uSunIntensity: Int
    val uAmbientIntensity: Int
    val uFogColor: Int
    val uFogDensity: Int
    val uCameraPos: Int
    val uNightFactor: Int
    val uTexture: Int
    val uUseTexture: Int
    val uUvScale: Int
    val uMetallic: Int
    val uRoughness: Int
    val uWetness: Int
    val uPuddleStrength: Int
    val uUnlit: Int
    val uWaterTime: Int
    val uHeadlightPos: Int
    val uHeadlightDir: Int
    val uHeadlightStrength: Int
    val uStreetLamps: Int
    val uStreetLampCount: Int

    // Sky shader uniform locations
    val uSkyTopColor: Int
    val uSkyHorizonColor: Int
    val uSkySunDir: Int
    val uSkyNightFactor: Int
    val uSkyView: Int
    val uSkyLens: Int
    val uSkyRelief: Int
    val uSkyTime: Int

    // Rear-view mirror FBO blit uniform locations
    val uMirrorTex: Int
    val uMirrorRect: Int

    init {
        worldProgram = buildProgram(WORLD_VERT, WORLD_FRAG)
        skyProgram = buildProgram(SKY_VERT, SKY_FRAG)
        mirrorProgram = buildProgram(MIRROR_VERT, MIRROR_FRAG)
        vignetteProgram = buildProgram(VIGNETTE_VERT, VIGNETTE_FRAG)
        uVignetteStrength = GLES30.glGetUniformLocation(vignetteProgram, "uStrength")
        uVignetteAspect = GLES30.glGetUniformLocation(vignetteProgram, "uAspect")

        uMvpMatrix = GLES30.glGetUniformLocation(worldProgram, "uMvpMatrix")
        uModelMatrix = GLES30.glGetUniformLocation(worldProgram, "uModelMatrix")
        uInstanced = GLES30.glGetUniformLocation(worldProgram, "uInstanced")
        uViewProjection = GLES30.glGetUniformLocation(worldProgram, "uViewProjection")
        uBaseColor = GLES30.glGetUniformLocation(worldProgram, "uBaseColor")
        uEmissive = GLES30.glGetUniformLocation(worldProgram, "uEmissive")
        uSunDir = GLES30.glGetUniformLocation(worldProgram, "uSunDir")
        uSunColor = GLES30.glGetUniformLocation(worldProgram, "uSunColor")
        uSunIntensity = GLES30.glGetUniformLocation(worldProgram, "uSunIntensity")
        uAmbientIntensity = GLES30.glGetUniformLocation(worldProgram, "uAmbientIntensity")
        uFogColor = GLES30.glGetUniformLocation(worldProgram, "uFogColor")
        uFogDensity = GLES30.glGetUniformLocation(worldProgram, "uFogDensity")
        uCameraPos = GLES30.glGetUniformLocation(worldProgram, "uCameraPos")
        uNightFactor = GLES30.glGetUniformLocation(worldProgram, "uNightFactor")
        uTexture = GLES30.glGetUniformLocation(worldProgram, "uTexture")
        uUseTexture = GLES30.glGetUniformLocation(worldProgram, "uUseTexture")
        uUvScale = GLES30.glGetUniformLocation(worldProgram, "uUvScale")
        uMetallic = GLES30.glGetUniformLocation(worldProgram, "uMetallic")
        uRoughness = GLES30.glGetUniformLocation(worldProgram, "uRoughness")
        uWetness = GLES30.glGetUniformLocation(worldProgram, "uWetness")
        uPuddleStrength = GLES30.glGetUniformLocation(worldProgram, "uPuddleStrength")
        uUnlit = GLES30.glGetUniformLocation(worldProgram, "uUnlit")
        uWaterTime = GLES30.glGetUniformLocation(worldProgram, "uWaterTime")
        uHeadlightPos = GLES30.glGetUniformLocation(worldProgram, "uHeadlightPos")
        uHeadlightDir = GLES30.glGetUniformLocation(worldProgram, "uHeadlightDir")
        uHeadlightStrength = GLES30.glGetUniformLocation(worldProgram, "uHeadlightStrength")
        uStreetLamps = GLES30.glGetUniformLocation(worldProgram, "uStreetLamps[0]")
        uStreetLampCount = GLES30.glGetUniformLocation(worldProgram, "uStreetLampCount")

        uSkyTopColor = GLES30.glGetUniformLocation(skyProgram, "uTopColor")
        uSkyHorizonColor = GLES30.glGetUniformLocation(skyProgram, "uHorizonColor")
        uSkySunDir = GLES30.glGetUniformLocation(skyProgram, "uSunDir")
        uSkyNightFactor = GLES30.glGetUniformLocation(skyProgram, "uNightFactor")
        uSkyView = GLES30.glGetUniformLocation(skyProgram, "uView")
        uSkyLens = GLES30.glGetUniformLocation(skyProgram, "uLens")
        uSkyRelief = GLES30.glGetUniformLocation(skyProgram, "uRelief")
        uSkyTime = GLES30.glGetUniformLocation(skyProgram, "uTime")

        uMirrorTex = GLES30.glGetUniformLocation(mirrorProgram, "uMirrorTex")
        uMirrorRect = GLES30.glGetUniformLocation(mirrorProgram, "uRect")
    }

    private fun buildProgram(vertSrc: String, fragSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragSrc)
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        val status = IntArray(1)
        GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e("MasalikShader", "Program link failed: ${GLES30.glGetProgramInfoLog(prog)}")
        }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e("MasalikShader", "Shader compile error: ${GLES30.glGetShaderInfoLog(shader)}")
        }
        return shader
    }

    companion object {
        private const val WORLD_VERT = """#version 300 es
            layout(location = 0) in vec3 aPosition;
            layout(location = 1) in vec3 aNormal;
            layout(location = 2) in vec2 aTexCoord;
            layout(location = 3) in mat4 aInstanceModel;

            uniform mat4 uMvpMatrix;
            uniform mat4 uModelMatrix;
            uniform mat4 uViewProjection;
            uniform bool uInstanced;
            uniform vec2 uUvScale;

            out vec3 vWorldPos;
            out vec3 vNormal;
            out vec2 vTexCoord;

            void main() {
                mat4 model = uInstanced ? aInstanceModel : uModelMatrix;
                vec4 worldPos = model * vec4(aPosition, 1.0);
                vWorldPos = worldPos.xyz;
                mat3 axes = mat3(model);
                vec3 scaleSquared = vec3(dot(axes[0],axes[0]),dot(axes[1],axes[1]),dot(axes[2],axes[2]));
                vNormal = normalize(axes * (aNormal / max(scaleSquared, vec3(0.000001))));
                vTexCoord = aTexCoord * uUvScale;
                gl_Position = uInstanced ? uViewProjection * worldPos : uMvpMatrix * vec4(aPosition, 1.0);
            }
        """

        private const val WORLD_FRAG = """#version 300 es
            precision highp float;

            in vec3 vWorldPos;
            in vec3 vNormal;
            in vec2 vTexCoord;

            uniform vec4 uBaseColor;
            uniform vec3 uEmissive;
            uniform vec3 uSunDir;
            uniform vec3 uSunColor;
            uniform float uSunIntensity;
            uniform float uAmbientIntensity;
            uniform vec3 uFogColor;
            uniform float uFogDensity;
            uniform vec3 uCameraPos;
            uniform float uNightFactor;
            uniform sampler2D uTexture;
            uniform float uUseTexture;
            uniform float uMetallic;
            uniform float uRoughness;
            uniform float uWetness;
            uniform float uPuddleStrength;
            uniform float uUnlit;
            uniform float uWaterTime;
            uniform vec3 uHeadlightPos;
            uniform vec3 uHeadlightDir;
            uniform float uHeadlightStrength;
            uniform vec4 uStreetLamps[6];
            uniform int uStreetLampCount;

            out vec4 fragColor;

            void main() {
                vec4 texSample = texture(uTexture, vTexCoord);
                float alpha = uBaseColor.a * mix(1.0, texSample.a, uUseTexture);
                if (alpha < 0.04) discard;
                if (uUnlit > 0.5) {
                    fragColor = texSample * uBaseColor;
                    return;
                }
                vec3 albedo = mix(uBaseColor.rgb, uBaseColor.rgb * texSample.rgb, uUseTexture);

                vec3 N = normalize(vNormal);
                if (uWaterTime >= 0.0 && N.y > .7) {
                    vec2 p = vWorldPos.xz;
                    float broad = cos(dot(p,vec2(.58,.89)) - uWaterTime*1.75);
                    float ripple = cos(dot(p,vec2(-1.57,2.94)) - uWaterTime*2.15);
                    float swell = cos(dot(p,vec2(1.27,-.96)) - uWaterTime*.95);
                    N = normalize(vec3(.16*broad-.065*ripple+.06*swell,1.0,.22*broad+.09*ripple-.10*swell));
                    albedo *= .91 + .09*broad + .05*swell;
                }
                vec3 L = normalize(uSunDir);
                vec3 V = normalize(uCameraPos - vWorldPos);
                float ndotl = max(dot(N, L), 0.0);
                float ndotv = max(dot(N, V), 0.0);

                // Rich hemisphere sky/ground ambient lighting (warm desert earth bounce + deep blue/night sky)
                float hemi = N.y * 0.5 + 0.5;
                vec3 groundBounce = mix(vec3(0.46, 0.36, 0.26), vec3(0.06, 0.07, 0.11), uNightFactor);
                vec3 skyBounce = mix(vec3(0.76, 0.87, 1.0), vec3(0.10, 0.15, 0.28), uNightFactor);
                vec3 ambient = albedo * mix(groundBounce, skyBounce, hemi) * uAmbientIntensity;

                // Direct sun / moonlight diffuse
                vec3 diffuse = albedo * uSunColor * (ndotl * uSunIntensity);

                // PBR-inspired dual-lobe automotive clearcoat & wet asphalt specular
                float surfaceWetness = uWetness;
                if (uPuddleStrength > .01) {
                    vec2 p = vWorldPos.xz;
                    float basin = sin(dot(p,vec2(.34,.21))) * cos(dot(p,vec2(-.17,.62)));
                    float edges = smoothstep(.48,.79,basin + .07*sin(dot(p,vec2(1.7,1.37))));
                    float pooled = edges * uPuddleStrength;
                    albedo *= 1.0 - pooled*.30;
                    surfaceWetness = clamp(surfaceWetness + pooled*.58,0.0,1.0);
                }
                float effRough = clamp(uRoughness - surfaceWetness * 0.57, 0.05, 0.96);
                float shininess = mix(190.0, 14.0, effRough);
                vec3 H = normalize(L + V);
                float ndoth = max(dot(N, H), 0.0);
                float specPower = pow(ndoth, shininess);
                float clearcoatSpec = pow(ndoth, 320.0) * (1.0 - effRough) * (0.45 + uMetallic * 0.65);
                vec3 specCol = mix(vec3(1.0), albedo, uMetallic * 0.58);
                float specStrength = mix(1.05, 0.10, effRough) * (0.48 + uMetallic * 0.90 + surfaceWetness * 0.60);
                vec3 specular = uSunColor * (specCol * specPower * specStrength + vec3(1.0, 0.98, 0.95) * clearcoatSpec * 0.95) * (0.38 + uSunIntensity);

                // Crisp Fresnel sky/horizon reflection on car paint, glass & wet asphalt
                float fresnel = pow(1.0 - ndotv, 4.2);
                vec3 envRefl = mix(uFogColor * 0.80, skyBounce * 1.25, clamp(reflect(-V, N).y * 0.5 + 0.5, 0.0, 1.0));
                float reflAmount = (uMetallic * 0.62 + (1.0 - effRough) * 0.32 + surfaceWetness * 0.25) * (0.20 + 0.80 * fresnel);

                // Real Dynamic Player Headlight Dual-Beam Cone Illumination (Low/High Beam)
                vec3 headlightContrib = vec3(0.0);
                if (uHeadlightStrength > 0.02) {
                    vec3 toFrag = vWorldPos - uHeadlightPos;
                    float hlDist = length(toFrag);
                    if (hlDist > 0.8 && hlDist < 105.0) {
                        vec3 fragDir = toFrag / hlDist;
                        float spotDot = dot(fragDir, normalize(uHeadlightDir));
                        float coneMask = smoothstep(0.75, 0.965, spotDot);
                        float atten = 1.0 / (1.0 + 0.020 * hlDist + 0.0012 * hlDist * hlDist);
                        float surfFacing = clamp(dot(N, -fragDir) * 0.65 + 0.35, 0.18, 1.0);
                        vec3 beamColor = vec3(1.0, 0.96, 0.86);
                        headlightContrib = albedo * beamColor * coneMask * atten * surfFacing * uHeadlightStrength * 2.45;
                        vec3 hlH = normalize(-fragDir + V);
                        float hlSpec = pow(max(dot(N, hlH), 0.0), 42.0) * (0.28 + surfaceWetness * 0.90);
                        headlightContrib += beamColor * hlSpec * coneMask * atten * uHeadlightStrength * 1.15;
                    }
                }

                // Local light pools from the visible, physically placed street fixtures.
                vec3 nightWarmLift = vec3(0.0);
                if (uNightFactor > .1) {
                    float dusk = smoothstep(.12, .66, uNightFactor);
                    for (int i = 0; i < 6; ++i) {
                        if (i >= uStreetLampCount) break;
                        vec4 lamp = uStreetLamps[i];
                        vec3 toLamp = lamp.xyz - vWorldPos;
                        float dist = length(toLamp);
                        if (dist > .4 && dist < 34.0 && toLamp.y > -.3) {
                            vec3 dir = toLamp / dist;
                            vec3 lampColor = mix(vec3(1.0,.67,.32), vec3(.77,.90,1.0),lamp.w);
                            float cone = smoothstep(.13,.46,dir.y);
                            float attenuation = (1.0-smoothstep(21.0,34.0,dist))/(1.0+.028*dist*dist);
                            float facing = max(.10,dot(N,dir));
                            vec3 halfDir = normalize(dir + V);
                            float highlight = pow(max(dot(N,halfDir),0.0), mix(85.0,12.0,effRough));
                            nightWarmLift += lampColor * cone * attenuation * dusk *
                                (albedo*facing*4.5 + highlight*(.12+surfaceWetness*1.55)*1.4);
                        }
                    }
                }

                vec3 lit = ambient + diffuse * (1.0 - uMetallic * 0.28) + specular + envRefl * reflAmount + headlightContrib + nightWarmLift + uEmissive;

                // True ACES Filmic Tone-Mapping for rich, sharp, high-contrast clarity & vibrant colors
                vec3 x = lit * 1.08;
                vec3 aces = clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
                // Subtle vibrance lift so paint colors, Qamariyas & city signage pop cleanly
                float luma = dot(aces, vec3(0.299, 0.587, 0.114));
                vec3 vibrant = clamp(mix(vec3(luma), aces, 1.03), 0.0, 1.0);

                // Exponential squared atmospheric fog (cleaner near-field visibility)
                float dist = length(uCameraPos - vWorldPos);
                float fogFactor = clamp(exp(-pow(max(dist - 18.0, 0.0) * uFogDensity, 1.55)), 0.0, 1.0);
                // Sun in-scattering: distant haze glows warmly toward the sun, like dusty desert air.
                float toSun = pow(max(dot(-V, L), 0.0), 7.0);
                vec3 hazeCol = uFogColor + uSunColor * toSun * 0.26 * (1.0 - uNightFactor);
                vec3 finalCol = mix(hazeCol, vibrant, fogFactor);

                fragColor = vec4(finalCol, alpha);
            }
        """

        private const val SKY_VERT = """#version 300 es
            layout(location = 0) in vec2 aPos;
            uniform mat4 uView;
            uniform vec2 uLens;
            out vec3 vRay;
            void main() {
                vRay = transpose(mat3(uView)) * vec3(aPos * uLens, -1.0);
                gl_Position = vec4(aPos, 0.9999, 1.0);
            }
        """

        private const val SKY_FRAG = """#version 300 es
            precision highp float;
            in vec3 vRay;
            uniform vec3 uTopColor;
            uniform vec3 uHorizonColor;
            uniform vec3 uSunDir;
            uniform float uNightFactor;
            uniform float uTime;
            uniform float uRelief;
            out vec4 fragColor;

            float hash(vec2 p) {
                return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123);
            }

            float noise(vec2 p) {
                vec2 i = floor(p);
                vec2 f = fract(p);
                f = f * f * (3.0 - 2.0 * f);
                float a = hash(i);
                float b = hash(i + vec2(1.0, 0.0));
                float c = hash(i + vec2(0.0, 1.0));
                float d = hash(i + vec2(1.0, 1.0));
                return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
            }

            void main() {
                vec3 ray = normalize(vRay);
                float elevation = ray.y;
                vec3 col = mix(uHorizonColor, uTopColor, pow(clamp(elevation,0.0,1.0),0.62));
                float sun = max(dot(ray, normalize(uSunDir)), 0.0);
                vec3 disc = mix(vec3(1.0,.87,.63),vec3(.76,.84,.96),uNightFactor);
                col += disc*(.35*pow(sun,24.0)+.9*smoothstep(.99975,.99995,sun));
                if (elevation > .025) {
                    vec2 plane = ray.xz / (.23 + elevation);
                    vec2 uv = plane * 1.8 + vec2(.009*uTime,.002*uTime);
                    float n = .56*noise(uv)+.29*noise(uv*2.1)+.15*noise(uv*4.4);
                    float cloud = smoothstep(.50,.77,n)*smoothstep(.025,.18,elevation);
                    col = mix(col,mix(vec3(.91,.89,.84),vec3(.14,.18,.26),uNightFactor),cloud*.66);
                    if (uNightFactor>.25) {
                        vec2 st = plane*148.0;
                        float star=step(.986,hash(floor(st)))*(1.0-smoothstep(.04,.30,length(fract(st)-.5)));
                        col += vec3(star*uNightFactor*(1.0-cloud)*.72);
                    }
                }
                float a = atan(ray.z,ray.x);
                float farRidge = uRelief*(.65+.27*sin(3.0*a)+.18*cos(9.0*a)+.07*sin(23.0*a));
                float nearRidge = uRelief*(.38+.22*cos(4.0*a)+.13*sin(11.0*a)+.05*cos(31.0*a));
                vec3 haze = mix(uHorizonColor,vec3(.12,.15,.21),.33);
                col = mix(col,haze,1.0-smoothstep(farRidge-.002,farRidge+.002,elevation));
                vec3 rock = mix(uHorizonColor,vec3(.16,.16,.18)*(1.0-.64*uNightFactor),.59);
                col = mix(col,rock,1.0-smoothstep(nearRidge-.001,nearRidge+.001,elevation));
                fragColor = vec4(col, 1.0);
            }
        """

        private const val VIGNETTE_VERT = """#version 300 es
            layout(location = 0) in vec2 aPos;
            out vec2 vP;
            void main() { vP = aPos; gl_Position = vec4(aPos, 0.0, 1.0); }
        """

        /** Soft lens vignette: darkens only the far corners, strength driven by speed and night. */
        private const val VIGNETTE_FRAG = """#version 300 es
            precision mediump float;
            in vec2 vP;
            uniform float uStrength;
            uniform float uAspect;
            out vec4 fragColor;
            void main() {
                vec2 q = vec2(vP.x * min(uAspect, 1.8) / 1.8, vP.y);
                float r = dot(q, q);
                float v = smoothstep(0.55, 1.55, r);
                fragColor = vec4(0.0, 0.0, 0.0, v * uStrength);
            }
        """

        private const val MIRROR_VERT = """#version 300 es
            layout(location = 0) in vec2 aPos;
            uniform vec4 uRect; // (leftNdc, bottomNdc, widthNdc, heightNdc)
            out vec2 vUv;
            void main() {
                vec2 unit = aPos * 0.5 + 0.5;
                vUv = unit;
                vec2 ndc = uRect.xy + unit * uRect.zw;
                gl_Position = vec4(ndc, 0.0, 1.0);
            }
        """

        private const val MIRROR_FRAG = """#version 300 es
            precision mediump float;
            in vec2 vUv;
            uniform sampler2D uMirrorTex;
            out vec4 fragColor;

            void main() {
                // Rounded chrome bezel frame around the live mirrored rear-view camera feed
                vec2 edge = min(vUv, 1.0 - vUv);
                float borderX = 0.018;
                float borderY = 0.065;
                if (edge.x < borderX || edge.y < borderY) {
                    float sheen = 0.25 + 0.35 * vUv.y;
                    fragColor = vec4(vec3(0.14, 0.17, 0.22) + vec3(sheen * 0.28), 0.94);
                    return;
                }
                // Flip horizontally like a real automotive rear-view mirror!
                vec2 mirrorUv = vec2(1.0 - vUv.x, vUv.y);
                vec3 col = texture(uMirrorTex, mirrorUv).rgb;
                // Subtle anti-glare blue-tinted automotive glass vignette
                float vig = 1.0 - dot(vUv - 0.5, vUv - 0.5) * 0.35;
                col = col * vig * vec3(0.95, 0.98, 1.02);
                fragColor = vec4(col, 0.96);
            }
        """
    }
}
