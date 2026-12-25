# Complementos de hashira

[English](addons.md) · **Español** · [日本語](addons.ja.md)

Un complemento es un pequeño archivo JSON que **comprueba algo** y muestra un indicador en la pantalla de inicio: un punto de color, un emoji, un valor. ¿Mi VPN está activa? ¿Mi sitio web responde? ¿Mi servidor casero está funcionando? ¿Cuánto vale el Bitcoin?

Un complemento son solo datos. **No puede ejecutar código**: hashira lee un valor, lo compara y lo dibuja.

## Tu primer complemento en dos minutos

1. Abre Ajustes → Complementos → **Escribir o pegar un complemento**. El cuadro ya trae un ejemplo que funciona.
2. Toca **Comprobar**. hashira te avisa si algo está mal, con el nombre exacto del problema. Luego te muestra lo que hará el complemento, y no se instala nada hasta que toques **Agregar**.
3. Aparece un punto bajo el encabezado: verde si hay una VPN activa, rojo si no.

Ese ejemplo usa la fuente `network`, así que no necesita internet. Todo lo que sigue se construye sobre él.

¿Prefieres no escribir nada? **Ver complementos ya hechos** trae las recetas de abajo y algunas más. Toca una para ver lo que hace y luego agrégala.

## Constrúyelo paso a paso

Empieza con el complemento más pequeño que haga algo. Agrega una pieza a la vez y usa **Comprobar** después de cada cambio.

**Paso 1: de dónde sale el valor.** Solo `name` y `source` son obligatorios.

```json
{ "name": "Mi chequeo", "source": { "type": "network" } }
```

**Paso 2: qué mostrar.** `show.label` es el texto junto al punto. `ok_when` decide cuándo el punto es verde.

```json
{
  "name": "Mi chequeo",
  "source": { "type": "network" },
  "show": { "label": "VPN", "ok_when": { "field": "vpn", "equals": true } }
}
```

**Paso 3: mira qué valores puedes usar.** Toca el complemento en Ajustes (o mantén pulsado su indicador). Abajo, **Valores que lee** lista cada nombre y valor que encontró, por ejemplo `vpn = true`. Esos son los nombres que puedes usar en `field` y `text_field`. Es la forma más rápida de escribir un complemento para cualquier API web.

**Paso 4: mostrar un valor y no solo un color.** `text_field` muestra un valor junto a la etiqueta. Sin `ok_when`, el indicador no tiene estado bueno o malo, solo muestra el valor.

**Paso 5: hazlo tuyo.** Agrega un emoji con `icon`, da formato a los números con `format`, elige qué hace un toque con `on_tap` y pide una notificación con `notify`. Todo se explica más abajo.

Si el punto está gris, no se pudo hacer la comprobación. Abre los detalles del complemento: **Último problema** dice por qué (sin red, la API respondió con un error, no se encontró un campo...).

## Recetas

Copia cualquiera en **Escribir o pegar un complemento**. También están en [`examples/addons`](../examples/addons).

### ¿Mi tráfico pasa por Mullvad?

```json
{
  "name": "Mullvad",
  "hosts": ["am.i.mullvad.net"],
  "source": { "type": "http_json", "url": "https://am.i.mullvad.net/json" },
  "show": {
    "label": "VPN",
    "text_field": "country",
    "ok_when": { "field": "mullvad_exit_ip", "equals": true }
  },
  "on_tap": { "type": "open_settings", "panel": "vpn" },
  "notify": { "when": "bad", "title": "Mullvad", "text": "Tu tráfico no pasa por Mullvad" }
}
```

### ¿Mi sitio web responde? (y qué tan rápido)

`http_status` solo pide el estado HTTP y mide el tiempo. Nunca lee la página.

```json
{
  "name": "Mi sitio",
  "hosts": ["example.com"],
  "every_minutes": 5,
  "source": { "type": "http_status", "url": "https://example.com/" },
  "show": {
    "label": "Sitio",
    "icon": "🌐",
    "style": "both",
    "text_field": "ms",
    "format": { "suffix": " ms" },
    "ok_when": { "field": "up", "equals": true }
  },
  "notify": { "when": "bad", "text": "El sitio está caído" }
}
```

### ¿Mi servidor casero está funcionando?

`tcp` abre una conexión a un puerto y la cierra enseguida, así que sirve para comprobar cualquier servicio (aquí el 2283, por ejemplo Immich). El host también debe estar en `hosts`.

```json
{
  "name": "Servidor casero",
  "hosts": ["192.168.1.20"],
  "source": { "type": "tcp", "host": "192.168.1.20", "port": 2283 },
  "show": { "label": "Servidor", "icon": "🖥️", "ok_when": { "field": "up", "equals": true } },
  "notify": { "when": "change", "text": "El servidor casero cambió de estado" }
}
```

### El precio del Bitcoin, con una flecha cuando se mueve

Un valor sin `ok_when`. `format` escribe `$76,975` y `trend` agrega ▲ o ▼ según la dirección del último cambio.

```json
{
  "name": "Bitcoin",
  "hosts": ["api.coingecko.com"],
  "every_minutes": 15,
  "source": {
    "type": "http_json",
    "url": "https://api.coingecko.com/api/v3/simple/price?ids=bitcoin&vs_currencies=usd"
  },
  "show": {
    "label": "BTC",
    "icon": "₿",
    "text_field": "bitcoin.usd",
    "trend": true,
    "format": { "decimals": 0, "prefix": "$", "group": true }
  }
}
```

Para que te avise cuando pase de un precio, agrega `"ok_when": { "field": "bitcoin.usd", "gt": 100000 }` y `"notify": { "when": "ok", "text": "El Bitcoin superó los $100.000" }` (mira `bitcoin-alert.json`).

### Más ideas

- **Atajo al modo avión:** fuente `network`, `ok_when` con `online` igual a `true`, `on_tap` `open_settings` con `airplane`.
- **Batería baja:** fuente `battery`, `ok_when` con `level` mayor que `20`, `notify` cuando `bad`.
- **Poco almacenamiento:** fuente `storage`, `ok_when` con `free_percent` mayor que `15`, `notify` cuando `bad`.
- **No molestar:** fuente `dnd`, sin `ok_when`, `text_field` `mode`.
- **Algo solo los fines de semana:** fuente `time`, `ok_when` con `weekend` igual a `true`.
- **Bajar el volumen multimedia cuando no suena nada:** fuente `audio` y una acción `auto` (mira más abajo).
- **Cualquier API que devuelva JSON:** `http_json`, y luego mira **Valores que lee** para encontrar el campo.

## Referencia

### Nivel superior

| Clave | Significado |
| --- | --- |
| `name` | Nombre, de 1 a 24 caracteres. |
| `description` | Opcional. Una frase corta (hasta 140 caracteres) que se muestra en la lista de complementos ya hechos. |
| `id` | Opcional. Letras minúsculas, dígitos y guiones. Por defecto sale del nombre. Instalar otro complemento con el mismo `id` lo reemplaza. |
| `hosts` | Sitios o servidores a los que se conecta el complemento (hasta 5). Obligatorio cuando la fuente usa internet. |
| `every_minutes` | Cada cuánto se comprueba, mientras el launcher está visible. Por defecto 15. Después puedes cambiarlo en los detalles del complemento. Mínimo 5 con `http_json` y `http_status`, 1 con los demás. |
| `source` | De dónde sale el valor. |
| `show` | Cómo se ve. |
| `on_tap` | Qué hace un toque. |
| `notify` | Una notificación cuando cambia el estado. |
| `auto` | Una acción que se ejecuta sola (mira más abajo). |

hashira rechaza las claves que no conoce y te dice cuáles están permitidas, así que un error de tipeo nunca pasa desapercibido.

### Fuentes

| `source.type` | Claves extra | Valores que puedes usar | Internet |
| --- | --- | --- | --- |
| `http_json` | `url` (https) | Cualquier valor del objeto JSON que devuelve la URL. Valores anidados con puntos: `location.city`, `items.0.name`. | Sí, solo los sitios de `hosts` |
| `http_status` | `url` (https) | `up` (true o false), `status` (código HTTP), `ms` (tiempo de respuesta) | Sí |
| `tcp` | `host`, `port` | `up` (true o false), `ms` | Sí (el host que declares) |
| `network` | ninguna | `online`, `wifi`, `cellular`, `vpn` (true o false) | No |
| `battery` | ninguna | `level` (0 a 100), `charging` (true o false) | No |
| `storage` | ninguna | `free_percent`, `free_gb`, `total_gb` del almacenamiento del teléfono | No |
| `dnd` | ninguna | `on` (true o false), `mode` (`all`, `priority`, `none`, `alarms`) | No |
| `time` | ninguna | `hour` (0 a 23), `minute`, `weekday` (1 lunes a 7 domingo), `weekend` (true o false) | No |
| `audio` | ninguna | `playing` (true si alguna app reproduce audio), `volume` (volumen multimedia, 0 a 100), `ringer` (`normal`, `vibrate`, `silent`) | No |

Si el teléfono no tiene ninguna red, los complementos que usan internet se muestran en gris en vez de rojo, porque el problema no es del sitio ni del servidor.

### Show

| Clave | Significado |
| --- | --- |
| `label` | Texto corto, hasta 12 caracteres. |
| `icon` | Un emoji o unos pocos caracteres. |
| `style` | `dot` (por defecto), `icon` (solo el emoji; el color del texto muestra el estado) o `both`. Con un `icon`, el valor por defecto es `icon`. |
| `ok_when` | La condición que lo pone en verde. Usa `field` y exactamente una de estas: `equals`, `not_equals`, `contains` (texto), `gt` (mayor que), `lt` (menor que). Sin ella, el indicador solo muestra un valor. |
| `text_field` | Un valor para mostrar junto a la etiqueta. |
| `format` | Para números: `decimals` (0 a 8), `prefix`, `suffix` (hasta 6 caracteres), `group` (separadores de miles). |
| `trend` | `true` agrega ▲ o ▼ según la dirección del último cambio del valor. |
| `ok_color`, `bad_color`, `neutral_color` | `green`, `red`, `yellow`, `blue`, `white`, `gray` o `#RRGGBB`. Por defecto: verde, rojo, blanco. |

El indicador es gris cuando no se pudo hacer la comprobación.

### Acciones al tocar (`on_tap`)

| `type` | Claves extra | Qué hace |
| --- | --- | --- |
| `open_app` | `package` | Abre una app instalada. |
| `open_url` | `url` (https) | Abre un enlace en tu navegador. |
| `open_settings` | `panel`: `internet`, `airplane`, `wifi`, `vpn`, `bluetooth` | Abre esa pantalla de ajustes de Android. |
| `set_volume` | `volume` (0 a 100) | Pone el volumen multimedia (música, video). No toca el timbre ni las alarmas. |
| `broadcast` | `package`, `action`, opcional `extras` (texto, hasta 8) | Envía una señal a una sola app, por ejemplo para ejecutar una tarea de Tasker. |

Sin `on_tap`, un toque muestra el estado actual.

### Notificaciones (`notify`)

`{ "when": "bad", "title": "opcional", "text": "mensaje" }`. `when` es `bad` (dejó de estar bien), `ok` (volvió a estar bien) o `change`. La primera comprobación nunca notifica. hashira pide el permiso de notificaciones cuando apruebas un complemento que lo usa. Los complementos con `notify` también se comprueban en segundo plano, más o menos cada 15 minutos.

### Acciones automáticas (`auto`)

`auto` ejecuta una acción por sí sola, sin tocar nada. Tiene `when` y las mismas claves que una acción al tocar.

```json
{
  "name": "Silencio en reposo",
  "source": { "type": "audio" },
  "show": { "label": "Audio", "ok_when": { "field": "playing", "equals": true } },
  "auto": { "when": "while_bad", "type": "set_volume", "volume": 0 }
}
```

| `when` | Cuándo se ejecuta |
| --- | --- |
| `bad` u `ok` | Una vez, cuando el estado pasa a ese. |
| `change` | Una vez, cada vez que el estado cambia. |
| `while_bad` o `while_ok` | Cada vez que se comprueba estando en ese estado. Solo se permite con `set_volume`, así nunca puede repetir algo molesto. |

Reglas que lo mantienen seguro:

- La primera comprobación nunca activa nada, solo un cambio posterior.
- Los complementos con `auto` se comprueban cada vez que vuelves al launcher y después según su propio intervalo mientras sigue en pantalla. **No** se comprueban en segundo plano (solo los que tienen `notify`).
- Las acciones que abren una app o una pantalla solo se ejecutan mientras el launcher está en pantalla.
- Ves lo que hará por sí solo en el diálogo de aprobación, antes de instalar nada.

El ejemplo de arriba es "cuando vuelves al launcher y no suena nada, pone el volumen multimedia en 0".

## Mover, pausar y cambiar el intervalo

Toca un complemento en Ajustes, o **mantén pulsado** su indicador en la pantalla de inicio:

- **Comprobar cada:** cada cuánto se comprueba.
- **Dónde aparece:** por defecto, arriba o abajo (izquierda, centro, derecha), o **libre**: entonces arrastra el indicador a cualquier lugar y se queda ahí.
- **Qué mostrar:** activa o desactiva por separado el punto de color, el icono, la etiqueta y el valor. Siempre queda visible al menos uno. Sin el punto, el color del texto muestra el estado.
- **Pausar:** deja de comprobar y lo oculta, sin borrarlo.
- **Comprobar ahora**, **Quitar**.

En Ajustes → Complementos también eliges si los indicadores por defecto aparecen bajo el encabezado, como una fila de puntos, o ambos.

## Backup

Los complementos se guardan en el backup de ajustes junto con tus elecciones para cada uno (intervalo, pausa, posición). Al restaurar un backup, hashira vuelve a mostrar cada complemento para que lo apruebes, de uno en uno, y puedes saltarte cualquiera.

## Seguridad

- Un complemento **no puede ejecutar código**. hashira lee un valor, lo compara y lo dibuja.
- Solo puede conectarse a los sitios que declara, por **https** (salvo `tcp`), sin cookies, cabeceras extra ni redirecciones, con tiempos de espera cortos y un límite de tamaño (64 KB). `http_status` y `tcp` no leen nada.
- Ves y apruebas los sitios, la acción al tocar y las notificaciones antes de instalar nada.
- Los archivos importados quedan en el almacenamiento privado de la app. Forman parte del backup de ajustes, pero al restaurar un backup nunca se instala un complemento en silencio: cada uno vuelve a pedir tu aprobación.
- Consultar un sitio o un servidor le revela tu dirección IP, como cualquier petición. Instala solo complementos que entiendas.

## Lo que los complementos no pueden hacer

- **Activar o desactivar el modo avión.** Android solo lo permite a las apps del sistema. Un toque puede abrir la pantalla del modo avión, o avisar a una app de automatización que tenga el acceso.
- **Activar o desactivar el interruptor del micrófono o la cámara.** Son interruptores de privacidad del sistema que Android se reserva. Un complemento solo puede abrir una pantalla o avisar a una app de automatización que tenga el acceso.
- **Leer el nombre de la red Wi-Fi (SSID).** Android exige el permiso de ubicación para eso, y hashira no lo pide. `network.wifi` solo dice que estás en Wi-Fi.
- **Comprobar direcciones `http://` sin cifrar.** Solo se permite https. Para un servicio de tu propia red, usa `tcp`.

## Tasker

`broadcast` puede pedirle a Tasker que ejecute una tarea:

```json
"on_tap": {
  "type": "broadcast",
  "package": "<nombre de paquete de Tasker en tu teléfono>",
  "action": "net.dinglisch.android.tasker.ACTION_TASK",
  "extras": { "task_name": "MiTarea" }
}
```

Tasker solo lo acepta si "Permitir acceso externo" está activado en sus preferencias, y hashira debe tener el permiso `PERMISSION_RUN_TASKS` de Tasker. hashira lo declara, pero Android solo lo concede si Tasker se instaló **antes** que hashira (si no, reinstala hashira). Si nunca usas Tasker, puedes quitar esa línea de `AndroidManifest.xml` al compilar.
