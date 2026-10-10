package dev.guacandroid

import org.junit.Assert.*
import org.junit.Test

class ConnectionBrowserTest {
    @Test fun combinesSourcesWithoutLosingGroupsOrDuplicateIdentifiers() {
        val first=RemoteConnection("a","1","Desktop","rdp")
        val second=RemoteConnection("b","1","Desktop","vnc")
        val nested=ConnectionFolder("a","folder","Work",emptyList(),listOf(first))
        val roots=listOf(ConnectionFolder("a","ROOT","ROOT",listOf(nested),listOf(first)),ConnectionFolder("empty","ROOT","ROOT",emptyList(),emptyList()),ConnectionFolder("b","ROOT","ROOT",emptyList(),listOf(second)))
        val visible=ConnectionBrowser.visibleRoots(roots)
        assertEquals(listOf("a","b"),visible.map{it.source})
        assertEquals(listOf(nested),visible.flatMap{it.groups})
        assertEquals(listOf(first,second),visible.flatMap{it.connections})
        val siblings=visible.flatMap{it.connections}.map{it.name to it.source}
        assertEquals(" · Library 2",ConnectionBrowser.disambiguation("Desktop","b",siblings,visible))
        assertEquals("",ConnectionBrowser.disambiguation("Work","a",listOf("Work" to "a"),visible))
    }
}
