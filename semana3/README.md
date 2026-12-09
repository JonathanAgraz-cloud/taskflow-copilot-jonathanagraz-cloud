# Proyecto final · Semana 3 · GitHub Copilot

**Alumno:** Jonathan Pacheco Agraz · **Usuario de GitHub:** JonathanAgraz-cloud

## 1. Qué construí

| | Feature | Especificación |
|---|---|---|
| [x] | `PATCH /tasks/{id}/assignee` — cambiar el responsable | [`specs/assignee.md`](../specs/assignee.md) |

## 2. El pull request

- **URL del PR (mergeado):** https://github.com/JonathanAgraz-cloud/taskflow-copilot-jonathanagraz-cloud/pull/6
- **Commit del merge en `main`:** `38143d2 Merge pull request #6 from JonathanAgraz-cloud/feature/assignee`
- **Comentarios de Copilot code review:** 0 (veredicto: «Approval recommended», sin issues abiertos)

## 3. Cómo lo hice

| Paso | Qué hice | Evidencia |
|---|---|---|
| Rama y spec | `git switch -c feature/assignee` y copié la spec a `specs/` | `git log --oneline main..feature/assignee` (antes del merge) |
| Implementación | `copilot -p "/crear-endpoint-taskflow …"` con `gpt-6-luna` | `semana3/sesion-implementacion.md` (tiene la línea `Skill "crear-endpoint-taskflow" loaded successfully`) |
| Revisión | agente `revisor` sobre `semana3/proyecto-final.diff` | `semana3/revision.md` (termina con `Veredicto: CAMBIOS PEDIDOS`) |
| Tests | `mvn test` en verde | `Tests run: 86, Failures: 0, Errors: 0, Skipped: 0` |
| Comprobación REST | `verificar.ps1` con `casos-assignee.ps1` | sección 5 de este documento |
| Code review | Copilot en el PR | la pestaña *Files changed* del PR |

## 4. Qué hizo el agente y qué corregí yo

| # | Qué hizo mal el agente (archivo) | Quién lo detectó | Cómo quedó corregido |
|---|---|---|---|
| 1 | `ReasignarTareaControllerTest.java:94`: el `verify(...never()).reasignar(any(Task.class), any(Long.class))` usaba `any(Long.class)`, que no coincide con `null`; si se quitara `@Valid`, el test podría no detectar la llamada con `null` | revisor (`semana3/revision.md`, hallazgo 1) | Comprobé con `Select-String` que la línea 94 existía; `copilot -p` aplicó solo los hallazgos 1 y 2 y el matcher ahora admite `null` (commit `edf31d2`, `semana3/correccion-revision.md`) |
| 2 | Faltaba un test de `assigneeId: 0` en `ReasignarTareaControllerTest.java`; la spec pide 400 | revisor (hallazgo 2) | Comprobé con `Select-String` que solo había casos con 2 y 3; el mismo prompt agregó el caso (85 → 86 tests, commit `edf31d2`) y `verificar.ps1` lo confirma contra la app real |
| 3 | Sugerencia: falta un test del `401` sin token en el slice (el slice desactiva los filtros de seguridad) | revisor (hallazgo 3) | No la apliqué en el slice (era sugerencia y la decidí yo): el caso `PATCH /tasks/6/assignee sin token responde 401` ya está cubierto por `verificar.ps1` contra la app real |

Copilot code review no dejó comentarios en el PR #6, así que no hubo correcciones de esa revisión.

**Lo que el agente hizo bien a la primera:** el DTO validado, el método de reasignación en `TaskService`, el 404 y el 422 en el controller y los tests unitarios y de slice, con 85 tests en verde sin tocar ningún test que ya existía en `main`.

## 5. Comprobaciones REST

```text
Repositorio: C:\Users\Jony\taskflow-copilot-jonathanagraz-cloud
URL de la app: http://127.0.0.1:8080
Empaquetando con Maven (mvn -q package -DskipTests), tarda unos segundos...
App arrancando (PID 27608). Esperando a que /info responda...
App lista en 4 s.
[OK]    GET /tasks/overdue devuelve solo la tarea 7
[OK]    GET /tasks/unassigned devuelve las tareas 4 y 6
[OK]    GET /projects/1/summary
[OK]    GET /projects/2/summary
[OK]    GET /projects/3/summary
[OK]    GET /projects/99/summary responde 404
[OK]    GET /projects/1/summary sin token responde 401
[OK]    PATCH /tasks/4/assignee asigna a luis
[OK]    GET /tasks/4 conserva el responsable nuevo
[OK]    PATCH /tasks/4/status a DONE ahora responde 200
[OK]    PATCH /tasks/2/assignee (DONE) responde 422
[OK]    PATCH /tasks/99/assignee responde 404
[OK]    PATCH /tasks/6/assignee con {} responde 400 y nombra assigneeId
[OK]    PATCH /tasks/6/assignee con 0 responde 400
[OK]    PATCH /tasks/6/assignee sin token responde 401
App detenida (PID 27608).
[OK]    App apagada: el puerto 8080 ya no responde
RESULTADO: 16/16 OK
```

## 6. Créditos de la semana

| Qué | AI credits |
|---|---|
| Usados en diciembre según github.com (incluye semanas anteriores si usaste Copilot antes) | 329 |
| Implementación con la skill (`AI Credits` del PF-2) | 0.96 |
| Revisión del `revisor` (`AI Credits` del PF-3) | 0.57 |
| Correcciones del PF-4 y del PF-6, si hubo (`AI Credits`) | 0.41 |