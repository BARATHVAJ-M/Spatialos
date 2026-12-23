package com.spatialos.engine.scenegraph.tree

import com.spatialos.engine.core.math.Matrix4f
import com.spatialos.engine.diagnostics.logging.EngineLogger
import java.util.concurrent.ConcurrentHashMap

/**
 * Manages the complete node hierarchy of a 3D model instance.
 *
 * Provides fast O(1) part lookup by name via an internal dictionary and coordinates
 * top-down world transform propagation across all mechanical components.
 *
 * @param rootNode The top-level root node of the assembly.
 */
class SceneNodeTree(
    val rootNode: SceneNode
) {
    private val logTag = "SceneNodeTree"
    private val nodeIndex = ConcurrentHashMap<String, SceneNode>()
    private val cachedNodes = ArrayList<SceneNode>()

    init {
        rebuildIndex()
    }

    /**
     * Finds a scene node by its unique [name] in O(1) time.
     */
    fun findNodeByName(name: String): SceneNode? {
        return nodeIndex[name]
    }

    /**
     * Returns a zero-allocation unmodifiable view of all nodes currently tracked in this tree.
     */
    fun getAllNodes(): List<SceneNode> {
        return cachedNodes
    }

    /**
     * Returns all part names registered in the model assembly.
     */
    fun getPartNames(): List<String> {
        return ArrayList(nodeIndex.keys)
    }

    /**
     * Traverses the tree and updates world transformation matrices for every node,
     * starting from [rootWorldMatrix].
     */
    fun updateTransforms(rootWorldMatrix: Matrix4f = Matrix4f.identity()) {
        rootNode.updateWorldTransforms(rootWorldMatrix)
    }

    /**
     * Re-parents a node identified by [childName] under [newParentName].
     * Returns true if both nodes were found and successfully re-parented.
     */
    fun reparent(childName: String, newParentName: String): Boolean {
        val child = findNodeByName(childName) ?: run {
            EngineLogger.w(logTag, "reparent failed: child node '$childName' not found")
            return false
        }
        val newParent = findNodeByName(newParentName) ?: run {
            EngineLogger.w(logTag, "reparent failed: parent node '$newParentName' not found")
            return false
        }

        child.parent?.removeChild(child)
        newParent.addChild(child)
        rebuildIndex()
        EngineLogger.d(logTag) { "Reparented '$childName' under '$newParentName'" }
        return true
    }

    /**
     * Rebuilds the internal O(1) name lookup index and cached flat node list from the current tree structure.
     */
    fun rebuildIndex() {
        nodeIndex.clear()
        cachedNodes.clear()
        rootNode.collectAllNodes(cachedNodes)
        for (i in cachedNodes.indices) {
            val node = cachedNodes[i]
            nodeIndex[node.name] = node
        }
        EngineLogger.d(logTag) { "Indexed ${nodeIndex.size} scene nodes for model root: ${rootNode.name}" }
    }

    /**
     * Clears all indexed nodes and disconnects the tree.
     */
    fun clear() {
        nodeIndex.clear()
        cachedNodes.clear()
        EngineLogger.d(logTag) { "Cleared SceneNodeTree for root: ${rootNode.name}" }
    }
}
