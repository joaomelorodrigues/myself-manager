// What the tests of :core and of every module share: a fake Myself Manager Server, an in-memory file
// system, a health store, and stand-in modules for the skeleton's tests.
plugins {
    id("myselfmanager.module")
}

kotlin {
    sourceSets.commonMain.dependencies {
        api(kotlin("test"))
        api(libs.coroutines.test)
        api(libs.ktor.client.mock)
        api(libs.okio.fakefilesystem)
    }
}
