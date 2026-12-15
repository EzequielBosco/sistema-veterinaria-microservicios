# Huellitas Perdidas - Sistema Veterinario (Microservicios)

Migración del monolito `sistema-veterinaria-Bosco` a una arquitectura de microservicios.
Proyecto Maven multi-módulo, Spring Boot 4.1.1, Spring Cloud 2025.1.3, Java 21, MySQL.

## Módulos

### Infraestructura

| Módulo | Puerto | Tecnología | Rol |
|---|---|---|---|
| `config-server` | 8888 | Spring Cloud Config | Configuración centralizada para todos los microservicios |
| `eureka-server` | 8761 | Spring Cloud Netflix Eureka | Service Discovery: registro y localización de servicios |
| `api-gateway` | 8080 | Spring Cloud Gateway (WebFlux) | **Único punto de entrada** para los clientes externos: valida el token JWT y enruta a cada microservicio vía Eureka |

### Microservicios

| Módulo | Puerto | Base de datos | Entidades |
|---|---|---|---|
| `ms-auth` | 8085 | `auth_db` | Usuario (registro, login y emisión de tokens JWT) |
| `ms-duenio` | 8081 | `duenio_db` | Duenio |
| `ms-mascota` | 8082 | `mascota_db` | Mascota |
| `ms-veterinario` | 8083 | `veterinario_db` | Veterinario |
| `ms-turno` | 8084 | `turno_db` | Turno, Participacion |

Cada microservicio es dueño de sus datos y tiene su propia base de datos: no hay JOINs ni foreign keys
entre bases de distintos servicios. Las referencias a otros contextos se guardan por ID (`Long`).

## Cómo ejecutar

Requisitos: Java 21 y MySQL corriendo en `localhost:3306` (usuario/clave `root`/`root`).
Las bases se crean solas (`createDatabaseIfNotExist=true`) y Hibernate genera las tablas.

```bash
# Compilar y testear todos los módulos desde la raíz
./mvnw clean package
```

> Si Maven falla al descargar dependencias con `PKIX path building failed` (un antivirus o proxy que inspecciona
> HTTPS), en Windows se resuelve usando el almacén de certificados del sistema:
> `$env:MAVEN_OPTS="-Djavax.net.ssl.trustStoreType=Windows-ROOT"` (PowerShell) antes de `.\mvnw.cmd`.

### Orden de arranque (obligatorio)

Cada uno en su propia terminal, esperando que el anterior esté arriba:

```bash
# 1. Config Server: tiene que estar UP antes que cualquier microservicio
./mvnw spring-boot:run -pl config-server

# 2. Eureka Server: tiene que estar UP antes que los microservicios
./mvnw spring-boot:run -pl eureka-server

# 3. Microservicios, en cualquier orden (ms-auth incluido: sin él no se puede obtener un token)
./mvnw spring-boot:run -pl ms-auth
./mvnw spring-boot:run -pl ms-duenio
./mvnw spring-boot:run -pl ms-mascota
./mvnw spring-boot:run -pl ms-veterinario
./mvnw spring-boot:run -pl ms-turno

# 4. API Gateway
./mvnw spring-boot:run -pl api-gateway
```

- Si un microservicio arranca **antes que Config Server**, no obtiene su configuración (datasource, JPA,
  Eureka) y falla al arrancar por falta de datasource. El gateway, en cambio, **no arranca** sin Config Server
  (import sin `optional:`): sin su config no tendría rutas.
- Si arranca **antes que Eureka**, no puede registrarse, pero reintenta automáticamente y aparece en el dashboard cuando Eureka levanta.
- El gateway y los servicios que usan Feign refrescan su copia del registro de Eureka cada 30 segundos: justo
  después de levantar un servicio, las llamadas a él pueden fallar durante ese lapso.

### Verificación

| Qué | URL |
|---|---|
| **Frontend** (servido por el gateway; pide login) | `http://localhost:8080` |
| Dashboard de Eureka (deben aparecer los 5 servicios y `API-GATEWAY`) | `http://localhost:8761` |
| Rutas del gateway | `http://localhost:8080/actuator/gateway/routes` |
| Config de un servicio servida por Config Server | `http://localhost:8888/ms-duenio/default` |
| Swagger de cada servicio | `http://localhost:{puerto}/swagger-ui/index.html` |
| Estado del servicio (incluye BD y Eureka) | `http://localhost:{puerto}/actuator/health` |
| Información del servicio | `http://localhost:{puerto}/actuator/info` |

## Config Server

La configuración se centraliza en `config-server/src/main/resources/config-repo/`. Config Server corre con el
perfil `native`, que sirve los archivos desde el classpath en lugar de un repositorio Git:

| Archivo | Contenido |
|---|---|
| `application.yml` | Config compartida por todos: URL de Eureka, JPA (`ddl-auto`, `show-sql`) y Actuator |
| `ms-<servicio>.yml` | Config propia de cada servicio: datasource e `info.app` (tiene prioridad sobre la compartida) |
| `ms-auth.yml`, `api-gateway.yml` | Además, la clave `jwt.secret` (la misma en los dos; ver [Seguridad](#seguridad-jwt)) |

Cada microservicio solo tiene localmente su nombre, su puerto y el import del Config Server:

```yaml
server:
  port: 8081
spring:
  application:
    name: ms-duenio            # define qué archivo pide (ms-duenio.yml) y su nombre en Eureka
  config:
    import: "optional:configserver:http://localhost:8888"
```

Para pasar a un repositorio Git, se quita el perfil `native` en `config-server/src/main/resources/application.yml`
y se configura `spring.cloud.config.server.git.uri` apuntando al repo con los mismos archivos.

## Actuator

Todos los microservicios exponen `health`, `info`, `metrics`, `env`, `beans` y `mappings` bajo `/actuator`
(configurado en el `application.yml` compartido del Config Server). `health` muestra el detalle completo
(`show-details: always`) e `info` devuelve los datos de `info.app` de cada servicio.

## API Gateway

A partir del Sprint 12 **los clientes externos solo usan `http://localhost:8080`**: los puertos 8081-8084 son un
detalle interno. El gateway recibe cada request y, según el path, la reenvía al microservicio que corresponde,
resolviendo su ubicación en Eureka (`lb://`):

| Path externo (:8080) | Microservicio destino | Puerto interno | Token JWT |
|---|---|---|---|
| `/auth/**` | `ms-auth` | 8085 | No (público) |
| `/api/duenios/**` | `ms-duenio` | 8081 | Sí |
| `/api/mascotas/**` | `ms-mascota` | 8082 | Sí |
| `/api/veterinarios/**` | `ms-veterinario` | 8083 | Sí |
| `/api/turnos/**` | `ms-turno` | 8084 | Sí |
| `/actuator/**` | el propio `api-gateway` | 8080 | No |

```
Cliente ──▶ api-gateway :8080 ──LoggingFilter──▶ AuthenticationFilter ──▶ ruta por Path ──lb://ms-x (Eureka)──▶ ms-x :808x
                                                    └─ sin token válido: 401
```

- **Rutas, CORS y Actuator** del gateway están en `config-repo/api-gateway.yml`; localmente solo tiene puerto,
  nombre e import del Config Server. En Spring Cloud Gateway 5 las propiedades van bajo
  `spring.cloud.gateway.server.webflux.*`.
- **Logging centralizado:** `LoggingFilter` (un `GlobalFilter` con orden -1) registra cada request y su
  respuesta: `[GATEWAY] --> POST /api/turnos` / `[GATEWAY] <-- POST /api/turnos 201 597ms`.
- **CORS:** permite cualquier origen (solo desarrollo) con `GET, POST, PUT, PATCH, DELETE, OPTIONS`. `PATCH`.
- **Discovery locator:** además de las 4 rutas, el gateway crea una ruta automática por cada servicio de Eureka
  con su nombre como prefijo (`/ms-duenio/api/duenios/1`).
- **Actuator:** `/actuator/gateway/routes` lista las rutas activas. El endpoint viene deshabilitado por defecto
  (`management.endpoint.gateway.access: none`); se habilitó en modo `read-only`.
- El gateway es **reactivo** (WebFlux, no Servlet): no debe tener `spring-boot-starter-webmvc`.
- Los errores de negocio de los microservicios (400, 404, 409, 422 con su `ErrorResponse`) pasan intactos.
- La comunicación **interna** (Feign entre servicios) no pasa por el gateway: va directo vía Eureka.

## Seguridad (JWT)

Desde el Sprint 14 **ninguna request de negocio llega a un microservicio sin un token JWT válido**. La seguridad
tiene tres partes:

| Parte | Qué hace |
|---|---|
| `ms-auth` (:8085) | Registra usuarios (contraseña con **BCrypt**) y emite tokens firmados. Es el único que conoce la tabla de usuarios. |
| `api-gateway` | `AuthenticationFilter` (un `GlobalFilter` reactivo) verifica la firma y el vencimiento del token en **todas** las rutas salvo `/auth/**`. Sin token válido responde **401** y la request no llega al microservicio. |
| Microservicios de negocio | **Sin cambios:** no validan tokens ni tienen Spring Security. Confían en que el gateway ya filtró. |

```
1. POST /auth/register {username, password, rol} ──▶ ms-auth: guarda el usuario (BCrypt) ──▶ 200 {"token": "eyJ..."}
2. POST /auth/login    {username, password}      ──▶ ms-auth: BCrypt.matches ──────────────▶ 200 {"token": "eyJ..."}
3. GET /api/mascotas   Authorization: Bearer eyJ...
      └─▶ gateway: AuthenticationFilter ── firma OK y no vencido ──▶ ms-mascota (+ X-Auth-User, X-Auth-Rol)
                                        └─ sin header / inválido / vencido ──▶ 401 (ms-mascota no se entera)
```

**El token** tiene tres partes `Header.Payload.Signature`. El payload lleva `sub` (username), `rol`, `iat` y `exp`
(24 h). La firma es HMAC-SHA256 con la clave `jwt.secret`: el gateway la verifica con la misma clave, sin consultar
la base de datos ni llamar a ms-auth.

- **Clave compartida:** `jwt.secret` está en `config-repo/ms-auth.yml` (firma) y en `config-repo/api-gateway.yml`
  (verifica) y **tiene que ser idéntica**: si difieren, toda request da 401. Mínimo 32 caracteres (256 bits): con
  menos, JJWT lanza `WeakKeyException` al arrancar. La variable de entorno `JWT_SECRET` la reemplaza en los dos.
  Los microservicios de negocio no la reciben.
- **HS256 explícito:** `signWith(key, Jwts.SIG.HS256)`. Con `signWith(key)` solo, JJWT elige el algoritmo según el
  largo de la clave: con la de 60 caracteres (480 bits) los tokens salían HS384.
- **Headers hacia los microservicios:** el gateway agrega `X-Auth-User` (username) y `X-Auth-Rol`. Si el cliente
  manda esos headers, se **reemplazan** por los del token: no se puede suplantar a otro usuario.
- **Qué no pasa por el filtro:** el frontend estático (`/`, `/index.html`) y `/actuator/**` del gateway, porque un
  `GlobalFilter` solo corre en las requests que matchean una ruta. Las rutas automáticas del discovery locator
  (`/ms-mascota/**`, ...) sí exigen token.
- **ms-auth y Spring Security:** `SecurityConfig` deja todos los endpoints abiertos (CSRF desactivado, sin sesión)
  y aporta el `BCryptPasswordEncoder`. Se excluye `UserDetailsServiceAutoConfiguration` para que Spring no cree un
  usuario en memoria con contraseña aleatoria que no se usa.
- **Login sin pistas:** usuario inexistente y contraseña incorrecta devuelven el mismo 401
  `Usuario o contrasena incorrectos`, así no se puede averiguar qué usernames existen.

| Situación | Respuesta |
|---|---|
| `/api/**` sin header `Authorization` o sin el prefijo `Bearer ` | 401 sin body (gateway) |
| Token mal formado, adulterado, firmado con otra clave o vencido | 401 sin body (gateway) |
| Login con usuario inexistente o contraseña incorrecta | 401 `Usuario o contrasena incorrectos` (ms-auth) |
| Registro con un username existente | 409 `El usuario X ya esta registrado` |
| Registro sin datos o con un rol que no es `ADMIN`, `VET` o `RECEPCIONISTA` | 400 con el detalle |

**Limitaciones conocidas** (fuera del alcance del sprint):

- Quien llame directo a un microservicio (`:8081`-`:8085`) saltea el gateway y la autenticación: en producción esos
  puertos no se exponen.
- El rol viaja en el token pero todavía no restringe nada (autorización por rol: mejora opcional B del sprint), y el
  registro es abierto: cualquiera puede crearse un usuario `ADMIN`.
- Un token no se puede revocar antes de que venza: cerrar sesión en el frontend solo lo borra del navegador.

## Comunicación entre microservicios (OpenFeign)

Las referencias por ID a otros servicios se validan con clientes **OpenFeign** que llaman por el nombre
registrado en Eureka (`http://ms-mascota/...`), sin IP ni puerto hardcodeados: Spring Cloud LoadBalancer
resuelve el nombre a la instancia real y, si hay varias, las rota.

| Quién valida | Contra quién | Qué valida | Cuándo |
|---|---|---|---|
| ms-turno | ms-mascota | Que exista `mascotaId` | Al crear y al actualizar un turno |
| ms-turno | ms-veterinario | Que exista cada `veterinarioId` del turno | Al crear y al actualizar un turno |
| ms-mascota | ms-duenio | Que exista `duenioId` | Al crear una mascota y al cambiarla de dueño |

En todos los casos primero se validan las reglas locales (datos obligatorios, cupo de mascotas, duración,
rol `PRINCIPAL`) y recién después se consulta al otro servicio: un request inválido no genera llamadas HTTP.

```
POST /api/turnos ──▶ TurnoController ──▶ TurnoServiceImpl
                                           ├─ 1. reglas locales (duración, PRINCIPAL, ...) → 400
                                           ├─ 2. MascotaServicePort.existsById ──Feign──▶ ms-mascota     → 404
                                           ├─ 3. VeterinarioServicePort.existsById ─Feign─▶ ms-veterinario → 404
                                           ├─ 4. superposición horaria                   → 409
                                           └─ 5. TurnoRepositoryPort.guardar ──▶ turno_db
```

| Situación | Respuesta |
|---|---|
| La mascota de un turno no existe en ms-mascota | 404 `No existe una mascota con id X` |
| Algún veterinario de un turno no existe en ms-veterinario | 404 `No existe un veterinario con id X` |
| El dueño de una mascota no existe en ms-duenio | 404 `No existe un duenio con id X` |
| El servicio consultado está caído o con timeout (después de 3 intentos) | 503 `El servicio de mascotas no esta disponible: ...` |
| El circuito hacia ese servicio está abierto | 503 inmediato `... no esta disponible: circuito abierto, ...` |

- Los clientes Feign, sus DTOs de consumo y los adaptadores viven en `adapter/out/feign/` del servicio que
  llama. El dominio solo conoce puertos con un `boolean existsById` (`MascotaServicePort`,
  `VeterinarioServicePort`, `DuenioServicePort`): el adaptador traduce el 404 remoto a `false` y no sabe nada
  de HTTP.
- Los DTOs de consumo (`MascotaResponse`, `VeterinarioResponse`, `DuenioResponse`) son clases **propias** del
  servicio que llama, con solo los campos que necesita: los microservicios no comparten código.
- Timeouts (`connect-timeout` 3 s, `read-timeout` 5 s), compresión y `logger-level` de Feign están en el
  `config-repo/application.yml` compartido. El nivel de log de cada paquete `adapter.out.feign` está en el
  `ms-<servicio>.yml` correspondiente. Cada llamada queda en el log del servicio que la hace:
  `[MascotaFeignClient#findById] ---> GET http://ms-mascota/api/mascotas/13`.
- Dependencias en tiempo de ejecución: para crear o actualizar turnos tienen que estar levantados
  ms-mascota y ms-veterinario; para crear una mascota o cambiarla de dueño, ms-duenio. Las consultas (GET),
  los eliminar y las ediciones que no cambian la referencia no dependen de otros servicios.

## Resiliencia (Resilience4j)

Cada llamada Feign está protegida con **Retry** y **Circuit Breaker** en su adaptador de salida, para que la caída
de un servicio no se propague en cascada: el cliente recibe un 503 claro en lugar de un error 500 o una espera
indefinida.

| Adaptador | Servicio protegido | Instancias (CB y Retry) |
|---|---|---|
| `MascotaFeignAdapter` (ms-turno) | ms-mascota | `mascotaService` |
| `VeterinarioFeignAdapter` (ms-turno) | ms-veterinario | `veterinarioService` |
| `DuenioFeignAdapter` (ms-mascota) | ms-duenio | `duenioService` |

```java
@Retry(name = "mascotaService", fallbackMethod = "fallbackMascota")   // exterior: reintenta y aplica el fallback
@CircuitBreaker(name = "mascotaService")                              // interior: cuenta cada intento
public boolean existsById(Long id) { ... }

private boolean fallbackMascota(Long id, Throwable ex) {              // mismos parámetros + Throwable
    throw new ServicioNoDisponibleException("El servicio de mascotas no esta disponible: ...");  // → 503
}
```

- **Retry:** hasta 3 intentos con espera exponencial (1 s, 2 s). No reintenta si el circuito está abierto
  (`ignore-exceptions: CallNotPermittedException`), así la respuesta con el circuito abierto es inmediata.
- **Circuit Breaker:** sobre las últimas 10 llamadas, con un mínimo de 5, si fallan el 50 % o más se abre
  (OPEN) y durante 10 s rechaza las llamadas sin tocar el servicio caído. Después pasa solo a HALF_OPEN, deja
  pasar 3 llamadas de prueba y, si salen bien, vuelve a CLOSED.
- **El 404 no es un fallo:** el adaptador lo resuelve como "no existe", así que no se reintenta ni abre el circuito.
- **Dónde se configura:** los parámetros están una sola vez en `configs.default` del `config-repo/application.yml`
  compartido; cada servicio declara sus instancias en su `ms-<servicio>.yml` con `base-config: default`. El
  `name` de las anotaciones tiene que coincidir con la instancia: si no, se usan los valores por defecto sin
  ningún error.

Comportamiento medido con ms-mascota apagado (`POST /api/turnos` repetido):

| Request | Qué pasa | Tiempo |
|---|---|---|
| 1 | 3 intentos fallidos con esperas de 1 s y 2 s; el circuito sigue CLOSED | ~9 s |
| 2 | Al 5.º fallo (80 %) el circuito se abre; el 3.er intento ya no se hace | ~3 s |
| 3 en adelante | Circuito OPEN: 503 inmediato sin llamar a ms-mascota | ~0,02 s |

**Monitoreo** (en ms-turno y ms-mascota):

| Endpoint | Qué muestra |
|---|---|
| `/actuator/health` | Componente `circuitBreakers` con el estado de cada circuito (`CLOSED`/`OPEN`/`HALF_OPEN`) |
| `/actuator/circuitbreakers` | Métricas de cada circuito (tasa de fallos, llamadas, rechazadas) |
| `/actuator/circuitbreakerevents/{nombre}` | Historial: éxitos, errores, llamadas rechazadas y transiciones de estado |

El estado general del servicio sigue `UP` aunque un circuito esté abierto: el caído es el otro servicio. El
componente de health lo aporta `CircuitBreakersHealthIndicator` de cada servicio, porque el indicador que trae
`resilience4j-spring-boot3` no se registra con Spring Boot 4 (busca la clase `HealthIndicator` de Boot 3).

## Frontend

Página única en HTML + Bootstrap 5 + JavaScript vanilla, en
`api-gateway/src/main/resources/static/index.html`. La sirve el propio **API Gateway** en
`http://localhost:8080`, así que todas las llamadas van por el gateway (`/api/...`, misma URL de origen, sin CORS).
Se abre con todo el sistema levantado: config-server, eureka-server, los 5 microservicios y el gateway.

**Login:** sin sesión muestra la pantalla de *Iniciar sesión*, con la opción *Registrate* (usuario, contraseña y
rol). Ambas llaman a `/auth/login` o `/auth/register` y entran directo con el token que devuelven.

- El token se guarda en `localStorage` y viaja en cada llamada como `Authorization: Bearer <token>`. Al recargar la
  página se sigue logueado hasta que el token vence (24 h).
- La barra superior muestra el usuario, su rol y *Cerrar sesión*. El frontend solo **lee** el payload del token
  para eso; quien verifica la firma es el gateway.
- Si el gateway responde 401 (token vencido, adulterado o firmado con otra clave) se cierra la sesión y se vuelve al
  login con un aviso. Un token guardado que ya venció se descarta sin hacer la llamada.

| Tab | Qué permite | Endpoints que usa |
|---|---|---|
| Dueños | Alta, edición y baja (teléfono de 10 a 13 dígitos; se guarda solo con dígitos) | `/api/duenios` |
| Mascotas | Alta, edición y baja; elegir dueño mostrando su cupo (x/5) | `/api/mascotas`, `/api/duenios` |
| Veterinarios | Alta, edición, baja y filtro por especialidad | `/api/veterinarios`, `/api/veterinarios/especialidad/{e}` |
| Turnos | Listado paginado (10 por página, *Anterior*/*Siguiente* y total), alta y edición con uno o más veterinarios y su rol, cancelar y eliminar | `/api/turnos?page=&size=`, `PATCH /api/turnos/{id}/cancelar`, `/api/mascotas`, `/api/veterinarios` |

- **Nombres de otros servicios:** cada microservicio devuelve solo IDs de los otros contextos (`duenioId`,
  `mascotaId`, `veterinarioId`). El frontend arma los nombres con las listas de cada servicio. Si uno no
  responde, la tabla se muestra igual con el ID (por ejemplo `Dueño #3`).
- **Errores:** los mensajes de negocio (`mensaje` del `ErrorResponse`) se muestran en el modal o en un aviso:
  DNI o matrícula duplicados (409), teléfono inválido (400), cupo de mascotas (422), turno superpuesto o mascota con
  otro turno ese día (409), mascota o veterinario inexistente (404) y servicio caído o circuito abierto (503).
- **Cancelar turno** solo aparece en los turnos `PENDIENTE` o `CONFIRMADO`.
- Al eliminar un dueño con mascotas se avisa que quedan sin dueño: cada servicio tiene su propia base y el borrado
  no se propaga.
- También se puede abrir fuera del gateway (por ejemplo con Live Server): en ese caso llama a
  `http://localhost:8080/api`, que tiene CORS habilitado y expone el header `X-Total-Count` (`exposed-headers`),
  sin el cual el navegador no lo deja leer desde otro origen.

## Colección de Postman

`postman/Huellitas-Perdidas.postman_collection.json` (Postman → **Import**). Tiene 79 requests en carpetas
ordenadas: Autenticación, Dueños, Mascotas, Veterinarios, Turnos, Errores de negocio, Final v3, Infraestructura y Limpieza.

- **Autenticación:** la carpeta 0 tiene los 5 escenarios del Sprint 14 (registro, login, request con token → 200,
  sin token → 401, token inválido → 401) y los errores de login y registro. *Registrar usuario* y *Login* guardan
  el token en `{{token}}`; la colección usa auth *Bearer Token* con esa variable, así que todas las requests
  siguientes lo mandan. Para probar a mano, ejecutar primero *Login* (o *Registrar usuario*).
- Las llamadas de negocio van por el gateway (`{{gateway}}` = `http://localhost:8080`); *Infraestructura* consulta
  directo a Eureka, Config Server y el Actuator de ms-turno.
- Se puede ejecutar completa con el **Collection Runner**: los IDs creados se guardan en variables de la colección,
  el DNI, email, matrícula y fecha del turno se generan al azar en cada corrida, y la última carpeta borra lo creado.
- Cada request tiene tests que validan el código HTTP esperado (incluidos los errores 400, 404, 409 y 422).
- **Final v3:** la carpeta 6 tiene los criterios de aceptación de los tres cambios del examen (ver
  [Final v3](#final-v3-cambios-de-lógica)); valida también los mensajes, el `X-Total-Count` y el orden por fecha.

## Final v3: cambios de lógica

Los tres cambios del *Sprint de Modificación v3* (examen final). No agregan módulos, entidades, tablas ni
dependencias: solo cambian lógica existente.

### Cambio 1: teléfono del dueño con formato válido (ms-duenio, dominio)

- La regla vive en la entidad: `Duenio.validarTelefono()` descarta espacios, guiones y paréntesis y exige
  solo dígitos, de 10 a 13. Si es válido deja el teléfono limpio (`"11 4567-8901"` → `"1145678901"`); si es nulo,
  vacío o inválido lanza `BadRequestException("El teléfono debe tener entre 10 y 13 dígitos numéricos.")` → **400**.
- La invoca el caso de uso (`DuenioServiceImpl.registrar` y `actualizar`) antes de consultar la base: un teléfono
  inválido no llega a la validación de duplicados. Se aplica también al PUT para que la regla no se pueda saltear.
- `DuenioRequest.telefono` ya no tiene `@NotBlank` ni `@Pattern`: si no, Bean Validation respondía antes con otro
  mensaje y la regla quedaba en el adaptador.
- `BadRequestException` es la excepción de validación del proyecto (ms-turno y ms-mascota ya la tenían). ms-duenio
  no tenía ninguna; como los microservicios no comparten código ni pueden depender entre sí, tiene su propia copia,
  igual que pasa con `DuenioNotFoundException` o `MascotaNotFoundException`. El `GlobalExceptionHandler` la mapea a 400.
- Un `+` (ej. `+54 11 ...`) no es un carácter de formato: el teléfono se rechaza.

### Cambio 2: una mascota no puede tener dos turnos el mismo día (ms-turno, aplicación)

- `TurnoServiceImpl` valida la regla justo antes de `guardar`, después de las demás validaciones (así, un request
  que ya fallaba por otra regla sigue devolviendo el mismo error).
- Consulta de existencia derivada del nombre, sin SQL escrito ni traer turnos a memoria:
  `existsByMascotaIdAndFechaAndEstadoNot(mascotaId, fecha, CANCELADO)` → `SELECT ... WHERE id_mascota=? AND fecha=?
  AND estado<>? LIMIT 1`. El puerto la expone como `existePorMascotaYFechaExcluyendoEstado`.
- Si existe → `MascotaConTurnoEnFechaException("La mascota ya tiene un turno asignado para ese día")` → **409**.
- **Los turnos `CANCELADO` no cuentan**, igual que en la superposición: si no, cancelar un turno no dejaría sacar otro
  ese día.
- También en el PUT, si cambia la mascota o la fecha (si no cambian, el turno editado no agrega un segundo turno ese
  día y la consulta lo encontraría a él mismo).
- Es por mascota y por fecha: otra mascota del mismo dueño ese día, o la misma mascota otro día, sí pueden.

### Cambio 3: listado de turnos paginado con total en el header (ms-turno, adaptador)

- `TurnoController` lee `page` y `size` (por defecto 0 y 10), rechaza `page < 0` o `size < 1` con
  `BadRequestException("Parámetros de paginación inválidos")` → **400**, y recorta `size` a 50 sin error. Los valores
  por defecto y el tope son decisión del adaptador de entrada.
- La página y el orden se resuelven en la base con Spring Data: `findAllByOrderByFechaAscHoraAscIdAsc(Pageable)` →
  `ORDER BY fecha, hora, id_turno LIMIT ?, ?`. El `id` desempata los turnos con la misma fecha y hora: sin un orden
  total, un turno podría repetirse o saltearse entre páginas.
- **El total sale de una consulta aparte** (`count()`), no de un `Page` del repositorio: los puertos del dominio son
  interfaces Java puras (sin tipos de Spring como `Page`/`Pageable`), y la consigna no permite crear una clase nueva
  para devolver lista + total. El costo es prácticamente el mismo: un `Page` también ejecuta una consulta de conteo
  (salvo cuando puede deducir el total de la propia página). Por eso el método de Spring Data devuelve `List` (sin
  conteo) y el total lo da `contarTodos()`.
- El cuerpo sigue siendo la lista de `TurnoResponse`; el total va en el header `X-Total-Count`.
- La agenda (`?veterinarioId=&fecha=`) no cambia: devuelve todos los turnos de ese día, sin paginar.
- No se usa `JOIN FETCH` de las participaciones: con una colección y paginación, Hibernate paginaría en memoria.

## Endpoints

### ms-auth (`/auth`, público)

| Método | Ruta | Descripción |
|---|---|---|
| POST | `/auth/register` | Registrar `{username, password, rol}` (`ADMIN`, `VET` o `RECEPCIONISTA`). Devuelve `{"token": "..."}` (409 si el username existe) |
| POST | `/auth/login` | Iniciar sesión `{username, password}`. Devuelve `{"token": "..."}` (401 si las credenciales no son válidas) |

Todos los endpoints de abajo (`/api/**`) exigen el header `Authorization: Bearer <token>` cuando se llaman por el gateway.

### ms-duenio (`/api/duenios`)

| Método | Ruta | Descripción |
|---|---|---|
| GET | `/api/duenios` | Listar todos |
| GET | `/api/duenios/{id}` | Buscar por ID |
| GET | `/api/duenios/cedula/{cedula}` | Buscar por cédula/DNI |
| GET | `/api/duenios/email/{email}` | Buscar por email |
| GET | `/api/duenios/search?nombre=&apellido=` | Buscar por nombre y apellido |
| POST | `/api/duenios` | Crear (400 si el teléfono no tiene de 10 a 13 dígitos; 409 si email o cédula duplicados) |
| PUT | `/api/duenios/{id}` | Actualizar (misma regla de teléfono) |
| DELETE | `/api/duenios/{id}` | Eliminar |

### ms-mascota (`/api/mascotas`)

| Método | Ruta | Descripción |
|---|---|---|
| GET | `/api/mascotas` | Listar todas |
| GET | `/api/mascotas/{id}` | Buscar por ID |
| GET | `/api/mascotas/duenio/{duenioId}` | Mascotas de un dueño |
| POST | `/api/mascotas` | Crear (`duenioId` obligatorio; 422 si el dueño ya tiene 5 mascotas; 404 si el dueño no existe en ms-duenio; 503 si ms-duenio no responde) |
| PUT | `/api/mascotas/{id}` | Actualizar (si cambia de dueño valida el cupo y que el nuevo dueño exista) |
| DELETE | `/api/mascotas/{id}` | Eliminar |

### ms-veterinario (`/api/veterinarios`)

| Método | Ruta | Descripción |
|---|---|---|
| GET | `/api/veterinarios` | Listar todos |
| GET | `/api/veterinarios/{id}` | Buscar por ID |
| GET | `/api/veterinarios/especialidad/{especialidad}` | Veterinarios de una especialidad (sin distinguir mayúsculas) |
| POST | `/api/veterinarios` | Crear (409 si matrícula o email duplicados) |
| PUT | `/api/veterinarios/{id}` | Actualizar |
| DELETE | `/api/veterinarios/{id}` | Eliminar |

### ms-turno (`/api/turnos`)

| Método | Ruta | Descripción |
|---|---|---|
| GET | `/api/turnos?page=&size=` | Listar paginado, ordenado por fecha. `page` desde 0 (por defecto 0), `size` por defecto 10 y máximo 50 (si se pide más se devuelven 50). Header `X-Total-Count` con el total. 400 si `page < 0` o `size < 1` |
| GET | `/api/turnos?veterinarioId=&fecha=` | Agenda de un veterinario en una fecha (ambos parámetros; no se pagina) |
| GET | `/api/turnos/{id}` | Buscar por ID |
| GET | `/api/turnos/{id}/veterinarios` | Veterinarios del turno con su rol |
| GET | `/api/turnos/veterinario/{veterinarioId}` | Turnos de un veterinario con su rol |
| GET | `/api/turnos/mascota/{mascotaId}` | Historial de turnos de una mascota |
| POST | `/api/turnos` | Crear (404 si la mascota o algún veterinario no existen; 409 si se superpone o si la mascota ya tiene turno ese día; 503 si esos servicios no responden) |
| PUT | `/api/turnos/{id}` | Actualizar (reemplaza los veterinarios asignados; mismas validaciones que el POST) |
| PATCH | `/api/turnos/{id}/cancelar` | Cancelar (422 si ya está `CANCELADO`, `ATENDIDO` o `AUSENTE`) |
| DELETE | `/api/turnos/{id}` | Eliminar |

Reglas de turnos: fecha y hora futuras, duración mínima de 10 minutos, al menos un veterinario,
exactamente uno con rol `PRINCIPAL`, sin veterinarios repetidos y sin superposición horaria
para un mismo veterinario (409), y una mascota no puede tener dos turnos el mismo día, con ningún
veterinario (409). Los turnos cancelados no cuentan para ninguna de las dos reglas: cancelar un turno libera el
horario de sus veterinarios y el día de la mascota.

## Arquitectura

Cada microservicio sigue **Arquitectura Hexagonal (Ports & Adapters)**:

```
ms-<servicio>/src/main/java/com/veterinaria/<servicio>/
├── domain/                              ZONA INTERNA - reglas y contratos del negocio
│   ├── model/                           entidades y enums
│   ├── port/in/<X>Service.java          puerto de entrada (casos de uso)
│   ├── port/out/<X>RepositoryPort.java  puerto de salida (persistencia)
│   └── exception/                       excepciones de negocio
├── application/                         ZONA MEDIA
│   └── <X>ServiceImpl.java              implementa el puerto de entrada usando los de salida
└── adapter/                             ZONA EXTERNA
    ├── in/web/                          adaptador de entrada REST
    │   ├── <X>Controller.java
    │   ├── GlobalExceptionHandler.java, ErrorResponse.java
    │   └── dto/                         Request, Response y Mapper (manual)
    └── out/
        ├── persistence/
        │   └── <X>Repository.java       Spring Data JPA, implementa <X>RepositoryPort
        └── feign/                       (ms-turno y ms-mascota) clientes HTTP hacia otros microservicios
            ├── <Y>FeignClient.java      interfaz @FeignClient(name = "ms-<y>")
            ├── <Y>Response.java         DTO de consumo (copia reducida del JSON remoto)
            └── <Y>FeignAdapter.java     implementa <Y>ServicePort (puerto de salida del dominio)
```

`ms-auth` sigue la misma estructura (`Usuario` y el enum `Rol` en `domain/model`, `AuthService` y
`UsuarioRepositoryPort` como puertos), con `JwtService` junto a `AuthServiceImpl` en `application/` y
`config/SecurityConfig`. El puerto `AuthService` recibe datos simples (`username`, `password`, `rol`) y devuelve el
token como `String`: los DTOs `RegisterRequest`/`LoginRequest`/`AuthResponse` solo existen en el adaptador web.

**Regla de dependencias:** las dependencias siempre apuntan hacia adentro.

- `domain` no depende de `application` ni de `adapter`: los puertos son interfaces Java puras,
  sin Spring.
- `application` solo conoce `domain` (no importa nada de `adapter.*`).
- Los adaptadores conocen el dominio y lo usan a través de los puertos. Que un adaptador dependa
  del dominio está permitido; lo prohibido es la dirección inversa.

```
HTTP ──▶ <X>Controller ──▶ <X>Service (port in)
                                 ▲
                          <X>ServiceImpl
                                 │
                      <X>RepositoryPort (port out)
                                 ▲
                         <X>Repository (JPA) ──▶ <servicio>_db
```

### Decisiones de modelado respecto del monolito

- **`Persona` se aplanó:** era un `@MappedSuperclass` (sin tabla propia) del que heredaban `Duenio` y
  `Veterinario`. Como los microservicios no comparten clases de dominio, sus campos (nombre, apellido,
  teléfono, email) se copian en cada entidad.
- **Relaciones entre servicios por ID:** `Mascota.duenioId`, `Turno.mascotaId` y
  `Participacion.veterinarioId` son `Long`, sin `@ManyToOne`. Se pierden las listas inversas
  (`Duenio.mascotas`, `Mascota.turnos`, `Veterinario.participaciones`) y los borrados en cascada entre servicios.
- **`Participacion` vive en ms-turno:** es la entidad intermedia del muchos a muchos Turno ↔ Veterinario
  y su ciclo de vida depende del Turno. Así la regla de superposición se sigue validando localmente.
- **Endpoints reubicados:** `GET /api/duenios/{id}/mascotas` pasa a `GET /api/mascotas/duenio/{duenioId}`,
  `POST /api/duenios/{id}/mascotas` pasa a `POST /api/mascotas` con `duenioId` en el body y
  `GET /api/veterinarios/{id}/turnos` pasa a `GET /api/turnos/veterinario/{veterinarioId}`.