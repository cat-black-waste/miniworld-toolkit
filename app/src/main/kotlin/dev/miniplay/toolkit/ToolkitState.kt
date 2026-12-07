package dev.miniplay.toolkit

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.miniplay.toolkit.core.BackendKind
import dev.miniplay.toolkit.core.MiniWorld
import dev.miniplay.toolkit.core.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Stable
class ToolkitState {

    var backend by mutableStateOf(BackendKind.NONE)
    var detecting by mutableStateOf(true)
    var instances by mutableStateOf<List<MiniWorld.Instance>>(emptyList())
    var instance by mutableStateOf<MiniWorld.Instance?>(null)
    var path by mutableStateOf("")
    var entries by mutableStateOf<List<MiniWorld.Entry>>(emptyList())
    var busy by mutableStateOf(false)
    var toast by mutableStateOf<String?>(null)
    var scriptSubDir by mutableStateOf("")
    var editing by mutableStateOf<MiniWorld.Entry?>(null)

    suspend fun detect(prefer: BackendKind = BackendKind.NONE) {
        detecting = true
        val kind = withContext(Dispatchers.IO) { Shell.detect(prefer) }
        Shell.setKind(kind)
        backend = kind
        if (kind != BackendKind.NONE) {
            val found = withContext(Dispatchers.IO) { MiniWorld.instances() }
            instances = found
            if (instance == null) instance = found.firstOrNull()
            if (path.isEmpty()) path = instance?.path ?: ""
        } else {
            instances = emptyList()
        }
        detecting = false
        if (path.isNotEmpty()) load(path)
    }

    suspend fun load(target: String) {
        if (Shell.kind == BackendKind.NONE) return
        busy = true
        val list = withContext(Dispatchers.IO) { MiniWorld.list(target) }
        path = target
        entries = list
        busy = false
    }

    suspend fun enter(entry: MiniWorld.Entry) {
        if (entry.dir) load(entry.fullPath)
    }

    suspend fun up(): Boolean {
        val parent = MiniWorld.parentOf(path) ?: return false
        if (parent.length < instance?.path.orEmpty().length) return false
        load(parent)
        return true
    }

    suspend fun refreshInstances(): List<MiniWorld.Instance> {
        val found = withContext(Dispatchers.IO) { MiniWorld.instances() }
        instances = found
        if (instance == null) instance = found.firstOrNull()
        return found
    }

    fun notify(message: String) {
        toast = message
    }

    fun targetDirForScripts(): String {
        val dir = path.ifEmpty { instance?.path.orEmpty() }
        if (dir.isEmpty()) return ""
        val sub = scriptSubDir.trim().trim('/')
        return if (sub.isEmpty()) dir else "$dir/$sub"
    }
}
