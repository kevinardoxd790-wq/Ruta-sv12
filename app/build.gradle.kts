import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.aistudio.rutasv.kxmpzq"
    minSdk = 24
    targetSdk = 36
    versionCode = 20
    versionName = "1.20"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
    isCoreLibraryDesugaringEnabled = true
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  androidResources {
    noCompress += listOf("map", "zip", "gh", "dat")
  }
  packaging {
    resources {
      excludes += listOf(
        "META-INF/DEPENDENCIES",
        "META-INF/LICENSE",
        "META-INF/LICENSE.md",
        "META-INF/LICENSE.txt",
        "META-INF/NOTICE",
        "META-INF/NOTICE.md",
        "META-INF/NOTICE.txt"
      )
      pickFirsts += listOf("META-INF/versions/9/OSGI-INF/MANIFEST.MF")
    }
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

val ghBuilder by configurations.creating

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  coreLibraryDesugaring(libs.desugar.jdk.libs)
  implementation(platform(libs.androidx.compose.bom))
  // implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  // Replaced material-icons-extended (44MB DEX bloat) with lightweight AppIcons
  // implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.car.app)
  implementation(libs.androidx.car.app.projected)
  // implementation(libs.coil.compose)
  // implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  // Uncomment to use Firestore:
  // implementation(libs.firebase.firestore)

  // Uncomment ALL FOUR of the following dependencies together to use Firebase Auth and Google
  // Sign-In via Credential Manager:
  // implementation(libs.firebase.auth)
  // implementation(libs.androidx.credentials)
  // implementation(libs.androidx.credentials.play.services)
  // implementation(libs.googleid)
  // implementation(libs.firebase.appcheck.recaptcha)
  // implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.kotlinx.serialization.json)
  // implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  // implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  // implementation(libs.retrofit)

  // Offline Map (Mapsforge) & Offline Routing (GraphHopper)
  implementation(libs.mapsforge.core)
  implementation(libs.mapsforge.map)
  implementation(libs.mapsforge.map.android)
  implementation(libs.mapsforge.map.reader)
  implementation(libs.mapsforge.themes)
  implementation(libs.graphhopper.core) {
    exclude(group = "com.google.protobuf", module = "protobuf-java")
    exclude(group = "org.openstreetmap.osmosis", module = "osmosis-osm-binary")
    exclude(group = "org.apache.xmlgraphics", module = "xmlgraphics-commons")
    exclude(group = "org.slf4j", module = "slf4j-log4j12")
    exclude(group = "log4j", module = "log4j")
    exclude(group = "org.codehaus.janino", module = "janino")
    exclude(group = "org.codehaus.janino", module = "commons-compiler")
    exclude(group = "com.fasterxml.woodstox", module = "woodstox-core")
    exclude(group = "org.codehaus.woodstox", module = "stax2-api")
    exclude(group = "com.fasterxml.jackson.module", module = "jackson-module-jaxb-annotations")
  }
  implementation(libs.slf4j.api)
  implementation(libs.slf4j.android)

  ghBuilder(libs.graphhopper.core)
  ghBuilder(libs.slf4j.simple)

  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  testImplementation(libs.androidx.car.app.testing)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}

tasks.register("prepareElSalvadorOfflineData") {
  group = "offline-map"
  description = "Downloads El Salvador Mapsforge map and builds GraphHopper offline routing graph into assets."

  val assetsDir = file("src/main/assets")
  val tmpDir = layout.buildDirectory.dir("tmp/osm").get().asFile
  val builderJava = rootProject.file("tools/GhGraphBuilder.java")
  val cpProvider = providers.provider { ghBuilder.files.joinToString(File.pathSeparator) { it.absolutePath } }

  doLast {
    assetsDir.mkdirs()
    tmpDir.mkdirs()

    val builderClasses = File(tmpDir, "gh-builder-classes")
    builderClasses.mkdirs()
    val cp = cpProvider.get()

    val javacProc = ProcessBuilder(
      "javac", "-cp", cp, "-d", builderClasses.absolutePath, builderJava.absolutePath
    ).redirectErrorStream(true).start()
    val javacOut = javacProc.inputStream.bufferedReader().readText()
    if (javacOut.isNotBlank()) logger.lifecycle(javacOut)
    if (javacProc.waitFor() != 0) {
      throw GradleException("Failed to compile GhGraphBuilder.java:\n$javacOut")
    }

    val runCp = builderClasses.absolutePath + File.pathSeparator + cp
    val javaProc = ProcessBuilder(
      "java", "-Xmx2g", "-cp", runCp, "GhGraphBuilder",
      assetsDir.absolutePath, tmpDir.absolutePath
    ).redirectErrorStream(true).start()
    val javaOut = javaProc.inputStream.bufferedReader().readText()
    if (javaOut.isNotBlank()) logger.lifecycle(javaOut)
    if (javaProc.waitFor() != 0) {
      throw GradleException("Failed to prepare El Salvador offline map & routing data:\n$javaOut")
    }
  }
}
