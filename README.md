# Recetario

[![CI](https://github.com/elLomeli/Recetario/actions/workflows/ci.yml/badge.svg)](https://github.com/elLomeli/Recetario/actions/workflows/ci.yml)
![Kotlin](https://img.shields.io/badge/Kotlin-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white)
![Firebase](https://img.shields.io/badge/Firebase-DD2C00?logo=firebase&logoColor=white)
![Android](https://img.shields.io/badge/Android-11%2B%20(API%2030)-34A853?logo=android&logoColor=white)

Recetario para tablet Android: crea, consulta, edita, busca y organiza tus recetas. Funciona sin conexión, digitaliza recetas impresas o manuscritas con la cuota gratuita de Gemini mediante Firebase AI Logic y respalda todo en tu Google Drive.

## Funciones

- **Digitalización con IA:** escanea una receta impresa o escrita a mano (ML Kit Document Scanner) y Gemini, mediante Firebase AI Logic, la transcribe a una receta editable con ingredientes, cantidades y pasos.
- **Cola de lectura y bandeja «Por revisar»:** los escaneos se procesan en segundo plano con WorkManager y esperan tu revisión antes de guardarse.
- **Recetario físico:** varios libros de recetas con diseño de papel y animación de paso de página.
- **Búsqueda de texto completo** (Room FTS) y organización por categorías.
- **Modo cocina:** pasos grandes y legibles mientras cocinas, con la pantalla encendida.
- **Fotos:** cámara, galería y editor de imagen para cada receta.
- **Respaldo y restauración en Google Drive**, automáticos y sin sobrescribir un respaldo con datos vacíos.
- **Funciona sin conexión** e interfaz adaptable a tableta y teléfono, en horizontal y vertical.

## Tecnologías

| Área | Herramientas |
|---|---|
| Lenguaje e interfaz | Kotlin, Jetpack Compose, Material 3 Adaptive, Navigation Compose, Coil |
| Arquitectura | Capas `core` / `feature`, ViewModel, Coroutines y Flow, inyección de dependencias con Hilt |
| Datos | Room (FTS, migraciones con esquemas exportados), DataStore, kotlinx.serialization |
| APIs y servicios | Firebase AI Logic (Gemini), App Check (Play Integrity), Remote Config, API de Google Drive, ML Kit |
| Trabajo en segundo plano | WorkManager |
| Calidad | Pruebas unitarias, de interfaz (Compose UI Test) y de flujo completo con Hilt; pruebas de migración de Room; Lint |
| Rendimiento y entrega | Baseline Profile, R8 (minificación y reducción de recursos), GitHub Actions, Dependabot |

## Dispositivo objetivo

- Samsung Galaxy Tab S12 Ultra: pantalla de 14.6" (2960x1848), 12 GB de RAM, Android 17 con One UI 9, S Pen.
- Funciona en horizontal y vertical, y se adapta a otros tamaños de pantalla.
- Se instala directamente desde Android Studio, no desde Google Play.

## Requisitos

- Android Studio 2026.2 o posterior.
- JDK 25: Gradle lo descarga automáticamente con el resolvedor Foojay.
- Android SDK 37.

## Compilar

```
./gradlew assembleDebug test lint
```

## Costo

Recetario cuesta $0: Firebase se usa solo en el plan gratuito Spark, sin cuenta de facturación. Si se agota una cuota gratuita, la app te avisa y nada se pierde. Si alguna consola te pide vincular facturación o cambiar al plan Blaze, detente: ningún paso de esta guía lo necesita.

## Configuración local

### Firma de release

La firma se lee de `local.properties` o de variables de entorno con estos nombres; nunca se escribe en los archivos de Gradle ni en el repositorio:

```
RECETARIO_RELEASE_STORE_FILE=.android/recetario-release.jks
RECETARIO_RELEASE_STORE_PASSWORD=...
RECETARIO_RELEASE_KEY_ALIAS=...
RECETARIO_RELEASE_KEY_PASSWORD=...
```

La ruta del keystore puede ser absoluta o relativa a tu carpeta de usuario.

Respalda el keystore y su contraseña fuera del repositorio. Si se pierden, no podrás actualizar la app instalada sin desinstalarla.

Para ver las huellas SHA-1 y SHA-256 de depuración y de release:

```
./gradlew :app:signingReport
```

### google-services.json

Descárgalo de la consola de Firebase y colócalo en `app/google-services.json`. Está en `.gitignore` y nunca se sube al repositorio.

## Firebase en el plan Spark

1. En la [consola de Firebase](https://console.firebase.google.com) crea el proyecto sin Google Analytics y no cambies al plan Blaze.
2. Registra la app Android con el paquete `com.example.recetario` y agrega en la configuración del proyecto las huellas SHA-1 y SHA-256 de depuración y de release.
3. En **AI Logic**, elige **Gemini Developer API**. Firebase guarda la clave de Gemini en sus servidores: no la copies a la app ni al repositorio.
4. En **Remote Config**, crea el parámetro de texto `transcription_model` con el valor del modelo Flash gratuito (la app usa `gemini-3.8-flash` si no hay valor) y publícalo.

### App Check

1. En **App Check > Apps**, registra la app con **Play Integrity** usando la huella SHA-256 de release.
2. En la configuración de Play Integrity, desactiva el requisito de reconocimiento de Play (`PLAY_RECOGNIZED`) y el de licencia (`LICENSED`), porque la app no se distribuye en Google Play, y exige **integridad del dispositivo**.
3. En la consola de Google Cloud del mismo proyecto, habilita **Play Integrity API**. No hace falta vincular Play Console; la cuota predeterminada es de 10,000 solicitudes diarias sin costo.
4. Para compilaciones de depuración, abre la app y busca en Logcat el mensaje `Enter this debug secret into the allow list`. Registra ese valor en **App Check > Apps > Administrar tokens de depuración**. No lo guardes en archivos ni en el repositorio; desinstalar la app genera uno nuevo.
5. El asistente de AI Logic activa la aplicación obligatoria (*enforcement*) de App Check automáticamente, así que registra el token de depuración de cada dispositivo antes de probar una compilación debug.

### Restricción de la clave de API de Firebase

En Google Cloud, en **APIs y servicios > Credenciales**, edita la clave de Android creada por Firebase:

- Restricción de aplicación: apps de Android con el paquete `com.example.recetario` y las huellas SHA-1 de depuración y de release.
- Restricción de API: Firebase AI Logic API, Firebase App Check API, Firebase Installations API y Firebase Remote Config API.

## Respaldo en Google Drive

1. En Google Cloud, habilita **Google Drive API**.
2. En **Google Auth Platform**, configura la pantalla de consentimiento como app externa en modo de prueba y agrega tu cuenta como usuario de prueba.
3. En **Acceso a datos**, agrega solo el alcance `https://www.googleapis.com/auth/drive.file`.
4. En **Clientes**, crea un cliente OAuth de tipo Android para el paquete `com.example.recetario` con la huella SHA-1 de depuración y otro con la de release.

## Integración continua

El flujo de GitHub Actions reconstruye `google-services.json` desde el secreto `GOOGLE_SERVICES_JSON` (el archivo en base64). Crea el secreto tanto en los secretos de Actions como en los de Dependabot para que también compilen sus pull requests.
