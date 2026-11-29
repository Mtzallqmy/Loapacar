package com.masalik.yemen.renderer

import android.opengl.GLES30

/** Internal adaptive-resolution render target. Android's surface itself remains full size. */
internal class SceneRenderTarget {
    private var framebuffer=0
    private var color=0
    private var depth=0
    private var width=0
    private var height=0
    private var presentProgram=0
    private var presentSampler=-1
    private var failed=false

    fun contextCreated() {
        framebuffer=0;color=0;depth=0;width=0;height=0;presentProgram=0;presentSampler=-1;failed=false
    }

    fun begin(screenW:Int,screenH:Int,rawScale:Float):Boolean {
        val scale=if(rawScale.isFinite()) rawScale.coerceIn(.50f,1f) else 1f
        if(scale>=.99f || failed) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,0)
            GLES30.glViewport(0,0,screenW,screenH)
            return false
        }
        val w=(screenW*scale).toInt().coerceAtLeast(1)
        val h=(screenH*scale).toInt().coerceAtLeast(1)
        if(!ensure(w,h)) {
            failed=true
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,0)
            GLES30.glViewport(0,0,screenW,screenH)
            return false
        }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,framebuffer)
        GLES30.glViewport(0,0,width,height)
        return true
    }

    fun end(screenW:Int,screenH:Int,scaled:Boolean) {
        if(!scaled)return
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,0)
        GLES30.glViewport(0,0,screenW,screenH)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glUseProgram(presentProgram)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,color)
        GLES30.glUniform1i(presentSampler,0)
        // Full-screen triangle, with linear scaling to the display surface.
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES,0,3)
        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_BLEND)
    }

    private fun ensure(w:Int,h:Int):Boolean {
        if(framebuffer!=0 && width==w && height==h) return true
        if(presentProgram==0 && !createPresentProgram())return false
        releaseTarget()
        val ids=IntArray(1)
        GLES30.glGenFramebuffers(1,ids,0);framebuffer=ids[0]
        GLES30.glGenTextures(1,ids,0);color=ids[0]
        GLES30.glGenRenderbuffers(1,ids,0);depth=ids[0]
        if(framebuffer==0 || color==0 || depth==0)return false
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,color)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_MIN_FILTER,GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_MAG_FILTER,GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_WRAP_S,GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_WRAP_T,GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D,0,GLES30.GL_RGBA8,w,h,0,
            GLES30.GL_RGBA,GLES30.GL_UNSIGNED_BYTE,null)
        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER,depth)
        GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER,GLES30.GL_DEPTH_COMPONENT24,w,h)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,framebuffer)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER,GLES30.GL_COLOR_ATTACHMENT0,
            GLES30.GL_TEXTURE_2D,color,0)
        GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER,GLES30.GL_DEPTH_ATTACHMENT,
            GLES30.GL_RENDERBUFFER,depth)
        var complete=GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)==GLES30.GL_FRAMEBUFFER_COMPLETE
        if(!complete) {
            GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER,depth)
            GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER,GLES30.GL_DEPTH_COMPONENT16,w,h)
            complete=GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)==GLES30.GL_FRAMEBUFFER_COMPLETE
        }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,0)
        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER,0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,0)
        if(!complete){releaseTarget();return false}
        width=w;height=h
        return true
    }

    private fun releaseTarget() {
        if(framebuffer!=0)GLES30.glDeleteFramebuffers(1,intArrayOf(framebuffer),0)
        if(color!=0)GLES30.glDeleteTextures(1,intArrayOf(color),0)
        if(depth!=0)GLES30.glDeleteRenderbuffers(1,intArrayOf(depth),0)
        framebuffer=0;color=0;depth=0;width=0;height=0
    }

    private fun compile(type:Int,source:String):Int {
        val shader=GLES30.glCreateShader(type)
        if(shader==0)return 0
        GLES30.glShaderSource(shader,source);GLES30.glCompileShader(shader)
        val status=IntArray(1);GLES30.glGetShaderiv(shader,GLES30.GL_COMPILE_STATUS,status,0)
        if(status[0]==0){GLES30.glDeleteShader(shader);return 0}
        return shader
    }
    private fun createPresentProgram():Boolean {
        val vertex=compile(GLES30.GL_VERTEX_SHADER,"""#version 300 es
            out vec2 uv;
            void main(){
                vec2 p=gl_VertexID==0?vec2(-1.0,-1.0):(gl_VertexID==1?vec2(3.0,-1.0):vec2(-1.0,3.0));
                uv=(p+1.0)*0.5; gl_Position=vec4(p,0.0,1.0);
            }
        """.trimIndent())
        val fragment=compile(GLES30.GL_FRAGMENT_SHADER,"""#version 300 es
            precision mediump float;
            uniform sampler2D sceneColor;
            in vec2 uv;
            out vec4 frag;
            void main(){frag=texture(sceneColor,uv);}
        """.trimIndent())
        if(vertex==0 || fragment==0) {
            if(vertex!=0)GLES30.glDeleteShader(vertex)
            if(fragment!=0)GLES30.glDeleteShader(fragment)
            return false
        }
        val program=GLES30.glCreateProgram()
        GLES30.glAttachShader(program,vertex);GLES30.glAttachShader(program,fragment)
        GLES30.glLinkProgram(program)
        GLES30.glDeleteShader(vertex);GLES30.glDeleteShader(fragment)
        val status=IntArray(1);GLES30.glGetProgramiv(program,GLES30.GL_LINK_STATUS,status,0)
        if(status[0]==0){GLES30.glDeleteProgram(program);return false}
        presentProgram=program;presentSampler=GLES30.glGetUniformLocation(program,"sceneColor")
        return true
    }
}
