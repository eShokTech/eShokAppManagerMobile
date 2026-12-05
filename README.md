# eShok App Manager Mobile

Aplicación Android nativa para administrar remotamente eShok App Manager. Kotlin + Jetpack Compose. La PC sigue siendo la autoridad única; el móvil utiliza el gateway HTTPS y las sesiones administrativas existentes.

El token de sesión se cifra con Android Keystore y el PIN nunca se persiste. No existe base de datos administrativa paralela en el teléfono.

Compilación: `gradle assembleDebug`. El APK se publica como artefacto de GitHub Actions en cada push a main.
