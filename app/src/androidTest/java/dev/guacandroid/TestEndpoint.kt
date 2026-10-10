package dev.guacandroid

/** Instrumentation only. Public app code contains no fixture server or credentials. */
object TestEndpoint {
    val base: String get() = androidx.test.platform.app.InstrumentationRegistry.getArguments()
        .getString("fixtureBase", "http://10.0.2.2:8786/")
}
