package com.spatialos.engine.renderer.assets

import android.content.Context
import android.content.res.AssetFileDescriptor
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.Gltfio
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import com.spatialos.engine.core.error.EngineError
import com.spatialos.engine.core.error.EngineResult
import com.spatialos.engine.diagnostics.logging.EngineLogger
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.Channels
import java.nio.channels.FileChannel

/**
 * Loads, decodes, and prepares binary glTF 2.0 (.glb) and glTF 3D models using Filament gltfio.
 * Implements Approach C: Zero-Copy Memory-Mapped I/O (FileChannel.map) for ultra-low latency,
 * zero-heap allocation loading of large 3D models.
 */
class ModelLoader(
    private val engine: Engine,
    private val context: Context,
    val modelCache: ModelCache = ModelCache()
) {

    private val logTag = "ModelLoader"

    private val ubershaderProvider: UbershaderProvider
    private val assetLoader: AssetLoader
    private val resourceLoader: ResourceLoader

    companion object {
        private const val GLB_HEADER_SIZE = 12
        private const val GLB_MAGIC_BINARY_GLTF = 0x46546C67 // "glTF" in ASCII little-endian
        private const val GLB_SUPPORTED_VERSION = 2
    }

    init {
        EngineLogger.i(logTag, "Initializing native Gltfio loader (Zero-Copy MMap Engine)")
        Gltfio.init()
        ubershaderProvider = UbershaderProvider(engine)
        assetLoader = AssetLoader(engine, ubershaderProvider, EntityManager.get())
        resourceLoader = ResourceLoader(engine)
    }

    /**
     * Loads a binary glTF (.glb) model from Android [assetPath].
     * Uses zero-copy FileChannel.map if uncompressed in APK, with direct native streaming fallback.
     */
    fun loadModelFromAssets(assetPath: String): EngineResult<FilamentAsset> {
        return try {
            val cached = modelCache.get(assetPath)
            val buffer = if (cached != null) {
                cached
            } else {
                val directBuffer = try {
                    // Fast-path: Zero-copy memory-map uncompressed asset directly from APK file
                    val afd: AssetFileDescriptor = context.assets.openFd(assetPath)
                    FileInputStream(afd.fileDescriptor).use { fis ->
                        fis.channel.map(
                            FileChannel.MapMode.READ_ONLY,
                            afd.startOffset,
                            afd.declaredLength
                        )
                    }
                } catch (ioe: IOException) {
                    // Fallback path: If asset is compressed inside APK, openFd throws IOException.
                    // Stream directly into a native direct ByteBuffer (zero Java heap allocation)
                    EngineLogger.w(
                        logTag,
                        "Asset '$assetPath' cannot be memory-mapped (compressed in APK). Falling back to direct native stream: ${ioe.message}"
                    )
                    readCompressedAssetToDirectBuffer(assetPath)
                }

                validateGlbHeader(directBuffer, assetPath)
                modelCache.put(assetPath, directBuffer)
                directBuffer
            }

            loadModelFromBuffer(buffer, assetPath)
        } catch (t: Throwable) {
            EngineLogger.e(logTag, "Failed to load model from assets: $assetPath", t)
            EngineResult.failure(EngineError.ModelLoadFailed(assetPath, t))
        }
    }

    /**
     * Loads a binary glTF (.glb) model directly from local filesystem [file].
     * Implements zero-copy memory mapping via FileChannel.map (Approach C).
     * Bypasses Java Dalvik heap entirely: 0 bytes allocated on Java heap.
     */
    fun loadModelFromFile(file: File): EngineResult<FilamentAsset> {
        if (!file.exists()) {
            return EngineResult.failure(
                EngineError.ModelLoadFailed(file.absolutePath, IllegalArgumentException("File not found: ${file.absolutePath}"))
            )
        }

        val fileSize = file.length()
        if (fileSize < GLB_HEADER_SIZE) {
            return EngineResult.failure(
                EngineError.ModelLoadFailed(
                    file.absolutePath,
                    IllegalArgumentException("Invalid GLB: file size ($fileSize bytes) is smaller than 12-byte header")
                )
            )
        }

        return try {
            val startTime = System.nanoTime()

            // Map the entire file directly to process virtual memory (Linux mmap syscall)
            val buffer: ByteBuffer = FileInputStream(file).use { fis ->
                fis.channel.map(FileChannel.MapMode.READ_ONLY, 0, fileSize)
            }

            val mapDurationMs = (System.nanoTime() - startTime) / 1_000_000.0
            EngineLogger.i(logTag, "Zero-copy memory mapped '${file.name}' ($fileSize bytes) in ${"%.2f".format(mapDurationMs)} ms")

            validateGlbHeader(buffer, file.name)
            loadModelFromBuffer(buffer, file.name)
        } catch (t: Throwable) {
            EngineLogger.e(logTag, "Failed to load model from file via zero-copy mmap: ${file.absolutePath}", t)
            EngineResult.failure(EngineError.ModelLoadFailed(file.absolutePath, t))
        }
    }

    /**
     * Decodes and prepares a model from a direct [buffer].
     */
    fun loadModelFromBuffer(buffer: ByteBuffer, assetTag: String = "in-memory"): EngineResult<FilamentAsset> {
        return try {
            buffer.order(ByteOrder.LITTLE_ENDIAN)
            buffer.position(0)

            val asset = assetLoader.createAsset(buffer)
                ?: return EngineResult.failure(
                    EngineError.ModelLoadFailed(assetTag, IllegalStateException("AssetLoader returned null for buffer"))
                )

            resourceLoader.loadResources(asset)
            asset.releaseSourceData()

            EngineLogger.i(logTag, "Successfully loaded model '$assetTag' (${asset.entities.size} entities)")
            EngineResult.success(asset)
        } catch (t: Throwable) {
            EngineLogger.e(logTag, "Error processing model buffer for '$assetTag'", t)
            EngineResult.failure(EngineError.ModelLoadFailed(assetTag, t))
        }
    }

    /**
     * Reads a compressed asset into native off-heap direct memory without allocating a byte[] on Java heap.
     */
    private fun readCompressedAssetToDirectBuffer(assetPath: String): ByteBuffer {
        context.assets.open(assetPath).use { inputStream ->
            val size = inputStream.available()
            var directBuffer = ByteBuffer.allocateDirect(if (size > 0) size else 8 * 1024 * 1024)
            directBuffer.order(ByteOrder.LITTLE_ENDIAN)

            val channel = Channels.newChannel(inputStream)
            while (channel.read(directBuffer) != -1) {
                if (!directBuffer.hasRemaining()) {
                    val expanded = ByteBuffer.allocateDirect(directBuffer.capacity() * 2)
                    expanded.order(ByteOrder.LITTLE_ENDIAN)
                    directBuffer.flip()
                    expanded.put(directBuffer)
                    directBuffer = expanded
                }
            }
            directBuffer.flip()
            return directBuffer
        }
    }

    /**
     * Validates binary glTF 2.0 header specification (Magic, Version, Length).
     */
    private fun validateGlbHeader(buffer: ByteBuffer, sourceName: String) {
        val originalPos = buffer.position()
        try {
            buffer.order(ByteOrder.LITTLE_ENDIAN)
            buffer.position(0)

            if (buffer.remaining() < GLB_HEADER_SIZE) {
                throw IllegalArgumentException("Buffer remaining (${buffer.remaining()} bytes) < header size ($GLB_HEADER_SIZE)")
            }

            val magic = buffer.int
            if (magic != GLB_MAGIC_BINARY_GLTF) {
                val magicHex = "0x" + Integer.toHexString(magic).uppercase()
                throw IllegalArgumentException("Invalid GLB magic header in '$sourceName': expected 0x46546C67 ('glTF'), found $magicHex")
            }

            val version = buffer.int
            if (version != GLB_SUPPORTED_VERSION) {
                throw IllegalArgumentException("Unsupported glTF version in '$sourceName': found $version, required $GLB_SUPPORTED_VERSION")
            }

            val declaredLength = buffer.int
            if (declaredLength < GLB_HEADER_SIZE) {
                throw IllegalArgumentException("Corrupted GLB header in '$sourceName': declared length ($declaredLength) < 12 bytes")
            }
        } finally {
            buffer.position(originalPos)
        }
    }

    /**
     * Frees native allocations for a [FilamentAsset].
     */
    fun destroyAsset(asset: FilamentAsset) {
        try {
            assetLoader.destroyAsset(asset)
            EngineLogger.d(logTag) { "Destroyed native FilamentAsset" }
        } catch (t: Throwable) {
            EngineLogger.w(logTag, "Error destroying FilamentAsset", t)
        }
    }

    /**
     * Destroys gltfio resource loaders and provider allocations.
     */
    fun destroy() {
        EngineLogger.i(logTag, "Destroying ModelLoader")
        try {
            resourceLoader.destroy()
            assetLoader.destroy()
            ubershaderProvider.destroy()
            modelCache.clear()
        } catch (t: Throwable) {
            EngineLogger.w(logTag, "Error during ModelLoader teardown", t)
        }
    }
}
