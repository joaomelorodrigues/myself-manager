import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// The Myself Manager Server: the modules' data in spaces, with people and roles, behind OpenID Connect
// (Keycloak). A plain JVM app (Ktor, PostgreSQL), packed by `installDist` into apps/server/Dockerfile.
//
// It builds on its own too, with no Android SDK: apps/server/Dockerfile does, with
// docker.settings.gradle.kts. So it takes what it says to the app (libs/sharelink, plain Kotlin)
// as sources, not as the :sharelink project, whose Android and iOS targets that build can't make.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    application
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
    }
}

sourceSets {
    main {
        kotlin.srcDir("../../libs/sharelink/src/commonMain/kotlin")
        // The exercises an assistant can put in a workout: the app's own catalogue, without its pictures.
        resources.srcDir("../../modules/workout/src/commonMain/composeResources/files/catalog")
        resources.exclude("thumbs/**")
    }
}

application {
    mainClass.set("com.myselfmanager.server.MainKt")
    applicationName = "myself-manager-server"
}

dependencies {
    implementation(libs.serialization.json)
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.cio)
    implementation(libs.ktor.server.auth)
    implementation(libs.ktor.server.auth.jwt)
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.server.status.pages)
    implementation(libs.ktor.server.call.logging)
    implementation(libs.ktor.server.sse)
    implementation(libs.ktor.serialization.json)
    implementation(libs.coroutines.core)
    implementation(libs.postgresql)
    implementation(libs.hikari)
    implementation(libs.flyway.core)
    implementation(libs.flyway.postgresql)
    implementation(libs.logback)
    // The files, in S3 (MinIO): the plain JDK HTTP client, not the SDK's Netty and Apache ones.
    implementation(libs.aws.s3) {
        exclude(group = "software.amazon.awssdk", module = "netty-nio-client")
        exclude(group = "software.amazon.awssdk", module = "apache-client")
    }
    implementation(libs.aws.url.connection.client)

    testImplementation(kotlin("test"))
    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.ktor.client.content.negotiation)
    testImplementation(libs.testcontainers.postgresql)
    testImplementation(libs.coroutines.test)
}

tasks.test {
    useJUnitPlatform()
}
