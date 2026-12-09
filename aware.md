Indica el motor o lenguaje si ya lo decidiste: Añade al inicio una línea como "Usa Unity (C#)", "Usa Kotlin / Android Studio" o "Usa TypeScript / Web + Capacitor" según tu stack.

Pide primero el plan: Si quieres revisar la arquitectura antes de generar archivos, añade al final: "Primero muéstrame el plan de archivos y arquitectura, y espera mi confirmación antes de escribir todo el código."

All in english

When building an Android application—especially with Kotlin and Jetpack Compose—avoiding common technical and design mistakes early saves significant debugging later.

1. Architecture & State Mistakes
   Blocking the Main (UI) Thread: Never run database queries, file exports, or network calls on the main thread. Always use Kotlin Coroutines (Dispatchers.IO or Room suspend / Flow queries) so the screen never freezes or triggers an "Application Not Responding" (ANR) crash.

Putting Logic Inside Composables: Keep calculations (such as monthly totals, category sums, and date filtering) inside your ViewModel, not inside @Composable functions. Composables should only display state and send user clicks back to the ViewModel.

Ignoring Configuration Changes: Do not store live UI state (like typed text or active filters) in plain variables inside an Activity. Use ViewModel + StateFlow (or rememberSaveable for temporary input) so rotating the phone or switching dark/light mode does not wipe the user's screen.

2. Jetpack Compose & UI Mistakes
   Re-creating Heavy Objects on Recomposition: Avoid creating objects, paint brushes, or database instances directly inside a composable body without remember. In Compose, functions re-run frequently during animations; uncached work causes stutter.

Hardcoding Sizes and Spacing: Avoid fixed pixel dimensions or rigid layouts that cut off text on smaller phones or large font settings. Use Modifier.fillMaxWidth(), weight(), FlowRow, and scrollable containers (LazyColumn).

Tiny Touch Targets: Keep interactive buttons, category chips, and icons at least 48.dp × 48.dp with 8.dp spacing between them so users do not tap the wrong option.

Overusing Animations: Do not animate every element on screen or use long durations (over 500 ms). Slow motion makes daily tasks like logging an expense feel sluggish.

3. Data & Security Mistakes
   Using Float or Double Carelessly for Money: Floating-point maths can produce rounding quirks (e.g., 19.990000000000002). Store amounts as integer pence/cents (Long) or BigDecimal, or format carefully at every boundary.

Hardcoding Currency Symbols or Date Formats: Avoid typing "£" or "MM/dd/yyyy" directly into strings. Use NumberFormat.getCurrencyInstance() and java.time formatters so the app adapts cleanly to the device's locale.

Missing Room Migrations or TypeConverters: If you change your database table fields after installing the app on a phone, Room will crash unless you update the database version and provide a migration (or fallbackToDestructiveMigration() during early testing).

Requesting Unnecessary Permissions: Do not ask for storage, location, or contacts permissions unless a feature strictly needs them. Keep local apps self-contained using app-specific storage or Android's system share/file picker (ActivityResultContracts.CreateDocument) for CSV exports.

4. Build & Scope Mistakes
   Building Too Many Features at Once: Avoid trying to code charts, CSV exports, recurring bills, and themes all before running the app. Get a minimal working loop running first (save one expense → read it back → show total), then layer features one by one.

Skipping Real-Device Testing: Do not rely only on the emulator. Test on a physical Android phone to check keyboard overlap when typing amounts, touch responsiveness, and actual animation smoothness.
