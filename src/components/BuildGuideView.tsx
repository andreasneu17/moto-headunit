import { useState } from 'react';
import { Check, Copy, Terminal } from 'lucide-react';
import repoSnapshot from '../data/repoSnapshot.json';

const COMMANDS = [
  {
    id: 'moto-apk',
    title: 'Assemble Moto debug APK',
    cmd: './gradlew :app:assembleMotoDebug',
    note: 'Output: app/build/outputs/apk/moto/debug/ · Package: com.andrerinas.headunitrevived.moto',
  },
  {
    id: 'moto-test',
    title: 'Run Moto unit tests',
    cmd: './gradlew :app:testMotoDebugUnitTest',
    note: 'Runs JVM unit tests including Robolectric checks with 1536 MB worker heap.',
  },
  {
    id: 'github-apk',
    title: 'Assemble upstream GitHub debug APK',
    cmd: './gradlew :app:assembleGithubDebug',
    note: 'Standard Open Headunit flavor targeting minSdk 16.',
  },
  {
    id: 'playstore-apk',
    title: 'Assemble Play Store debug APK',
    cmd: './gradlew :app:assemblePlaystoreDebug',
    note: 'Targets minSdk 21 with Conscrypt 2.6.1 for 16 KB alignment.',
  },
];

export function BuildGuideView() {
  const [copiedId, setCopiedId] = useState<string | null>(null);

  const handleCopy = async (id: string, cmd: string) => {
    try {
      await navigator.clipboard.writeText(cmd);
      setCopiedId(id);
      window.setTimeout(() => setCopiedId(null), 1600);
    } catch {
      setCopiedId(null);
    }
  };

  return (
    <div className="space-y-6">
      <section className="surface-panel rounded-xl p-6 space-y-2">
        <h1 className="text-lg font-semibold flex items-center gap-2" style={{ color: 'var(--text-primary)' }}>
          <Terminal className="h-5 w-5" style={{ color: 'var(--accent)' }} />
          <span>Android build &amp; flavor reference</span>
        </h1>
        <p className="text-sm max-w-3xl" style={{ color: 'var(--text-secondary)' }}>
          Commands and versions below come directly from <span className="font-mono-data">AGENTS.md</span>, <span className="font-mono-data">app/build.gradle.kts</span>, and <span className="font-mono-data">.github/workflows/build-moto-prototype.yml</span>. Run these in a full clone of the <span className="font-mono-data">moto-development</span> branch.
        </p>
      </section>

      <section className="surface-panel rounded-xl overflow-hidden">
        <div className="px-6 py-4 divider-b">
          <h2 className="text-sm font-semibold" style={{ color: 'var(--text-primary)' }}>
            Gradle commands
          </h2>
        </div>
        <div className="divide-y" style={{ borderColor: 'var(--border-subtle)' }}>
          {COMMANDS.map((item) => {
            const copied = copiedId === item.id;
            return (
              <div
                key={item.id}
                className="px-6 py-4 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3"
                style={{ borderColor: 'var(--border-subtle)' }}
              >
                <div className="space-y-1 min-w-0">
                  <div className="text-sm font-medium" style={{ color: 'var(--text-primary)' }}>
                    {item.title}
                  </div>
                  <div
                    className="font-mono-data text-xs px-3 py-2 rounded-md inline-block max-w-full overflow-x-auto"
                    style={{ backgroundColor: 'var(--bg-surface-muted)', color: 'var(--accent)' }}
                  >
                    {item.cmd}
                  </div>
                  <p className="text-xs" style={{ color: 'var(--text-muted)' }}>
                    {item.note}
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => handleCopy(item.id, item.cmd)}
                  className="surface-muted inline-flex items-center gap-1.5 rounded-lg px-3 py-2 text-xs font-medium cursor-pointer min-h-9 shrink-0 self-start sm:self-center"
                  style={{ color: 'var(--text-primary)' }}
                >
                  {copied ? <Check className="h-3.5 w-3.5" /> : <Copy className="h-3.5 w-3.5" />}
                  <span>{copied ? 'Copied' : 'Copy'}</span>
                </button>
              </div>
            );
          })}
        </div>
      </section>

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-stretch">
        <section className="surface-panel rounded-xl overflow-hidden lg:col-span-8">
          <div className="px-6 py-4 divider-b">
            <h2 className="text-sm font-semibold" style={{ color: 'var(--text-primary)' }}>
              Product flavors (distribution)
            </h2>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead>
                <tr className="divider-b text-xs" style={{ color: 'var(--text-muted)' }}>
                  <th className="px-6 py-3 text-left font-medium">Flavor</th>
                  <th className="px-4 py-3 text-left font-medium">Application ID</th>
                  <th className="px-4 py-3 text-right font-medium">minSdk</th>
                  <th className="px-4 py-3 text-right font-medium">Conscrypt</th>
                  <th className="px-6 py-3 text-left font-medium">Notes</th>
                </tr>
              </thead>
              <tbody>
                {repoSnapshot.flavors.map((fl) => (
                  <tr key={fl.name} className="divider-b last:border-b-0">
                    <td className="px-6 py-3 font-semibold whitespace-nowrap" style={{ color: fl.motoEdition ? 'var(--accent)' : 'var(--text-primary)' }}>
                      {fl.name}
                    </td>
                    <td className="px-4 py-3 font-mono-data text-xs whitespace-nowrap" style={{ color: 'var(--text-secondary)' }}>
                      {fl.applicationId}
                    </td>
                    <td className="px-4 py-3 text-right font-mono-data text-xs whitespace-nowrap">
                      {fl.minSdk}
                    </td>
                    <td className="px-4 py-3 text-right font-mono-data text-xs whitespace-nowrap" style={{ color: 'var(--text-secondary)' }}>
                      {fl.conscrypt}
                    </td>
                    <td className="px-6 py-3 text-xs" style={{ color: 'var(--text-secondary)' }}>
                      {fl.extras}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>

        <section className="surface-panel rounded-xl overflow-hidden lg:col-span-4">
          <div className="px-6 py-4 divider-b">
            <h2 className="text-sm font-semibold" style={{ color: 'var(--text-primary)' }}>
              Pinned toolchain
            </h2>
          </div>
          <dl className="divide-y" style={{ borderColor: 'var(--border-subtle)' }}>
            {repoSnapshot.toolchain.map((t) => (
              <div
                key={t.label}
                className="px-6 py-3 flex items-center justify-between gap-4 text-xs"
                style={{ borderColor: 'var(--border-subtle)' }}
              >
                <dt style={{ color: 'var(--text-muted)' }}>{t.label}</dt>
                <dd className="font-mono-data font-medium" style={{ color: 'var(--text-primary)' }}>
                  {t.value}
                </dd>
              </div>
            ))}
          </dl>
        </section>
      </div>
    </div>
  );
}
