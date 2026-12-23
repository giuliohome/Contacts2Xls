// Kotlin è integrato in AGP 9 e org.jetbrains.kotlin.android non va applicato.
// La versione di Kotlin è quella dei due plugin qui sotto.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}
