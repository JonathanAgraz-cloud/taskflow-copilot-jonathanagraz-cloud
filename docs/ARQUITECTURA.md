# Arquitectura de TaskFlow

TaskFlow es una API REST construida con Spring Boot. Su código Java vive bajo `com.taskflow` y se
organiza en capas: el controlador recibe HTTP, los servicios coordinan los casos de uso, los
repositorios acceden a datos y el modelo contiene las entidades y sus reglas. Los controladores
intercambian DTOs, no entidades JPA.

## Capas y paquetes

- `controller` — adaptadores HTTP: enlazan rutas, parámetros y cuerpos JSON con los servicios, y
  definen las respuestas. Por ejemplo, `TaskController` está en
  `src/main/java/com/taskflow/controller/TaskController.java`.
- `service` — coordina los casos de uso y aplica decisiones de flujo. `TaskService` usa
  `TaskRepository`; `ProjectService` resuelve la existencia de proyectos y sus tareas. Sus archivos
  son `src/main/java/com/taskflow/service/TaskService.java` y
  `src/main/java/com/taskflow/service/ProjectService.java`.
- `repository` — contratos de acceso a datos basados en Spring Data JPA. `TaskRepository` y
  `ProjectRepository` extienden `JpaRepository`, que proporciona operaciones como `save` y
  `findById`; sus archivos son `src/main/java/com/taskflow/repository/TaskRepository.java` y
  `src/main/java/com/taskflow/repository/ProjectRepository.java`.
- `model` — entidades y tipos del dominio. `Task` y `Project` mapean datos persistidos y agrupan
  comportamiento del negocio; por ejemplo, `src/main/java/com/taskflow/model/Task.java`.
- `dto` — contratos de entrada y salida de la API. `TaskRequest` limita los campos que el cliente
  puede enviar y `TaskResponse` define lo que recibe. Son records en
  `src/main/java/com/taskflow/dto/TaskRequest.java` y
  `src/main/java/com/taskflow/dto/TaskResponse.java`.
- `mapper` — conversión explícita entre DTOs y entidades. `TaskMapper` está en
  `src/main/java/com/taskflow/mapper/TaskMapper.java`.
- `security` y `config` — componentes y configuración transversal, incluida la cadena de filtros de
  Spring Security. `JwtAuthenticationFilter` está en
  `src/main/java/com/taskflow/security/JwtAuthenticationFilter.java` y `SecurityConfig` en
  `src/main/java/com/taskflow/config/SecurityConfig.java`.
- `advice` y `exception` — excepciones del dominio y traducción de errores a respuestas HTTP. El
  manejador global es `GlobalExceptionHandler`, en
  `src/main/java/com/taskflow/advice/GlobalExceptionHandler.java`.

## Recorrido: `POST /projects/{projectId}/tasks`

1. **Seguridad de la petición.** Antes de llegar al controlador, la cadena configurada por
   `SecurityConfig` ejecuta `JwtAuthenticationFilter`. Si la petición incluye un Bearer válido,
   identifica al usuario; si no, la cadena de autorización rechaza esta ruta protegida con `401`.
2. **Controlador y validación de entrada.** `TaskController.createTask` recibe `projectId` de la
   ruta y el JSON como `TaskRequest`. `@Valid` aplica las restricciones de Bean Validation en la
   frontera HTTP, como título no vacío y longitud entre 3 y 120, y prioridad obligatoria.
3. **Comprobación del proyecto.** El controlador consulta
   `ProjectService.buscarPorId(projectId)`. Si no existe, lanza `ProjectNotFoundException`; no se
   intenta guardar la tarea.
4. **Creación del modelo.** El controlador llama a `TaskService.crear`. Este delega la conversión a
   `TaskMapper.aEntidadNueva`, que toma el `projectId` de la ruta —no del cuerpo— y llama a
   `Task.crear`. La tarea nueva empieza con estado `TODO` e identificador aún nulo.
5. **Persistencia.** `TaskService` llama a `TaskRepository.save`. Spring Data implementa el
   repositorio mediante un proxy JPA; Hibernate inserta la entidad en la tabla `tasks`. El
   identificador generado por la base de datos vuelve en la entidad guardada. `Task` mapea
   `projectId` a `project_id` y guarda sus enums como texto.
6. **Respuesta.** `TaskController` convierte la entidad a `TaskResponse` mediante
   `TaskMapper.aResponse` y responde `201 Created`, con `Location` apuntando a `/tasks/{id}` y el
   DTO en el cuerpo.

Los errores siguen el mismo flujo hacia fuera: `GlobalExceptionHandler` convierte la validación del
DTO o una `TaskValidationException` en `400`, y una `ProjectNotFoundException` en `404`. Los
controladores no exponen la entidad JPA.

## Reglas de negocio

Las reglas propias de una tarea viven principalmente en `Task`, no en el controlador ni duplicadas
en el servicio. `Task.crear` exige un título de 3 a 120 caracteres, un proyecto y una fecha límite
que no esté en el pasado; establece el estado inicial. `Task.setStatus` impide pasar a `DONE` sin
responsable, y `Task.estaVencida` determina si una tarea está vencida. El constructor de
rehidratación conserva las invariantes permanentes, pero permite leer tareas cuya fecha ya pasó.

`TaskRequest` valida la forma del JSON antes de ejecutar el caso de uso. `TaskService` orquesta el
acceso al repositorio y traduce la excepción de transición a `TaskStateException`; esa regla de
estado termina como `422` en `GlobalExceptionHandler`. La comprobación de que el proyecto existe
para esta ruta la hace `TaskController` con `ProjectService`, antes de crear la tarea.

## Seguridad con JWT

`SecurityConfig` define las reglas globales: las rutas de autenticación, `/info`, Swagger, la
consola H2 y los recursos estáticos permitidos son públicos; el resto requiere autenticación. La
aplicación es stateless: el servidor no conserva una sesión entre peticiones.

El inicio de sesión pasa por `AuthService` y el `AuthenticationManager`, que comprueba las
credenciales contra los usuarios cargados por `JpaUserDetailsService`. Las contraseñas se almacenan
con BCrypt; si las credenciales son correctas, `JwtService` emite un token firmado con subject de
usuario y fecha de expiración. El token no cifra su contenido.

En cada petición protegida, `JwtAuthenticationFilter` lee `Authorization: Bearer <token>`,
`JwtService` verifica firma y expiración, y `JpaUserDetailsService` vuelve a cargar el usuario y sus
roles desde la base de datos. El filtro establece la autenticación en el contexto de Spring Security
antes de continuar. Un token inválido o expirado produce `401` desde el filtro; una petición sin
autenticación recibe `401` de la cadena. La falta de autorización de un usuario autenticado produce
`403`. La autorización dependiente del dueño de un proyecto, como borrar un proyecto, se aplica
aparte mediante `@PreAuthorize` y `ProjectSecurity`.

## Organización de los tests

Los tests están bajo `src/test/java/com/taskflow/`, agrupados por alcance:

- `unit` — pruebas rápidas sin contexto de Spring. `TaskServiceTest` usa Mockito para aislar el
  repositorio, y `TaskValidationTest` prueba directamente las reglas del modelo. Ejemplos:
  `src/test/java/com/taskflow/unit/TaskServiceTest.java` y
  `src/test/java/com/taskflow/unit/TaskValidationTest.java`.
- `slice` — pruebas de una capa. `TaskControllerTest` usa `@WebMvcTest` y `MockMvc` para comprobar
  rutas, validación y respuestas HTTP sin levantar JPA; `TaskRepositoryTest` usa `@DataJpaTest` y
  H2 para probar mapeos y consultas. Archivos:
  `src/test/java/com/taskflow/slice/TaskControllerTest.java` y
  `src/test/java/com/taskflow/slice/TaskRepositoryTest.java`.
- `integration` — contexto completo con `@SpringBootTest`. `SecurityRulesTest` prueba la cadena JWT
  con tokens reales, y `FlujoCompletoE2ETest` cubre un recorrido desde el registro y login hasta la
  creación de una tarea y su lectura. Sus archivos son
  `src/test/java/com/taskflow/integration/SecurityRulesTest.java` y
  `src/test/java/com/taskflow/integration/FlujoCompletoE2ETest.java`.

Las pruebas de integración que terminan en `IT`, como
`src/test/java/com/taskflow/integration/TaskRepositoryPostgresIT.java`, usan Testcontainers y no
forman parte de la ejecución normal de `mvn test`; requieren activación explícita de las pruebas
Docker.
