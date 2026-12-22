const STACK_VERSIONS = [
  { label: 'Gradle Wrapper', value: '9.3.1' },
  { label: 'Android Gradle Plugin', value: '9.1.1' },
  { label: 'Kotlin', value: '2.2.10' },
  { label: 'Compose BOM', value: '2024.09.00' },
  { label: 'compileSdk / targetSdk', value: '36 (minor 1) / 36' },
  { label: 'minSdk', value: '24' },
  { label: 'CI JDK / Compile Target', value: 'JDK 21 / Java 11' },
];

const TEMPLATE_FILES = [
  '.github/workflows/build.yml',
  'gradle/libs.versions.toml',
  'gradle/wrapper/gradle-wrapper.jar',
  'gradle/wrapper/gradle-wrapper.properties',
  'gradlew',
  'gradle.properties',
  'settings.gradle.kts',
  'build.gradle.kts',
  'version.properties',
  'app/build.gradle.kts',
  'app/proguard-rules.pro',
  'app/src/main/AndroidManifest.xml',
  'app/src/main/res/drawable/ic_launcher_background.xml',
  'app/src/main/res/drawable/ic_launcher_foreground.xml',
  'app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml',
  'app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml',
  'app/src/main/java/{{PACKAGE_PATH}}/MainActivity.kt',
  'app/src/main/java/{{PACKAGE_PATH}}/ui/theme/Theme.kt',
  'app/src/main/java/{{PACKAGE_PATH}}/ui/components/CommonComponents.kt',
  'app/src/main/java/{{PACKAGE_PATH}}/ui/navigation/AppNavigation.kt',
  'app/src/main/java/{{PACKAGE_PATH}}/updater/AppUpdateManager.kt',
  'app/src/main/java/{{PACKAGE_PATH}}/updater/AutoUpdateDialog.kt',
  'app/src/main/java/{{PACKAGE_PATH}}/utils/GitHubReleaseChecker.kt',
  'app/src/main/java/{{PACKAGE_PATH}}/utils/NetworkObserver.kt',
  'app/src/main/java/{{PACKAGE_PATH}}/utils/ThemeManager.kt',
  'app/src/main/java/{{PACKAGE_PATH}}/utils/PermissionHelper.kt',
  'app/src/main/java/{{PACKAGE_PATH}}/utils/AppHelpers.kt',
  'app/src/main/java/{{PACKAGE_PATH}}/utils/CrashHandler.kt',
];

const PLACEHOLDERS = [
  '{{APP_NAME}}',
  '{{PACKAGE_NAME}}',
  '{{PACKAGE_PATH}}',
  '{{PRIMARY_COLOR_HEX}}',
  '{{ACCENT_COLOR_HEX}}',
  '{{ICON_BG_HEX}}',
  '{{ENABLE_UPDATER}}',
  '{{NAV_STYLE}}',
];

export default function App() {
  return (
    <main className="min-h-screen bg-zinc-950 text-zinc-100 px-6 py-12">
      <div className="mx-auto max-w-4xl space-y-10">
        <header className="space-y-2 border-b border-zinc-800 pb-6">
          <h1 className="text-2xl font-semibold tracking-tight text-white">
            SupinoRatcher — Android Golden Master Template
          </h1>
          <p className="text-sm text-zinc-400">
            Minimal preview host so the workspace dev server runs cleanly. All Android template files live untouched in{' '}
            <code className="text-zinc-200">app/</code>, <code className="text-zinc-200">gradle/</code>, and{' '}
            <code className="text-zinc-200">.github/workflows/build.yml</code>.
          </p>
        </header>

        <section className="space-y-3">
          <h2 className="text-sm font-medium uppercase tracking-wider text-zinc-400">
            Verified Stack Versions
          </h2>
          <dl className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            {STACK_VERSIONS.map((item) => (
              <div
                key={item.label}
                className="flex items-center justify-between border border-zinc-800 bg-zinc-900/60 px-4 py-3 text-sm"
              >
                <dt className="text-zinc-400">{item.label}</dt>
                <dd className="font-mono text-zinc-100">{item.value}</dd>
              </div>
            ))}
          </dl>
        </section>

        <section className="space-y-3">
          <h2 className="text-sm font-medium uppercase tracking-wider text-zinc-400">
            Template Placeholders
          </h2>
          <div className="flex flex-wrap gap-2">
            {PLACEHOLDERS.map((token) => (
              <code
                key={token}
                className="border border-zinc-800 bg-zinc-900 px-2.5 py-1 text-xs text-zinc-200"
              >
                {token}
              </code>
            ))}
          </div>
        </section>

        <section className="space-y-3">
          <h2 className="text-sm font-medium uppercase tracking-wider text-zinc-400">
            Template Files ({TEMPLATE_FILES.length})
          </h2>
          <ul className="divide-y divide-zinc-800/80 border border-zinc-800 bg-zinc-900/40 font-mono text-xs text-zinc-300">
            {TEMPLATE_FILES.map((filePath) => (
              <li key={filePath} className="px-4 py-2">
                {filePath}
              </li>
            ))}
          </ul>
        </section>
      </div>
    </main>
  );
}
