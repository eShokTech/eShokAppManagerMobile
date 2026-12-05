# eShok App Manager Mobile

Aplicación Android nativa para administrar remotamente eShok App Manager.

## Arquitectura
- Kotlin + Jetpack Compose.
- La PC sigue siendo la autoridad única de licencias, empresas, dispositivos y auditoría.
- La app móvil usa el gateway HTTPS de Tailscale Funnel y el proxy administrativo restringido.
- La API local sigue validando sesión, rol, PIN, reglas de negocio y auditoría.
- El token de sesión se cifra con AES-GCM mediante Android Keystore. El PIN no se persiste.
- No existe una base de datos administrativa paralela en el teléfono.

## Conexión
En el inicio introduce la URL HTTPS pública `*.ts.net`, el usuario administrador y el PIN de seis dígitos. La PC debe permanecer encendida y tener eShok App Manager y Tailscale Funnel activos.

Actualiza el servidor eShok App Manager a una versión que incluya `/api/v1/mobile/admin/{path}`. El gateway solo publica las rutas administrativas expresamente permitidas y reenvía las solicitudes a loopback.

## Módulos
Resumen, catálogo de productos, emisión y consulta de licencias, empresas eShokFix, sucursales y dispositivos, liberación/revocación, renovación, rotación y consulta de claves, solicitudes de registro, auditoría, estado del servidor y cambio de PIN.

## Compilar
Requiere JDK 17 o 21 y Android SDK Platform 36.

```bash
gradle testDebugUnitTest assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions ejecuta las pruebas unitarias y publica el APK como artefacto en cada push a `main`.
