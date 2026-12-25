# Solux

<p align="center">
  <img src="./static/solux_icon_clean.svg" alt="Solux" width="96" height="96" />
</p>

<p align="center">
  <strong>Plataforma operativa para instalaciones, inventario, finanzas y atención comercial</strong><br/>
  Web pública · Backoffice · App Android de campo · Supabase
</p>

<p align="center">
  <a href="https://solux-electrical.onrender.com/"><strong>Demo en vivo → solux-electrical.onrender.com</strong></a>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Svelte_5-FF3E00?style=for-the-badge&logo=svelte&logoColor=white" alt="Svelte 5" />
  <img src="https://img.shields.io/badge/SvelteKit-FF3E00?style=for-the-badge&logo=svelte&logoColor=white" alt="SvelteKit" />
  <img src="https://img.shields.io/badge/TypeScript-3178C6?style=for-the-badge&logo=typescript&logoColor=white" alt="TypeScript" />
  <img src="https://img.shields.io/badge/Supabase-3FCF8E?style=for-the-badge&logo=supabase&logoColor=white" alt="Supabase" />
  <img src="https://img.shields.io/badge/Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/Jetpack_Compose-4285F4?style=for-the-badge&logo=android&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/Vite-646CFF?style=for-the-badge&logo=vite&logoColor=white" alt="Vite" />
  <img src="https://img.shields.io/badge/Node-%3E%3D20-339933?style=for-the-badge&logo=nodedotjs&logoColor=white" alt="Node >= 20" />
</p>

<p align="center">
  <img src="https://img.shields.io/github/actions/workflow/status/danielitoCode/solux/ci.yml?branch=master&style=flat-square&label=web%20CI" alt="Web CI" />
  <img src="https://img.shields.io/github/actions/workflow/status/danielitoCode/solux/facturador-ci.yml?branch=ui-updates&style=flat-square&label=android%20CI" alt="Android CI" />
  <img src="https://img.shields.io/github/last-commit/danielitoCode/solux/ui-updates?style=flat-square" alt="Last commit" />
  <img src="https://img.shields.io/badge/branch-ui--updates-blue?style=flat-square" alt="Branch ui-updates" />
  <img src="https://img.shields.io/badge/deploy-Render-46E3B7?style=flat-square&logo=render" alt="Render" />
  <img src="https://img.shields.io/badge/license-private-lightgrey?style=flat-square" alt="Private" />
</p>

---

## Propósito

Solux centraliza el ciclo operativo de un negocio de instalaciones (equipamiento solar / kits):

1. **Captura** — sitio público, catálogo, contacto y reservas con códigos de seguimiento `SLX-XXXXXXXX`.
2. **Gestión** — backoffice para staff (admin, support, sales): usuarios, permisos, reservas, inventario, finanzas y soporte.
3. **Ejecución en campo** — app Android (*Facturador*) para jobs, forecast de materiales, consumo, cierre financiero y facturación, con soporte offline.

Los **clientes no se autentican**. Solo el personal interno tiene sesión y permisos.

**Sitio público en producción:** [https://solux-electrical.onrender.com/](https://solux-electrical.onrender.com/)

---

## Producto

### Web pública

<p align="center">
  <img src="./docs/screenshots/web/web-home.png" alt="Solux — Home" width="800" />
</p>

<p align="center">
  <img src="./docs/screenshots/web/web-catalog.png" alt="Solux — Catálogo" width="800" />
</p>

<p align="center">
  <img src="./docs/screenshots/web/web-tracking.png" alt="Solux — Seguimiento SLX" width="800" />
</p>

| Pantalla | Archivo |
|----------|---------|
| Home | [`docs/screenshots/web/web-home.png`](./docs/screenshots/web/web-home.png) |
| Catálogo | [`docs/screenshots/web/web-catalog.png`](./docs/screenshots/web/web-catalog.png) |
| Tracking | [`docs/screenshots/web/web-tracking.png`](./docs/screenshots/web/web-tracking.png) |
| Jobs (público / listado) | [`docs/screenshots/web/web-jobs.png`](./docs/screenshots/web/web-jobs.png) |

### Backoffice

<p align="center">
  <img src="./docs/screenshots/web/web-backoffice-jobs.png" alt="Solux — BO Jobs" width="800" />
</p>

<p align="center">
  <img src="./docs/screenshots/web/web-backoffice-providers.png" alt="Solux — BO Providers" width="800" />
</p>

<p align="center">
  <img src="./docs/screenshots/web/web-supports.png" alt="Solux — Soporte" width="800" />
</p>

| Pantalla | Archivo |
|----------|---------|
| Jobs / reservas | [`docs/screenshots/web/web-backoffice-jobs.png`](./docs/screenshots/web/web-backoffice-jobs.png) |
| Providers / alcance | [`docs/screenshots/web/web-backoffice-providers.png`](./docs/screenshots/web/web-backoffice-providers.png) |
| Soporte | [`docs/screenshots/web/web-supports.png`](./docs/screenshots/web/web-supports.png) |

### Facturador (Android)

<p align="center">
  <img src="./docs/screenshots/android/android-login.png" alt="Facturador — Login" width="280" />
  &nbsp;
  <img src="./docs/screenshots/android/android-jobs.png" alt="Facturador — Jobs" width="280" />
</p>

<p align="center">
  <img src="./docs/screenshots/android/android-catalog.png" alt="Facturador — Catálogo" width="280" />
  &nbsp;
  <img src="./docs/screenshots/android/android-projects.png" alt="Facturador — Proyectos" width="280" />
</p>

| Pantalla | Archivo |
|----------|---------|
| Login | [`docs/screenshots/android/android-login.png`](./docs/screenshots/android/android-login.png) |
| Jobs | [`docs/screenshots/android/android-jobs.png`](./docs/screenshots/android/android-jobs.png) |
| Catálogo | [`docs/screenshots/android/android-catalog.png`](./docs/screenshots/android/android-catalog.png) |
| Proyectos | [`docs/screenshots/android/android-projects.png`](./docs/screenshots/android/android-projects.png) |

---

## Aplicaciones del monorepo

| Aplicación | Ubicación | Audiencia | Responsabilidad |
|------------|-----------|-----------|-----------------|
| **Web pública + Backoffice** | `src/` | Visitantes y staff | Marketing, leads, catálogo, BO operativo |
| **Facturador (Android)** | `facturador/` | Operadores / técnicos | Jobs, materiales, offline, facturas |
| **Backend BaaS** | `supabase/` | Plataforma | Auth, Postgres, RLS, migraciones, Edge Functions |

### Web (SvelteKit)

- **Público:** home, servicios, proyectos, about, catálogo, contacto, reservas, tracking.
- **Backoffice:** módulos protegidos por feature grants (`hasFeature`) y navegación condicional.
- **Deploy:** static site en [Render](https://solux-electrical.onrender.com/) (`adapter-static`, publish dir `build`, fallback `200.html`, prerender en rutas públicas).

### Facturador (Android)

- Package: `com.danielitocode.facturador`
- Stack: Kotlin, Jetpack Compose, Supabase-kt (Auth + Postgrest), Room, arquitectura por features (domain / data / infrastructure / UI).
- Capacidades clave:
  - Sesión persistente con *splash session gate* y revalidación on resume.
  - Permisos por **acción de job** (crear, forecast, consumo, cierre, etc.).
  - Forecast de materiales atómico, budget combinado, forecast read-only tras inicio de obra.
  - Cachés operativos compartidos a nivel equipo + cola offline validada contra grants.
  - Generación / impresión de facturas (PDF).

### Supabase

- Auth staff, perfiles y matriz de permisos (`user_permissions`) con realtime.
- RPCs públicas de creación + generación de tracking codes (`pgcrypto`).
- Edge Function `notify-whatsapp` (CallMeBot) para alertas de reserva / ticket / contacto / catálogo.
- Migraciones versionadas en `supabase/migrations/`.

---

## Arquitectura

### Principios

| Decisión | Motivo |
|----------|--------|
| **Clean architecture por feature** | Dominio estable; UI e infra intercambiables sin contagiar reglas de negocio. |
| **Clientes sin auth** | Reduce fricción comercial; el riesgo se concentra en RPCs públicas + RLS + rate limits. |
| **Staff con grants granulares** | Roles gruesos no bastan en campo: se autoriza por *feature* (web) y por *acción de job* (Android). |
| **Static-first en web** | SEO y coste de hosting bajos; BO como SPA vía `200.html`. |
| **Offline-first en Android** | Operación real en obra sin red continua; lease offline y mutaciones pendientes. |
| **Supabase como BaaS único** | Un backend para web y móvil: mismo contrato de datos, auth y políticas. |
| **Tracking `SLX-XXXXXXXX`** | Identificador legible para cliente y staff sin exponer UUIDs internos. |

### Capas (web)

```
src/
├── features/          # Dominio por módulo (auth, reservations, inventory, …)
│   └── <feature>/
│       ├── domain/    # entidades, use cases
│       ├── data/      # DTOs, mappers, repositorios
│       └── ui/        # componentes Svelte del feature
├── infrastructure/    # clientes Supabase, utilidades transversales
├── routes/            # SvelteKit (público + backoffice)
└── assets/
```

Aliases: `$features`, `$infrastructure` (ver `svelte.config.js`).

### Capas (Android)

```
facturador/app/src/main/java/com/danielitocode/facturador/
├── features/
│   └── <feature>/     # auth, reservations, …
│       ├── domain/
│       ├── data/      # dto, datasource, repository impl
│       └── presentation/
├── infrastructure/    # Supabase, Room, sync, pdf, security (offline lease)
└── di/                # composición de dependencias
```

### Features web actuales

`auth` · `backoffice` · `catalog` · `consumables` · `contact` · `finance` · `inventory` · `presentation` · `projects` · `reservations` · `support` · `users`

### Flujo de negocio (resumen)

```text
Lead / catálogo / contacto / reserva pública
        │  tracking SLX-…
        ▼
Backoffice (calificación, asignación, inventario)
        │
        ▼
Job en campo (Facturador)
  forecast → consumo → cierre financiero → factura
        │
        ▼
Notificaciones WhatsApp (Edge Function) + historial en Supabase
```

---

## Stack técnico

| Capa | Tecnología |
|------|------------|
| Web UI | Svelte 5, SvelteKit 2, TypeScript, Vite 6 |
| Web deploy | `@sveltejs/adapter-static` → [Render Static Site](https://solux-electrical.onrender.com/) |
| Backend | Supabase (Postgres, Auth, Realtime, Edge Functions) |
| Mobile | Kotlin, Jetpack Compose, Supabase-kt BOM, Room, Ktor |
| Tests web | Vitest, Testing Library, happy-dom |
| Tests Android | Unit + instrumented (Room, offline lease, staging auth) |
| CI | GitHub Actions: `ci.yml` (web), `facturador-ci.yml`, `facturador-e2e.yml`, staging Supabase |
| Media | Cloudinary (upload unsigned) |
| Alertas | CallMeBot WhatsApp vía Edge Function |

---

## Estructura del repositorio

```text
.
├── src/                 # SvelteKit (público + BO)
├── facturador/          # App Android
├── supabase/            # Migraciones + Edge Functions
├── docs/                # Guías operativas
│   └── screenshots/     # Capturas web + Android (README)
├── test/                # Suite Vitest (espejo de dominio/infra/UI)
├── static/ · public/    # Assets estáticos e iconos
├── .policies/           # Políticas de negocio y mapeo de permisos
├── .roadmap/            # Plan e auditoría técnica Android
├── .docs/               # Notas de actualización internas
└── .github/workflows/   # CI web + Android
```

---

## Inicio rápido

### Web

```bash
# Node >= 20
cp .env.example .env   # completar VITE_SUPABASE_* y opcionalmente Cloudinary / SITE_URL
npm ci
npm run dev            # http://localhost:5173
npm run check
npm run test
npm run build          # salida en build/ (Render publish dir)
```

Producción: [https://solux-electrical.onrender.com/](https://solux-electrical.onrender.com/)

### Android (Facturador)

```bash
cd facturador
# local.properties con SUPABASE_URL / SUPABASE_ANON_KEY (ver local.properties.example)
./gradlew :app:assembleDebug
./gradlew test
```

### Supabase

Ver [docs/SUPABASE_SETUP.md](./docs/SUPABASE_SETUP.md). Aplicar migraciones en orden antes de usar features nuevas (permisos, provider/scope de catálogo, etc.).

---

## Variables de entorno

| Variable | Ámbito | Uso |
|----------|--------|-----|
| `VITE_SUPABASE_URL` | Web | Proyecto Supabase |
| `VITE_SUPABASE_ANON_KEY` | Web | Clave anónima |
| `VITE_CLOUDINARY_CLOUD_NAME` | Web | Uploads |
| `VITE_CLOUDINARY_UPLOAD_PRESET` | Web | Preset unsigned |
| `VITE_SITE_URL` | Web | Canonical / SEO |
| `CALLMEBOT_PHONE` | Edge secret | WhatsApp |
| `CALLMEBOT_APIKEY` | Edge secret | WhatsApp |
| `NOTIFY_WEBHOOK_SECRET` | Edge secret | Header `x-notify-secret` |

Android: claves vía `local.properties` → `BuildConfig` (no embebidas en el repo).

---

## Documentación

| Documento | Contenido |
|-----------|-----------|
| [docs/SUPABASE_SETUP.md](./docs/SUPABASE_SETUP.md) | Proyecto, auth, migraciones |
| [docs/CALLMEBOT.md](./docs/CALLMEBOT.md) | Edge Function WhatsApp |
| [docs/SEO.md](./docs/SEO.md) | SEO y canonical |
| [docs/RENDER_STATIC.md](./docs/RENDER_STATIC.md) | Deploy static en Render |
| [docs/PLATFORM_UPDATES_COREV2.md](./docs/PLATFORM_UPDATES_COREV2.md) | Iteraciones de plataforma |
| [docs/ADMIN_CREATE_USER.md](./docs/ADMIN_CREATE_USER.md) | Alta de usuarios staff |
| [docs/android-offline-lease.md](./docs/android-offline-lease.md) | Lease offline Android |
| [docs/screenshots/](./docs/screenshots/) | Capturas de producto (web + Android) |
| [.policies/backendPermissionMapping.md](./.policies/backendPermissionMapping.md) | Mapa de permisos backend |
| [.policies/bussinessPolicies.md](./.policies/bussinessPolicies.md) | Políticas de negocio |
| [.roadmap/androidTechnicalAudit.md](./.roadmap/androidTechnicalAudit.md) | Auditoría técnica Android |

---

## Estado actual y deudas de implementación

> Rama de trabajo activa: **`ui-updates`**. `master` está protegido (PR + status check `check`) y aún no incorpora todo el trabajo de permisos finos / Android de esta rama.

### Completado (disponible en `ui-updates`)

- [x] Arquitectura por features + capas en web y Android
- [x] Sitio público con SEO / prerender / adapter-static
- [x] Deploy en Render: [solux-electrical.onrender.com](https://solux-electrical.onrender.com/)
- [x] Tracking codes públicos y formularios de captura estables
- [x] Notificaciones WhatsApp (CallMeBot Edge Function)
- [x] Lead source / intent, CTAs de catálogo, provider + scope en catálogo
- [x] Permisos por usuario (schema + realtime + BO Usuarios + nav por `hasFeature`)
- [x] Auth Android con caché de sesión y permisos
- [x] Grants por acción de job en Facturador (UI + ViewModels + offline queue)
- [x] Splash session gate y sesión Supabase persistente
- [x] Forecast atómico, budget combinado, paneles forecast vs consumo
- [x] Cachés team-wide (reservas / materials / invoices) con ajustes Room
- [x] Flujo de cambio de email verificado (alineado a semántica admin Supabase)
- [x] CI web + pipelines Android (unit / e2e / staging)
- [x] Screenshots de producto en `docs/screenshots/`

### Deuda activa (priorizada)

| Prioridad | Ítem | Notas |
|-----------|------|--------|
| **P0** | Merge de `ui-updates` → `master` | Rama larga; conviene PRs temáticos (permisos/auth · Android jobs/forecast) + squash por feature |
| **P0** | QA matriz grants web ↔ Android | Misma semántica de acciones; evitar drift BO vs app |
| **P0** | QA E2E email change | Request → verify → sync perfil/sesión; evitar dobles llamadas |
| **P1** | Contrato documentado de grants | Enum/tabla única referenciada por web y Kotlin |
| **P1** | Auditoría RLS + aislamiento de caché local | Room team-wide no está protegido por RLS del servidor |
| **P1** | Edge Function *create user* | Documentado como siguiente paso del módulo Usuarios |
| **P2** | Ramas satélite abiertas | `feat/invoice-branding-issuer-contact`, `feat/reservation-flow-integrity`, `fix/print-invoices-layout` |
| **P2** | Historial denso de micro-commits | Ruido para bisect/review; normalizar en merge |
| **P2** | Cobertura de tests | Suite existe; ampliar casos críticos de permisos y sync offline |
| **P3** | Branding / layout de impresión de facturas | Trabajo paralelo en ramas feat/fix |

### Fuera de alcance reciente

- Canal `/facebook` / ads: cancelado (sin presupuesto).

---

## CI y calidad

```bash
# Web
npm run check          # svelte-check + sync
npm run test           # Vitest
npm run build          # adapter-static

# Android (desde facturador/)
./gradlew test
# instrumented / staging: ver workflows facturador-*
```

Workflows:

- `.github/workflows/ci.yml` — `npm ci` + check + build + test (web)
- `.github/workflows/facturador-ci.yml`
- `.github/workflows/facturador-e2e.yml`
- `.github/workflows/facturador-supabase-staging.yml`

---

## Contribución (flujo actual)

1. Trabajar sobre `ui-updates` (o rama feature corta desde ella).
2. Commits convencionales: `feat|fix|test|docs|refactor(scope): …`
3. PR hacia `master` cuando el bloque esté QA’d (master exige PR + check).
4. No force-push a `master`.

---

## Licencia

Repositorio privado. Todos los derechos reservados.

---

<p align="center">
  <img src="./public/solux_icon_clean.svg" alt="Solux" width="40" />
  <br/>
  <sub>Solux — operaciones, de punta a punta</sub>
  <br/>
  <sub><a href="https://solux-electrical.onrender.com/">solux-electrical.onrender.com</a></sub>
</p>


Consulta [docs/MVP_READINESS_AND_RELEASE_PLAN.md](./docs/MVP_READINESS_AND_RELEASE_PLAN.md) para criterios de MVP y release.
