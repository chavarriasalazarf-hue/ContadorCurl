pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "ContadorCurl"

// Arquitectura de la Figura 3 / Tabla 4 del informe técnico:
// :core   -> Kotlin puro, sin Android: paquetes, filtro, máquina de estados, calidad y motor de conteo
// :wear   -> app del reloj (Wear OS): adquiere el giroscopio y el acelerómetro y envía los paquetes
// :mobile -> app del teléfono (Android): recibe, verifica, cuenta, muestra y registra las series
include(":core", ":wear", ":mobile")
