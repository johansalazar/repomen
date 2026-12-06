# Repomen – Reporte de accidentes con Android y Google Cloud

Estudio de caso de la asignatura *Plataformas de Desarrollo de Software* (UNIMINUTO, Especialización en Desarrollo de Software, NRC 1383).

**Autor:** Johan Iván Salazar Santana

Repomen es una aplicación Android para registrar un accidente: un formulario simple y cuatro fotografías
(las dos primeras obligatorias, las dos últimas opcionales; cada una con la cámara o desde la galería).
Los datos se guardan en Google Cloud mediante un CRUD.

```
App Repomen (Kotlin + Compose) ──HTTPS + X-Api-Key──▶ Cloud Run (API .NET 8) ──▶ Firestore  (formulario)
                                                                              └──▶ Cloud Storage (fotos)
```

## Enlaces

- **Swagger (API en Google Cloud):** https://reportes-api-349070679409.southamerica-east1.run.app/ — botón *Authorize* para escribir la llave de la API (se entrega por separado); `/health` no la necesita.
- **Repositorio:** https://github.com/johansalazar/repomen

## Pantallas de la app

1. **Enrolamiento**: una sola vez por dispositivo (nombre, documento, teléfono y PIN de 4 dígitos).
2. **Ingreso**: entra con el PIN.
3. **Lista de reportes**: muestra los del documento enrolado. **Eliminar** solo se habilita a los 30 días de creado el reporte (la API también lo exige y responde 409 antes de ese plazo; configurable con `DIAS_MIN_ELIMINAR`).
4. **Nuevo reporte**: formulario y cuatro fotos.
5. **Editar reporte**: mismo formulario con los datos precargados.

Las capturas están en [`evidencia/capturas`](evidencia/capturas).

## Contenido

| Carpeta | Qué contiene |
|---|---|
| `docs/` | Documento Word del estudio de caso, con la guía paso a paso (servicios de Google Cloud y app Android) |
| `backend/` | API REST en .NET 8 (CRUD `/api/reportes`) y `Dockerfile` |
| `android/` | Aplicación Android (Kotlin + Jetpack Compose) |
| `evidencia/` | Capturas de pantalla y salida de la API |
| `backend.zip` | Código del backend empaquetado para subirlo a Cloud Shell |

## Probar la API en local

Requiere el SDK de .NET 8 (`global.json` fija la versión 8.0.319).

```bash
cd backend
dotnet run          # http://localhost:5000  (Swagger en la raíz)
```

Sin las variables `GCP_PROJECT` y `BUCKET` usa memoria y disco. Con ellas usa Firestore y Cloud Storage.
Si se define `API_KEY`, toda llamada a `/api` debe llevar la cabecera `X-Api-Key`.

## Compilar la app

Requiere Android Studio (o JDK 17 + Android SDK) y Gradle 9.x.

1. Cree `android/local.properties` (el archivo **no se sube a git**):

   ```properties
   sdk.dir=RUTA_DEL_ANDROID_SDK
   API_URL=https://TU-SERVICIO.run.app
   API_KEY=TU_LLAVE
   ```

2. Compile:

   ```bash
   cd android
   gradle assembleDebug     # app/build/outputs/apk/debug/app-debug.apk
   ```

No se publica un APK ya compilado porque incluiría la llave de la API.

## Crear los servicios en Google Cloud

Los pasos completos, con los comandos de `gcloud` para Cloud Shell, están en el apartado «Paso a paso: crear los servicios en Google Cloud» del documento de `docs/`.

## Limitaciones conocidas

- El filtro por documento se aplica en la app, no en el servidor (la regla de 30 días sí se valida en la API).
- La llave de la API viaja dentro del APK; para uso real hace falta autenticación de usuarios.
- En la app, el caso «Eliminar habilitado tras 30 días» no se pudo probar por falta de reportes con esa antigüedad (en la API se probó con `DIAS_MIN_ELIMINAR=0`).
