# eShok App Manager Mobile

Aplicación Android nativa y ligera para emitir y consultar licencias desde el servidor central eShok App Manager. Versión 0.1.4.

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

## Módulos móviles
La aplicación móvil es una consola ligera para operar el servidor de licencias desde cualquier lugar:
- **Resumen:** estado general y actividad reciente.
- **Licencias:** buscar, consultar y emitir mediante una pantalla integrada. El formulario móvil comparte productos, perfiles, capacidades, permisos y funciones con la PC; permite emisión predefinida o personalizada, empresa, ID EQ, vigencia y nota de venta. La clave generada se muestra en una pantalla interna con acción para copiar. También permite renovar, revelar o rotar una clave y bloquear/revocar.
- **Ajustes:** comprobar el servidor HTTPS y cambiar el PIN.

La edición del catálogo de productos, la creación y modificación de perfiles, las políticas comerciales, la auditoría completa y la configuración avanzada permanecen en App Manager de escritorio. La app móvil no crea perfiles alternativos ni inventa límites: envía el identificador del perfil seleccionado y el servidor aplica su configuración firmada.

La PC sigue siendo la autoridad única de licencias, sucursales, dispositivos y auditoría. El móvil es un cliente remoto ligero, no una segunda consola administrativa.

## Compilar
Requiere JDK 17 o 21 y Android SDK Platform 36.

```bash
gradle testDebugUnitTest assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions ejecuta las pruebas unitarias y publica el APK como artefacto en cada push a `main`.
