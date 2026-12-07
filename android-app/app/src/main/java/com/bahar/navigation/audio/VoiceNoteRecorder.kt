package com.bahar.navigation.audio

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import java.io.File

class VoiceNoteRecorder(context: Context) {

    private val voiceDir = File(context.applicationContext.filesDir, "voice_notes").apply {
        if (!exists()) mkdirs()
    }
    private val appContext = context.applicationContext
    private var recorder: MediaRecorder? = null
    private var currentFile: File? = null
    private var player: MediaPlayer? = null

    fun startRecording(): Result<File> = runCatching {
        stopRecording()
        val outFile = File(voiceDir, "bahar_note_${System.currentTimeMillis()}.m4a")
        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(appContext)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        mr.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioEncodingBitRate(64000)
            setAudioSamplingRate(22050)
            setOutputFile(outFile.absolutePath)
            prepare()
            start()
        }
        recorder = mr
        currentFile = outFile
        outFile
    }

    fun stopRecording(): File? {
        val file = currentFile
        runCatching {
            recorder?.apply {
                stop()
                release()
            }
        }
        recorder = null
        currentFile = null
        return if (file != null && file.exists() && file.length() > 0L) file else null
    }

    fun playVoiceNote(path: String, onCompleted: () -> Unit) {
        stopPlayback()
        val file = File(path)
        if (!file.exists()) {
            onCompleted()
            return
        }
        runCatching {
            player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    stopPlayback()
                    onCompleted()
                }
                prepare()
                start()
            }
        }.onFailure {
            onCompleted()
        }
    }

    fun stopPlayback() {
        runCatching {
            player?.apply {
                if (isPlaying) stop()
                release()
            }
        }
        player = null
    }

    fun releaseAll() {
        stopRecording()
        stopPlayback()
    }
}
