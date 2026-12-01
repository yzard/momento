package io.github.yzard.momento.core.cache

data class CacheUsage(val bytes: Long, val mediaItems: Int, val mapTiles: Int, val faceCrops: Int, val budgetBytes: Long)
