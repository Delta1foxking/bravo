package com.jarvisapp

interface TokenCallback { fun onToken(token: String) }

class LlamaBridge {
    external fun loadModel(modelPath: String, contextSize: Int, threads: Int, batchSize: Int, physicalBatchSize: Int, flashAttention: Boolean, kvCacheType: Int): Long
    external fun generateResponse(statePtr: Long, prompt: String, maxTokens: Int, temperature: Float, thinkingEnabled: Boolean, callback: TokenCallback): String
    external fun stopGeneration(statePtr: Long)
    external fun freeModel(statePtr: Long)
}