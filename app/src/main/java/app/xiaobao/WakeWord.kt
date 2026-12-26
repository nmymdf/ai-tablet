package app.xiaobao

import android.content.Context
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig

/** Offline detector for 「小寶小寶」 (low, mid, high) or for "louder" and "softer" (vol). Nothing given to it is stored or sent anywhere. */
class WakeWord(c: Context, sens: String, mode: String = Prefs(c).kwsMode) {
    private val kws = KeywordSpotter(c.assets, KeywordSpotterConfig(
        featConfig = FeatureConfig(16000, 80, 0f),
        modelConfig = OnlineModelConfig(
            transducer = OnlineTransducerModelConfig(if (mode.startsWith("f")) "kws/encoder32.onnx" else "kws/encoder.onnx", "kws/decoder.onnx", "kws/joiner.onnx"),
            tokens = "kws/tokens.txt", numThreads = mode.drop(1).toIntOrNull() ?: 1)          // found out on this tablet, see pickMode,
        maxActivePaths = 10,              // the usual 4 misses many people: 58 % against 82 % from a distance
        keywordsFile = "kws/$sens.txt"))
    private var stream: OnlineStream = kws.createStream()

    var word = ""; private set          // what the last hit was
    fun feed(x: FloatArray): Boolean {
        stream.acceptWaveform(x, 16000)
        var hit = false
        while (kws.isReady(stream)) {
            kws.decode(stream)
            val k = kws.getResult(stream).keyword
            if (k.isNotBlank()) { if (!hit || word == "ok") word = k; hit = true; kws.reset(stream) }
        }
        return hit
    }

    fun restart() { stream.release(); stream = kws.createStream() }
    fun release() { stream.release(); kws.release() }
}
