package fr.prosperototo.divoc

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : Activity() {

    private enum class State { LOADING, READY, RECORDING, TRANSCRIBING }

    private lateinit var statusText: TextView
    private lateinit var resultText: EditText
    private lateinit var recordButton: Button
    private lateinit var copyButton: Button
    private lateinit var progressBar: ProgressBar

    private val executor = Executors.newSingleThreadExecutor()
    private val recording = AtomicBoolean(false)
    private var audioRecord: AudioRecord? = null
    private var whisperHandle = 0L
    private var state = State.LOADING

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusText = findViewById(R.id.statusText)
        resultText = findViewById(R.id.resultText)
        recordButton = findViewById(R.id.recordButton)
        copyButton = findViewById(R.id.copyButton)
        progressBar = findViewById(R.id.progressBar)

        recordButton.setOnClickListener { onRecordClicked() }
        copyButton.setOnClickListener { onCopyClicked() }

        setState(State.LOADING)

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), PERMISSION_REQUEST_CODE)
        }

        prepareWhisper()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == PERMISSION_REQUEST_CODE &&
            grantResults.isNotEmpty() &&
            grantResults[0] != PackageManager.PERMISSION_GRANTED
        ) {
            statusText.text = getString(R.string.permission_denied)
        }
    }

    override fun onDestroy() {
        recording.set(false)
        audioRecord?.release()
        audioRecord = null
        executor.shutdownNow()
        super.onDestroy()
    }

    private fun prepareWhisper() {
        executor.execute {
            try {
                val modelFile = ModelDownloader.ensureModel(this) { downloadedMb, totalMb ->
                    runOnUiThread {
                        statusText.text = getString(R.string.downloading_model, downloadedMb, totalMb)
                    }
                }
                runOnUiThread { statusText.text = getString(R.string.loading_model) }
                whisperHandle = WhisperNative.initModel(modelFile.absolutePath)
                runOnUiThread {
                    setState(State.READY)
                    statusText.text = getString(R.string.ready)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    statusText.text = getString(R.string.model_error, e.message ?: e.javaClass.simpleName)
                }
            }
        }
    }

    private fun onRecordClicked() {
        when (state) {
            State.READY -> startRecording()
            State.RECORDING -> stopRecording()
            else -> Unit
        }
    }

    private fun onCopyClicked() {
        val text = resultText.text.toString()
        if (text.isBlank()) {
            Toast.makeText(this, getString(R.string.nothing_to_copy), Toast.LENGTH_SHORT).show()
            return
        }
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.app_name), text))
        Toast.makeText(this, getString(R.string.copied), Toast.LENGTH_SHORT).show()
    }

    private fun startRecording() {
        val minBuffer = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minBuffer * 2, 8192)
        )
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            statusText.text = getString(R.string.mic_error)
            return
        }

        audioRecord = recorder
        recording.set(true)
        recorder.startRecording()
        setState(State.RECORDING)
        statusText.text = getString(R.string.recording)

        executor.execute {
            val chunks = mutableListOf<ShortArray>()
            val buffer = ShortArray(4096)
            try {
                while (recording.get()) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        chunks.add(buffer.copyOf(read))
                    }
                }
            } catch (e: Exception) {
            } finally {
                try {
                    recorder.release()
                } catch (e: Exception) {
                }
                audioRecord = null
            }

            val pcm = ShortArray(chunks.sumOf { it.size })
            var offset = 0
            for (chunk in chunks) {
                chunk.copyInto(pcm, offset)
                offset += chunk.size
            }

            val text = try {
                WhisperNative.transcribe(whisperHandle, pcm)
            } catch (e: Exception) {
                ""
            }

            runOnUiThread {
                progressBar.visibility = View.GONE
                if (text.isBlank()) {
                    statusText.text = getString(R.string.no_text)
                } else {
                    resultText.setText(text.trim())
                    statusText.text = getString(R.string.done)
                }
                setState(State.READY)
            }
        }
    }

    private fun stopRecording() {
        recording.set(false)
        val recorder = audioRecord
        if (recorder != null) {
            try {
                recorder.stop()
            } catch (e: IllegalStateException) {
            }
        }
        setState(State.TRANSCRIBING)
        progressBar.visibility = View.VISIBLE
        statusText.text = getString(R.string.transcribing)
    }

    private fun setState(newState: State) {
        state = newState
        runOnUiThread {
            recordButton.isEnabled = newState == State.READY || newState == State.RECORDING
            recordButton.text = getString(
                if (newState == State.RECORDING) R.string.stop else R.string.dictate
            )
        }
    }

    companion object {
        private const val SAMPLE_RATE = 16000
        private const val PERMISSION_REQUEST_CODE = 42
    }
}
