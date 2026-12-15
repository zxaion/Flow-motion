package com.zxaion.flowmotion.export

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.opengl.EGL14
import android.opengl.EGLExt
import android.opengl.GLES20
import android.opengl.GLUtils
import android.os.SystemClock
import android.view.Surface
import com.zxaion.flowmotion.core.model.EditorProject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

class AndroidMp4Exporter(private val context: Context) {
    suspend fun export(
        outputUri: Uri,
        project: EditorProject,
        settings: ExportSettings,
        onProgress: (ExportProgress) -> Unit = {}
    ): ExportReport = withContext(Dispatchers.IO) {
        val renderer = ProjectFrameRenderer(context, project, settings)
        val frameCount = FrameScheduler.frameCount(settings.durationFrames)
        val descriptor = requireNotNull(context.contentResolver.openFileDescriptor(outputUri, "w")) {
            "Cannot open the selected output destination."
        }

        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        var muxer: MediaMuxer? = null
        var egl: EglFrameSink? = null
        var muxerStarted = false
        var inputSurface: Surface? = null
        var trackIndex = -1
        var audioInputs: List<AudioTrackMuxInput> = emptyList()
        val info = MediaCodec.BufferInfo()

        try {
            val format = MediaFormat.createVideoFormat(
                MediaFormat.MIMETYPE_VIDEO_AVC,
                settings.width,
                settings.height
            ).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, settings.bitRate)
                setInteger(MediaFormat.KEY_FRAME_RATE, settings.frameRate)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
            }

            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = codec.createInputSurface()
            val activeMuxer = MediaMuxer(descriptor.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = activeMuxer
            audioInputs = AudioTrackMuxInput.openAll(context, project, settings)
            codec.start()
            val activeEgl = EglFrameSink(requireNotNull(inputSurface), settings.width, settings.height)
            egl = activeEgl

            for (frame in 0 until frameCount) {
                currentCoroutineContext().ensureActive()
                val bitmap = renderer.render(frame)
                try {
                    activeEgl.draw(bitmap, FrameScheduler.presentationTimeUs(frame, settings.frameRate) * 1_000L)
                } finally {
                    bitmap.recycle()
                }

                var outputStatus = codec.dequeueOutputBuffer(info, 0)
                while (outputStatus >= 0 || outputStatus == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    when {
                        outputStatus == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            check(!muxerStarted) { "Encoder output format changed more than once." }
                            audioInputs.forEach { it.addTrack(activeMuxer) }
                            trackIndex = activeMuxer.addTrack(codec.outputFormat)
                            activeMuxer.start()
                            muxerStarted = true
                        }
                        outputStatus >= 0 -> {
                            val buffer = codec.getOutputBuffer(outputStatus)
                            if (buffer != null && info.size > 0 && muxerStarted &&
                                info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                                buffer.position(info.offset)
                                buffer.limit(info.offset + info.size)
                                activeMuxer.writeSampleData(trackIndex, buffer, info)
                            }
                            codec.releaseOutputBuffer(outputStatus, false)
                        }
                    }
                    outputStatus = codec.dequeueOutputBuffer(info, 0)
                }
                onProgress(ExportProgress(frame + 1, frameCount))
            }

            codec.signalEndOfInputStream()
            drainToEnd(codec, activeMuxer, info, trackIndex, muxerStarted, audioInputs) { index, started ->
                trackIndex = index
                muxerStarted = started
            }
            check(muxerStarted) { "Encoder did not produce an output format." }
            audioInputs.forEach { it.writeSamples(activeMuxer) }
            activeMuxer.stop()
            activeMuxer.release()
            muxer = null
            codec.stop()
            codec.release()
            activeEgl.release()
            egl = null
            inputSurface?.release()
            inputSurface = null
            descriptor.close()

            validate(context, outputUri, settings, frameCount)
        } catch (error: Throwable) {
            runCatching { egl?.release() }
            runCatching { inputSurface?.release() }
            runCatching { codec.stop() }
            runCatching { codec.release() }
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { descriptor.close() }
            throw error
        } finally {
            audioInputs.forEach { it.close() }
            renderer.close()
        }
    }

    private fun drainToEnd(
        codec: MediaCodec,
        muxer: MediaMuxer,
        info: MediaCodec.BufferInfo,
        initialTrackIndex: Int,
        initialMuxerStarted: Boolean,
        audioInputs: List<AudioTrackMuxInput>,
        updateState: (Int, Boolean) -> Unit
    ) {
        var trackIndex = initialTrackIndex
        var muxerStarted = initialMuxerStarted
        var ended = false
        val deadline = SystemClock.elapsedRealtime() + 30_000L
        while (!ended && SystemClock.elapsedRealtime() < deadline) {
            when (val status = codec.dequeueOutputBuffer(info, 10_000)) {
                MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    check(!muxerStarted) { "Encoder output format changed more than once." }
                    audioInputs.forEach { it.addTrack(muxer) }
                    trackIndex = muxer.addTrack(codec.outputFormat)
                    muxer.start()
                    muxerStarted = true
                    updateState(trackIndex, muxerStarted)
                }
                else -> if (status >= 0) {
                    val buffer = codec.getOutputBuffer(status)
                    if (buffer != null && info.size > 0 && muxerStarted &&
                        info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                        buffer.position(info.offset)
                        buffer.limit(info.offset + info.size)
                        muxer.writeSampleData(trackIndex, buffer, info)
                    }
                    ended = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    codec.releaseOutputBuffer(status, false)
                }
            }
        }
        check(ended) { "Timed out while finalizing the MP4 stream." }
    }

    private fun validate(
        context: Context,
        uri: Uri,
        settings: ExportSettings,
        frameCount: Int
    ): ExportReport {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
                ?: error("Export validation failed: video width is missing.")
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
                ?: error("Export validation failed: video height is missing.")
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?: error("Export validation failed: video duration is missing.")
            check(width == settings.width && height == settings.height) {
                "Export validation failed: unexpected output dimensions."
            }
            check(durationMs > 0L) { "Export validation failed: output has no duration." }
            check(retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) != null) {
                "Export validation failed: first frame cannot be decoded."
            }
            return ExportReport(uri, width, height, settings.frameRate, frameCount, durationMs)
        } finally {
            retriever.release()
        }
    }
}

private class EglFrameSink(
    private val inputSurface: Surface,
    private val width: Int,
    private val height: Int
) {
    private val display: android.opengl.EGLDisplay
    private val eglSurface: android.opengl.EGLSurface
    private val context: android.opengl.EGLContext
    private val program: Int
    private val textureId: Int
    private val positionBuffer: FloatBuffer
    private val textureBuffer: FloatBuffer
    private val positionLocation: Int
    private val textureLocation: Int
    private val samplerLocation: Int

    init {
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        check(display != EGL14.EGL_NO_DISPLAY)
        check(EGL14.eglInitialize(display, IntArray(2), 0, IntArray(2), 0))

        val configAttributes = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL_RECORDABLE_ANDROID, 1,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<android.opengl.EGLConfig>(1)
        val count = IntArray(1)
        check(EGL14.eglChooseConfig(display, configAttributes, 0, configs, 0, 1, count, 0) && count[0] > 0)
        val config = requireNotNull(configs[0])
        context = EGL14.eglCreateContext(
            display, config, EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0
        )
        check(context != EGL14.EGL_NO_CONTEXT)
        eglSurface = EGL14.eglCreateWindowSurface(display, config, inputSurface, intArrayOf(EGL14.EGL_NONE), 0)
        check(eglSurface != EGL14.EGL_NO_SURFACE)
        check(EGL14.eglMakeCurrent(display, eglSurface, eglSurface, context))

        val vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fragmentShader = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        program = GLES20.glCreateProgram().also {
            GLES20.glAttachShader(it, vertexShader)
            GLES20.glAttachShader(it, fragmentShader)
            GLES20.glLinkProgram(it)
            val status = IntArray(1)
            GLES20.glGetProgramiv(it, GLES20.GL_LINK_STATUS, status, 0)
            check(status[0] == GLES20.GL_TRUE) { GLES20.glGetProgramInfoLog(it) }
        }
        GLES20.glDeleteShader(vertexShader)
        GLES20.glDeleteShader(fragmentShader)

        positionLocation = GLES20.glGetAttribLocation(program, "aPosition")
        textureLocation = GLES20.glGetAttribLocation(program, "aTexCoord")
        samplerLocation = GLES20.glGetUniformLocation(program, "uTexture")
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        textureId = textures[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

        positionBuffer = floatBuffer(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
        textureBuffer = floatBuffer(floatArrayOf(0f, 1f, 1f, 1f, 0f, 0f, 1f, 0f))
    }

    fun draw(bitmap: android.graphics.Bitmap, presentationTimeNs: Long) {
        check(EGL14.eglMakeCurrent(display, eglSurface, eglSurface, context))
        GLES20.glViewport(0, 0, width, height)
        GLES20.glUseProgram(program)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES20.glUniform1i(samplerLocation, 0)

        positionBuffer.position(0)
        GLES20.glEnableVertexAttribArray(positionLocation)
        GLES20.glVertexAttribPointer(positionLocation, 2, GLES20.GL_FLOAT, false, 0, positionBuffer)
        textureBuffer.position(0)
        GLES20.glEnableVertexAttribArray(textureLocation)
        GLES20.glVertexAttribPointer(textureLocation, 2, GLES20.GL_FLOAT, false, 0, textureBuffer)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        EGLExt.eglPresentationTimeANDROID(display, eglSurface, presentationTimeNs)
        check(EGL14.eglSwapBuffers(display, eglSurface))
    }

    fun release() {
        runCatching { EGL14.eglMakeCurrent(display, eglSurface, eglSurface, context) }
        GLES20.glDeleteTextures(1, intArrayOf(textureId), 0)
        GLES20.glDeleteProgram(program)
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(display, eglSurface)
        EGL14.eglDestroyContext(display, context)
        EGL14.eglTerminate(display)
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        check(status[0] == GLES20.GL_TRUE) { GLES20.glGetShaderInfoLog(shader) }
        return shader
    }

    private fun floatBuffer(values: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(values.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(values)
            position(0)
        }

    companion object {
        private const val EGL_RECORDABLE_ANDROID = 0x3142
        private const val VERTEX_SHADER = """
            attribute vec4 aPosition;
            attribute vec2 aTexCoord;
            varying vec2 vTexCoord;
            void main() {
                gl_Position = aPosition;
                vTexCoord = aTexCoord;
            }
        """
        private const val FRAGMENT_SHADER = """
            precision mediump float;
            varying vec2 vTexCoord;
            uniform sampler2D uTexture;
            void main() {
                gl_FragColor = texture2D(uTexture, vTexCoord);
            }
        """
    }
}
