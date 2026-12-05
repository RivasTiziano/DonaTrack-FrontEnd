# Rate limiting del backend: lo que hace el front (Entrega 6, req. 4)

El límite de solicitudes vive en los servicios del backend (`common-lib`, Bucket4j). El diseño completo
está en el repositorio del backend: `docs/entrega6/rate-limiting.md`. Este documento explica solo la
parte del front.

## Por qué el front tiene que ayudar

Este front es un **cliente liviano** (SSR): el navegador le habla a este servidor y es este servidor el
que llama a los servicios. Sin ayuda, el backend vería a todos los visitantes anónimos con la IP del
front y les daría **un único cupo compartido**. Por ejemplo, 5 registros cada 10 minutos o 60 cargas por
minuto de la landing entre todos.

## Qué hace

`IpDelNavegadorInterceptor` (`services/internal`) se agrega a **todos** los `RestClient` del front:
`WebApiCallerService` (paneles), `AutenticacionApiService` (login, refresh, logout y primer acceso),
`RegistroApiService` (registro público) y `PublicoService` (landing y mapa). Los tres últimos son
justamente los anónimos, que el backend limita por IP. En cada llamada a los servicios manda:

| Header | Valor |
|---|---|
| `X-Front-Auth` | `AUTH_FRONT_KEY`: el backend solo le cree a `X-Client-IP` si trae esta clave |
| `X-Client-IP` | La IP del navegador que este servidor está atendiendo |

- **AWS:** el front está detrás de Caddy, con `SERVER_FORWARD_HEADERS_STRATEGY=framework`
  (`docker-compose.aws.yml`). Spring toma la IP del navegador de `X-Forwarded-For` y la deja como IP de la
  conexión, así que el interceptor la lee directamente. Caddy reemplaza el `X-Forwarded-For` que pudiera
  mandar el navegador, así que no se puede falsificar.
- **Render:** hay un proxy delante del front. La IP del navegador es la **última** de `X-Forwarded-For`, la
  que agrega ese proxy (`RATELIMIT_TRUST_FORWARDED_FOR=true`). Las anteriores las puede inventar el navegador.
- **Local**, sin proxy: es la IP de la conexión.
- En AWS el front consume los servicios **a través del API Gateway** (`docker-compose.aws.yml`: las 5
  `*_API_URL` apuntan a `http://api-gateway:8085/api/<servicio>`). El gateway deja pasar `X-Client-IP` y
  `X-Front-Auth` sin tocarlos, así que el backend los recibe tal cual los manda el front.
- Sin `AUTH_FRONT_KEY` o sin un request de navegador en curso, no se agrega nada.
- Las llamadas en paralelo del panel admin (`PanelAdminService`) copian el request al hilo, así que también
  llevan la IP.

## Cuando el backend responde 429

- **Login y registro:** el formulario muestra "Hiciste demasiados intentos seguidos. Esperá N segundos y
  volvé a intentar." (`ApiErrorMessages`).
- **Paneles:** la mayoría atrapa los errores de la API y muestra ese mismo mensaje en el banner de error.
- **Landing (destacadas y mapa) y cualquier página sin manejo propio:** `LimiteSolicitudesExceptionHandler`
  muestra `templates/error/429.html` y le devuelve al navegador el mismo 429 con `Retry-After`.
  `PublicoService` trata cualquier otro error como lista vacía, pero el 429 lo deja pasar. Si no, la
  landing se vería sin donaciones en vez de avisar cuánto esperar.
- Los segundos salen del header `Retry-After`; si no viene, del campo `reintentarEnSegundos` del body. Si no
  hay ninguno, se usa un minuto.

## Configuración

| Variable | Local (compose) | AWS | Render |
|---|---|---|---|
| `AUTH_FRONT_KEY` | `local-development-front-key-change-me` | La del `.env` del front en la EC2: **el mismo valor** que en el `.env` del backend (si falta en los dos, ambos usan la de desarrollo) | **Copiar** el valor que Render generó en el grupo `donatrack-shared-env` del backend (`sync: false`) |
| `RATELIMIT_TRUST_FORWARDED_FOR` | `false` | `true` | `true` |
| `SERVER_FORWARD_HEADERS_STRATEGY` | — | `framework` | — |

`AUTH_FRONT_KEY` tiene que ser **igual** en el front y en los cinco servicios. Si no coincide, el sistema
funciona igual, pero los visitantes anónimos vuelven a compartir el cupo de la IP del front.

## Pruebas

- `RateLimitIpDelNavegadorTest`: un servidor HTTP local comprueba los headers enviados (clave e IP, última IP
  de `X-Forwarded-For` detrás del proxy, sin clave, sin request, IP inválida).
- `RateLimitClientesAnonimosTest`: login, logout, registro, landing y mapa también mandan la IP del navegador.
- `RateLimitMvcTest`: el login bloqueado muestra cuánto esperar. La landing, con un donaciones-service
  local que responde 429, devuelve 429 con `Retry-After` y la vista `error/429` (camino real, sin mocks
  del servicio público).
- `PublicoServiceTest`: el 429 no se convierte en lista vacía.

## Cómo mostrarlo en la demo

- **Pantalla 429:** recargar la landing unas 30 veces en un minuto desde la misma red. Cada carga hace 2
  llamadas a `/publico/` y el límite es 60 por minuto por IP. Por ejemplo, desde PowerShell:
  `1..40 | ForEach-Object { curl.exe -s -o NUL -w "%{http_code} " https://15-229-30-7.sslip.io/ }`.
  Después se abre la landing en el navegador: aparece `error/429` con la espera.
- **Bloqueo de cuenta:** 5 contraseñas incorrectas para el mismo email y, en el 6.º intento, la correcta.
  El login la rechaza igual con "Esperá N segundos" (política `login-email`). Otra cuenta entra sin problema.
