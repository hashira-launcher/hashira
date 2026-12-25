<p align="center">
  <img src="docs/logo.png" width="120" alt="hashira logo">
</p>

# hashira 柱

[English](README.md) · **Español** · [日本語](README.ja.md)

Un launcher de Android minimalista hecho para GrapheneOS. Kotlin y Jetpack Compose, sin analítica ni servicios de Google. Versión 0.0.9.

## Capturas de pantalla

<p align="center">
  <img src="docs/screenshots/home.png" width="260" alt="Pantalla de inicio">
  <img src="docs/screenshots/app-list.png" width="260" alt="Lista completa A–Z">
  <img src="docs/screenshots/settings.png" width="260" alt="Ajustes">
</p>

Los iconos de las capturas son de [Arcticons](https://github.com/Arcticons-Team/Arcticons) (CC BY-SA 4.0). hashira no incluye ningún icon pack.

## Características

- Pantalla de inicio con una columna de apps favoritas, lista completa A–Z con búsqueda y apps frecuentes
- Icon packs (`appfilter.xml` de ADW, Nova y Apex), apps ocultas protegidas con huella o PIN
- Compatible con Espacio privado y perfil de trabajo
- Pronóstico del clima opcional (Open-Meteo), puntos de notificación y doble toque para bloquear la pantalla
- Complementos: pequeños archivos JSON, fáciles de escribir, que muestran un indicador o un valor: si tu VPN está activa, si tu sitio o servidor responde, el precio del Bitcoin ([guía](docs/addons.es.md))
- Interfaz en inglés, español y japonés

Requiere Android 13 o superior (minSdk 33).

## Requisitos

- Linux x86_64 (los ejemplos de abajo son para Arch Linux)
- JDK 17 o superior
- Android SDK con la plataforma 37 y build-tools 36.0.0
- git

## Preparar el entorno (Arch Linux)

```sh
sudo pacman -S --needed jdk17-openjdk git unzip android-tools
```

Si tienes varios JDK instalados, elige uno (17 o superior) con `archlinux-java status` y `sudo archlinux-java set <nombre>`.

Instala las herramientas de línea de comandos del Android SDK. Descarga el zip de Linux "Command line tools only" desde <https://developer.android.com/studio#command-tools> y luego:

```sh
mkdir -p ~/Android/Sdk/cmdline-tools
unzip commandlinetools-linux-*_latest.zip -d ~/Android/Sdk/cmdline-tools
mv ~/Android/Sdk/cmdline-tools/cmdline-tools ~/Android/Sdk/cmdline-tools/latest

export ANDROID_HOME="$HOME/Android/Sdk"
export PATH="$PATH:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools"

sdkmanager --licenses
sdkmanager "platform-tools" "platforms;android-37.0" "build-tools;36.0.0"
```

Agrega las dos líneas `export` a tu perfil de shell (`~/.bashrc` o `~/.zshrc`) para conservarlas. Gradle también descarga los componentes del SDK que falten una vez aceptadas las licencias.

## Compilar

```sh
git clone https://github.com/hashira-launcher/hashira.git
cd hashira
./gradlew assembleDebug
```

El APK queda en `app/build/outputs/apk/debug/app-debug.apk`. Las compilaciones debug son bastante más lentas que las release, así que usa una release para el uso diario. La compilación debug se instala al lado de la app release como `com.hashira.launcher.debug`, así que nunca la reemplaza.

## Compilación release

Las versiones release se firman con tu propia clave. La clave nunca se guarda en el repositorio.

### 1. Crear un keystore (una sola vez)

Guárdalo fuera del repositorio y haz una copia de seguridad. Si lo pierdes, no podrás publicar actualizaciones que se instalen sobre la versión anterior.

```sh
mkdir -p ~/.keystores
keytool -genkeypair -v -keystore ~/.keystores/hashira-release.jks \
  -alias hashira -keyalg RSA -keysize 4096 -validity 10000
```

### 2. Indicar dónde está

Opción A, un archivo `keystore.properties` (está en `.gitignore`):

```sh
cp keystore.properties.example keystore.properties
chmod 600 keystore.properties
# edítalo: ruta absoluta en storeFile, contraseñas y alias
```

Con el keystore PKCS12 por defecto, `keyPassword` debe ser igual a `storePassword`.

Opción B, variables de entorno (tienen prioridad sobre el archivo):

```sh
export HASHIRA_KEYSTORE_FILE=/home/tu-usuario/.keystores/hashira-release.jks
export HASHIRA_KEYSTORE_PASSWORD=...
export HASHIRA_KEY_ALIAS=hashira
export HASHIRA_KEY_PASSWORD=...
```

### 3. Ejecutar el script de release

```sh
./release.sh
```

Revisa tu configuración, compila el APK firmado, verifica la firma, genera un checksum y crea una etiqueta git local. La versión sale de `hashira.versionName` en `gradle.properties`.

```
dist/hashira-0.0.9.apk
dist/hashira-0.0.9.apk.sha256
```

Usa `./release.sh --no-tag` para omitir la etiqueta git. Sube la etiqueta con `git push origin v0.0.9` y adjunta los dos archivos a un release de GitHub.

Sin configuración de firma, `./gradlew assembleRelease` funciona igual pero produce un APK sin firmar que Android no instalará.

### Verificar un release descargado

```sh
sha256sum -c hashira-0.0.9.apk.sha256
apksigner verify --print-certs hashira-0.0.9.apk
```

Los releases oficiales están firmados con este certificado (SHA-256):

```
FF:77:86:BC:E0:D9:12:7A:63:FF:24:13:73:08:39:52:9C:CF:80:3C:F8:7D:17:02:B7:09:DD:BC:E7:3C:0F:F4
```

Una compilación firmada con otra clave no se puede instalar encima de un release oficial (ni al revés), así que instala los releases oficiales solo desde este repositorio.

## Instalar

```sh
adb install -r dist/hashira-0.0.9.apk
```

O copia el APK al teléfono y ábrelo desde un gestor de archivos. Después elige hashira como app de inicio: Ajustes → Apps → Apps predeterminadas → App de inicio.

Las actualizaciones deben estar firmadas con la misma clave que la versión instalada.

## Privacidad y permisos

| Permiso | Para qué se usa |
| --- | --- |
| `INTERNET` | Pronóstico del clima de Open-Meteo, solo si lo activas, y los sitios que declaren los complementos que apruebes. Puedes revocarlo en los ajustes de Android y el launcher sigue funcionando. |
| `ACCESS_COARSE_LOCATION` | Ubicación aproximada para el clima, se pide solo si eliges "Ubicación del teléfono". |
| `ACCESS_HIDDEN_PROFILES` | Mostrar el Espacio privado (Android 15+), solo cuando hashira es el launcher predeterminado. |
| `USE_BIOMETRIC` | Huella o PIN para abrir la lista de apps ocultas. |
| `ACCESS_NETWORK_STATE` | Complementos que comprueban si hay Wi-Fi, datos móviles o una VPN activa. |
| `MODIFY_AUDIO_SETTINGS` | Solo para complementos que cambian el volumen multimedia. Permiso normal, sin aviso. |
| `POST_NOTIFICATIONS` | Solo cuando un complemento que apruebas pide avisarte; se solicita en ese momento. |
| `net.dinglisch.android.tasker.PERMISSION_RUN_TASKS` | Opcional: permite que el toque de un complemento le pida a Tasker ejecutar una tarea. Quítalo del manifiesto si no usas Tasker. |

Dos componentes opcionales necesitan tu aprobación extra en los ajustes de Android: un administrador de dispositivo que solo puede bloquear la pantalla (doble toque para bloquear; Android impide desinstalar la app mientras está activo) y el acceso a notificaciones para los puntos de notificación (solo nombres de paquete, nunca el contenido).

## Estructura del proyecto

```
app/src/main/java/com/hashira/launcher/   código Kotlin (ui, data, icons, weather)
app/src/main/res/                         recursos y traducciones (en, es, ja)
gradle/libs.versions.toml                 versiones de dependencias y plugins
gradle.properties                         versión de la app (hashira.versionName / versionCode)
release.sh                                compilación release firmada
```

## Licencia

MIT, ver [LICENSE](LICENSE).
