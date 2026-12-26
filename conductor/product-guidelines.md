# Product Guidelines

## Architecture & UI Principles

- **MVI over MVVM for Compose (`CloudStream 4`):** Expose a single immutable UI state (prefer `PersistentList` / immutable collections, `val`, dependency injection, and composition) and handle user input via sealed event/action types.
- **Shared Module Boundaries (`shared/`):** Contains shared Compose UI components, theming, and detached ViewModels. Never put entire platform-specific screens, plugin APIs, or Android XML layouts inside `shared/`.
- **Visual Style:** Clean Material 3 with rounded corners and light/dark theme support. Avoid glassmorphism, heavy runtime blur, or unnecessary dynamic shadows on Android TV cards.
- **Resources:** Prefer XML Vector Drawables over `ImageVector` or `.svg` for UI icons; keep raster drawables right-sized and compressed.

## Stability & Compatibility Rules

- **Plugin Binary Compatibility:** `:library` public APIs must remain binary-compatible (`./gradlew library:checkKotlinAbi`). New APIs must be annotated with `@Prerelease`.
- **No Destructive R8 Minification on `:app`:** Keep `isMinifyEnabled = false` on `:app` so dynamically loaded `.cs3` DEX plugins never fail with `NoSuchMethodError` or `NoClassDefFoundError`.
- **Surgical, Behavior-Preserving Refactors:** Follow Karpathy guidelines — touch only what is necessary, prove defects before editing, and avoid speculative abstractions.
