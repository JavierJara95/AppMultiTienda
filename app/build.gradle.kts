import org.gradle.testing.jacoco.tasks.JacocoReport
import org.gradle.testing.jacoco.tasks.JacocoCoverageVerification

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    id("jacoco")
}

android {
    namespace = "com.duoc.appmultitienda"
    compileSdk {
        version = release(37)
    }

    val apiUrl = providers.gradleProperty("MULTITIENDA_API_URL").orElse("https://appmultitienda.onrender.com/").get()
    defaultConfig {
        buildConfigField("String", "API_URL", "\"$apiUrl\"")
        applicationId = "com.duoc.appmultitienda"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    val rutaFirma = providers.environmentVariable("MULTITIENDA_SIGN_STORE").orNull
    val claveFirma = providers.environmentVariable("MULTITIENDA_SIGN_STORE_PASSWORD").orNull
    val aliasFirma = providers.environmentVariable("MULTITIENDA_SIGN_ALIAS").orNull
    val claveAlias = providers.environmentVariable("MULTITIENDA_SIGN_KEY_PASSWORD").orNull
    val firmaLista = listOf(rutaFirma, claveFirma, aliasFirma, claveAlias).all { !it.isNullOrBlank() }
    if (firmaLista) {
        signingConfigs.create("entrega") {
            storeFile = rootProject.file(rutaFirma!!)
            storePassword = claveFirma
            keyAlias = aliasFirma
            keyPassword = claveAlias
        }
    }
    buildTypes {
        debug { enableUnitTestCoverage = true }
        release {
            if (firmaLista) signingConfig = signingConfigs.getByName("entrega")
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    // Room es el almacenamiento principal de la sesion (SQLite + DAO).
    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")

    // SOLO para importar y eliminar una vez los tokens cifrados de versiones previas.
    // Los tokens nuevos se guardan exclusivamente en Room.
    implementation("androidx.datastore:datastore-preferences:1.1.7")
    testImplementation("io.mockk:mockk:1.13.13")
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    implementation("androidx.navigation:navigation-compose:2.9.5")
    implementation("androidx.compose.material3:material3-window-size-class")
    implementation("com.google.code.gson:gson:2.13.2")
    implementation("androidx.activity:activity-ktx:1.11.0")
    // Esteban: lector CameraX + ML Kit y pruebas Kotlin
    implementation("androidx.camera:camera-core:1.6.2")
    implementation("androidx.camera:camera-camera2:1.6.2")
    implementation("androidx.camera:camera-lifecycle:1.6.2")
    implementation("androidx.camera:camera-view:1.6.2")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")


    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // ViewModel para Jetpack Compose (incluye viewModel() y collectAsStateWithLifecycle)
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")

    // ViewModel KTX para operaciones asíncronas y corrutinas en ViewModel
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.11.0")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation(kotlin("test"))
}

// Cobertura del código lógico completo, no solamente los validadores que ya tienen tests.
// El informe no declara cumplimiento: el umbral se comprueba por separado.
val carpetasLogica = listOf(
    "**/core/data/**", "**/core/navigation/**", "**/core/validation/**", "**/core/viewmodel/**",
    "**/gestion/validation/**", "**/gestion/viewmodel/**", "**/gestion/repository/**", "**/gestion/export/**", "**/gestion/model/CsvExportador*",
    "**/operador/validation/**", "**/operador/viewmodel/**"
)
val clasesLogica = files(
    layout.buildDirectory.dir("tmp/kotlin-classes/debug"),
    layout.buildDirectory.dir("intermediates/built_in_kotlinc/debug/compileDebugKotlin/classes"),
    layout.buildDirectory.dir("intermediates/javac/debug/compileDebugJavaWithJavac/classes")
).asFileTree.matching {
    include(carpetasLogica)
    // Room genera estas implementaciones automáticamente mediante KSP: no son lógica escrita por el equipo.
    // SesionRoomDatabase.kt y SesionDao.kt (clases fuente) NO se excluyen.
    exclude("**/*Test*.*", "**/R.class", "**/R$*.class", "**/BuildConfig.*")
    exclude("**/SesionDao_Impl*.class", "**/SesionRoomDatabase_Impl*.class")
}
val datosCobertura = fileTree(layout.buildDirectory) {
    include("outputs/unit_test_code_coverage/debugUnitTest/*.exec", "jacoco/testDebugUnitTest.exec", "**/testDebugUnitTest.exec")
}
tasks.register<JacocoReport>("jacocoTestReport") {
    dependsOn("testDebugUnitTest")
    sourceDirectories.setFrom(files("src/main/java"))
    classDirectories.setFrom(clasesLogica)
    executionData.setFrom(datosCobertura)
    reports { html.required.set(true); xml.required.set(true) }
    doFirst {
        check(clasesLogica.files.any { it.extension == "class" }) { "No se encontraron clases lógicas compiladas; revisa las rutas de AGP." }
        check(datosCobertura.files.isNotEmpty()) { "No se encontró el archivo de ejecución JaCoCo." }
    }
}
tasks.register<JacocoCoverageVerification>("verificarCoberturaLogica") {
    dependsOn("jacocoTestReport")
    classDirectories.setFrom(clasesLogica)
    executionData.setFrom(datosCobertura)
    violationRules {
        rule { limit { counter = "LINE"; value = "COVEREDRATIO"; minimum = "0.80".toBigDecimal() } }
    }
}

// Los esquemas se guardan para preparar futuras migraciones de version de Room.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}
