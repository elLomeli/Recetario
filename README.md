# Recetario

Recetario para tablet Android: crea, consulta, edita, busca y organiza tus recetas. Funciona sin conexión, digitaliza recetas impresas o manuscritas con la cuota gratuita de Gemini mediante Firebase AI Logic y respalda todo en tu Google Drive.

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

Recetario cuesta $0: Firebase se usa solo en el plan gratuito Spark, sin cuenta de facturación. Si se agota una cuota gratuita, la app te avisa y nada se pierde.
