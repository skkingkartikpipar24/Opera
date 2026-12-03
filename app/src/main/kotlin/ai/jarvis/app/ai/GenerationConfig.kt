package ai.jarvis.app.ai

data class GenerationConfig(
    val thinkingEnabled: Boolean = false, // STRICT REQUIREMENT: Thinking is disabled for maximum speed
    val temperature: Float = 0.65f,
    val topP: Float = 0.85f,
    val topK: Int = 20,
    val maxOutputTokens: Int = 120, // Snappy fast response limit
    val contextSize: Int = 1536, // Optimized context size for fast prompt decoding
    val threads: Int = 6, // 6 threads utilizes MediaTek Dimensity 7050 octa-core processor optimally
    val gpuLayers: Int = 0,
    val streaming: Boolean = true
) {
    companion object {
        fun default(): GenerationConfig = GenerationConfig()
    }
}
