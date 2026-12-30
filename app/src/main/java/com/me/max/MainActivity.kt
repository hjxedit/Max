package com.me.max

import android.app.Activity
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.widget.*

class MainActivity : Activity() {
    private lateinit var log: TextView
    private lateinit var scroll: ScrollView
    private lateinit var tts: TextToSpeech
    private var paused = false

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        tts = TextToSpeech(this) {}
        log = TextView(this).apply { textSize = 18f; setPadding(32, 32, 32, 32) }
        scroll = ScrollView(this).apply { addView(log) }
        val input = EditText(this).apply { hint = "open youtube"; setSingleLine() }
        val send = Button(this).apply { text = "Send" }
        val mode = Button(this).apply { text = "Mode: ACT" }
        send.setOnClickListener {
            val cmd = input.text.toString().trim()
            if (cmd.isNotEmpty()) {
                input.setText("")
                add("You: $cmd")
                val reply = handle(cmd)
                add("Max: $reply")
                tts.speak(reply, TextToSpeech.QUEUE_FLUSH, null, "r")
            }
        }
        mode.setOnClickListener {
            paused = !paused
            mode.text = if (paused) "Mode: PAUSE" else "Mode: ACT"
            tts.stop()
        }
        sendCommand = { said -> input.setText(said); send.performClick() }
        val mic = Button(this).apply { text = "🎤 Bolo" }
        mic.setOnClickListener {
            tts.stop()
            val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            try {
                startActivityForResult(i, 1)
            } catch (e: Exception) {
                add("Max: Voice input is not available on this phone.")
            }
        }
        val row = LinearLayout(this).apply {
            addView(input, LinearLayout.LayoutParams(0, -2, 1f))
            addView(send)
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(mode)
            addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(row)
            addView(mic, LinearLayout.LayoutParams(-1, -2))
        })
    }

    private var sendCommand: (String) -> Unit = {}

    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        super.onActivityResult(request, result, data)
        if (request != 1 || result != RESULT_OK) return
        val said = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: return
        sendCommand(said)
    }

    // "youtube kholo" -> "open youtube", "torch chalu karo" -> "torch on"
    private fun normalize(text: String): String {
        val c = text.trim().trimEnd('.', '?', '!')
        val l = c.lowercase()
        val kholo = Regex("^(.+?) (kholo|khol do|open karo)$").find(l)
        return when {
            kholo != null -> "open " + kholo.groupValues[1]
            Regex("^(torch|flashlight) (on|chalu|jalao)( karo)?$").matches(l) -> "torch on"
            Regex("^(torch|flashlight) (off|band|bujhao)( karo| kar do)?$").matches(l) -> "torch off"
            else -> c
        }
    }

    private fun add(line: String) {
        log.append("$line\n\n")
        scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    private fun handle(raw: String): String {
        val cmd = normalize(raw)
        val c = cmd.lowercase()
        if (paused) return "I am paused."
        return try {
            when {
                c == "torch on" || c == "torch off" -> torch(c.endsWith("on"))
                c.startsWith("open ") -> open(c.removePrefix("open ").trim())
                c.startsWith("search youtube ") -> {
                    val q = Uri.encode(cmd.substring(15))
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$q")))
                    "Searching YouTube."
                }
                else -> "Try: open youtube, search youtube sprint drills, or torch on."
            }
        } catch (e: Exception) {
            "That failed: ${e.message}"
        }
    }

    private fun open(name: String): String {
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(main, 0)
        val app = apps.firstOrNull { it.loadLabel(packageManager).toString().equals(name, true) }
            ?: return "I could not find $name."
        val launch = packageManager.getLaunchIntentForPackage(app.activityInfo.packageName)
            ?: return "I could not open $name."
        startActivity(launch)
        return "Opening $name."
    }

    private fun torch(on: Boolean): String {
        val cm = getSystemService(CameraManager::class.java)
        val id = cm.cameraIdList.firstOrNull {
            cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return "This phone has no torch."
        cm.setTorchMode(id, on)
        return if (on) "Torch on." else "Torch off."
    }

    override fun onDestroy() {
        tts.shutdown()
        super.onDestroy()
    }
}
