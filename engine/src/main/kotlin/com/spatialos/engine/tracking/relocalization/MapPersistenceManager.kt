package com.spatialos.engine.tracking.relocalization

import com.spatialos.engine.core.error.EngineError
import com.spatialos.engine.core.error.EngineResult
import com.spatialos.engine.core.math.Pose
import com.spatialos.engine.core.math.Quaternionf
import com.spatialos.engine.core.math.Vector3f
import com.spatialos.engine.diagnostics.logging.EngineLogger
import com.spatialos.engine.tracking.anchors.SpatialAnchor
import java.io.File
import java.io.FileOutputStream
import org.json.JSONArray
import org.json.JSONObject

/**
 * Manages serialization and deserialization of spatial anchor graphs to local encrypted app storage.
 * Provides the persistent spatial coordinate bridge across cold restarts and future smart glasses relocalization.
 */
class MapPersistenceManager(private val storageDir: File) {

    private val logTag = "MapPersistence"

    @Volatile
    private var currentState = RelocalizationState.UNINITIALIZED

    init {
        if (!storageDir.exists()) {
            storageDir.mkdirs()
        }
    }

    /**
     * Serializes an active list of [anchors] into a persistent JSON graph file.
     */
    fun saveAnchorGraph(fileName: String, anchors: List<SpatialAnchor>): EngineResult<Unit> {
        return try {
            val root = JSONObject()
            root.put("version", 1)
            root.put("timestampNs", System.nanoTime())

            val array = JSONArray()
            for (anchor in anchors) {
                val obj = JSONObject()
                obj.put("id", anchor.id)
                obj.put("tx", anchor.worldPose.translation.x.toDouble())
                obj.put("ty", anchor.worldPose.translation.y.toDouble())
                obj.put("tz", anchor.worldPose.translation.z.toDouble())
                obj.put("qx", anchor.worldPose.rotation.x.toDouble())
                obj.put("qy", anchor.worldPose.rotation.y.toDouble())
                obj.put("qz", anchor.worldPose.rotation.z.toDouble())
                obj.put("qw", anchor.worldPose.rotation.w.toDouble())
                obj.put("creationTimestampNs", anchor.creationTimestampNs)
                array.put(obj)
            }
            root.put("anchors", array)

            val targetFile = File(storageDir, fileName)
            val tempFile = File(storageDir, "$fileName.tmp")

            FileOutputStream(tempFile).use { fos ->
                fos.write(root.toString(2).toByteArray(Charsets.UTF_8))
                fos.flush()
            }

            if (tempFile.renameTo(targetFile) || (targetFile.delete() && tempFile.renameTo(targetFile))) {
                EngineLogger.i(logTag, "Successfully saved ${anchors.size} spatial anchors to $fileName")
                EngineResult.success(Unit)
            } else {
                EngineLogger.e(logTag, "Failed to atomically rename anchor persistence file")
                EngineResult.failure(
                    EngineError.AnchorCreationFailed("Failed to atomically rename anchor persistence file")
                )
            }
        } catch (t: Throwable) {
            EngineLogger.e(logTag, "Failed to persist anchor graph to $fileName", t)
            EngineResult.failure(
                EngineError.AnchorCreationFailed(t.message ?: "Failed to persist anchor graph", t)
            )
        }
    }

    /**
     * Loads a persisted spatial anchor graph from [fileName], returning anchor IDs and 6-DoF poses.
     */
    fun loadAnchorGraph(fileName: String): EngineResult<List<Pair<String, Pose>>> {
        val file = File(storageDir, fileName)
        if (!file.exists()) {
            return EngineResult.failure(
                EngineError.AnchorCreationFailed("Anchor map file '$fileName' does not exist")
            )
        }

        currentState = RelocalizationState.SEARCHING

        return try {
            val content = file.readText(Charsets.UTF_8)
            val root = JSONObject(content)
            val array = root.getJSONArray("anchors")

            val resultList = ArrayList<Pair<String, Pose>>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val id = obj.getString("id")
                val tx = obj.getDouble("tx").toFloat()
                val ty = obj.getDouble("ty").toFloat()
                val tz = obj.getDouble("tz").toFloat()
                val qx = obj.getDouble("qx").toFloat()
                val qy = obj.getDouble("qy").toFloat()
                val qz = obj.getDouble("qz").toFloat()
                val qw = obj.getDouble("qw").toFloat()

                val pose = Pose(
                    translation = Vector3f(tx, ty, tz),
                    rotation = Quaternionf(qx, qy, qz, qw)
                )
                resultList.add(Pair(id, pose))
            }

            currentState = RelocalizationState.LOCALIZED
            EngineLogger.i(logTag, "Successfully loaded ${resultList.size} anchors from $fileName")
            EngineResult.success(resultList)
        } catch (t: Throwable) {
            currentState = RelocalizationState.FAILED
            EngineLogger.e(logTag, "Failed to load anchor map from $fileName", t)
            EngineResult.failure(
                EngineError.AnchorCreationFailed(t.message ?: "Failed to load anchor map", t)
            )
        }
    }

    /**
     * Deletes a stored map file from disk.
     */
    fun deleteMap(fileName: String): Boolean {
        val file = File(storageDir, fileName)
        return if (file.exists()) file.delete() else false
    }

    /**
     * Returns the active spatial relocalization state.
     */
    fun getRelocalizationState(): RelocalizationState = currentState
}
