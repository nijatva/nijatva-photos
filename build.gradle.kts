// Top-level build file for Zoho Photos.
plugins {
    id("com.android.application") version "8.5.2" apply false
    id("org.jetbrains.kotlin.android") version "2.0.20" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.20" apply false
    id("com.google.devtools.ksp") version "2.0.20-1.0.25" apply false
    // nijatva-guard: "no Google Play Services, no Firebase, no ads" as a build failure.
    id("in.nijatva.guard") version "0.1.2" apply false
}
