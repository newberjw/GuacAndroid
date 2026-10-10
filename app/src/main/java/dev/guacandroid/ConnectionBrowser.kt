package dev.guacandroid

/** Removes only technical source-root navigation. Nested folders and identity stay unchanged. */
object ConnectionBrowser {
    private fun hasConnections(folder:ConnectionFolder):Boolean=folder.connections.isNotEmpty()||folder.groups.any(::hasConnections)
    fun visibleRoots(roots:List<ConnectionFolder>)=roots.filter(::hasConnections)
    fun disambiguation(name:String,source:String,siblings:List<Pair<String,String>>,roots:List<ConnectionFolder>):String {
        if(siblings.filter{it.first==name}.map{it.second}.distinct().size<2)return ""
        return " · Library ${roots.indexOfFirst{it.source==source}+1}"
    }
}
