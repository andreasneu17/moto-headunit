import { useMemo, useState } from 'react';
import { FolderSearch, Search } from 'lucide-react';
import repoSnapshot from '../data/repoSnapshot.json';

export function RepositoryView() {
  const [search, setSearch] = useState('');
  const [extFilter, setExtFilter] = useState<string>('all');

  const topExtensions = useMemo(() => repoSnapshot.extensions.slice(0, 7), []);

  const filteredFiles = useMemo(() => {
    const q = search.trim().toLowerCase();
    return repoSnapshot.files.filter((filePath) => {
      if (extFilter !== 'all') {
        const dotIdx = filePath.lastIndexOf('.');
        const fileExt = dotIdx > filePath.lastIndexOf('/') ? filePath.slice(dotIdx).toLowerCase() : '(none)';
        if (fileExt !== extFilter) return false;
      }
      if (!q) return true;
      return filePath.toLowerCase().includes(q);
    });
  }, [search, extFilter]);

  return (
    <div className="space-y-6">
      {/* Grounded import audit summary */}
      <section className="surface-panel rounded-xl p-6 space-y-5">
        <div className="space-y-1">
          <h1 className="text-lg font-semibold" style={{ color: 'var(--text-primary)' }}>
            Imported repository inspector
          </h1>
          <p className="text-sm max-w-3xl" style={{ color: 'var(--text-secondary)' }}>
            <span className="font-mono-data">{repoSnapshot.repository}</span> (branch <span className="font-mono-data">{repoSnapshot.branch}</span>) is a native Android Gradle project. The GitHub import stopped alphabetically at <span className="font-mono-data">{repoSnapshot.lastAlphabeticalJavaFile}</span>.
          </p>
        </div>

        <div className="grid grid-cols-2 lg:grid-cols-4 gap-6 pt-4 divider-t">
          <div>
            <div className="text-xs" style={{ color: 'var(--text-muted)' }}>
              Imported files
            </div>
            <div className="mt-1 font-display text-3xl font-bold tabular-nums">
              {repoSnapshot.importedFileCount}
            </div>
          </div>
          <div>
            <div className="text-xs" style={{ color: 'var(--text-muted)' }}>
              Application ID (Moto)
            </div>
            <div className="mt-1 font-mono-data text-xs break-all" style={{ color: 'var(--text-primary)' }}>
              {repoSnapshot.motoApplicationId}
            </div>
          </div>
          <div>
            <div className="text-xs" style={{ color: 'var(--text-muted)' }}>
              Version
            </div>
            <div className="mt-1 font-mono-data text-sm" style={{ color: 'var(--text-primary)' }}>
              {repoSnapshot.versionName} (code {repoSnapshot.versionCode})
            </div>
          </div>
          <div>
            <div className="text-xs" style={{ color: 'var(--text-muted)' }}>
              Container runtime
            </div>
            <div className="mt-1 text-sm font-medium" style={{ color: 'var(--status-warn)' }}>
              Node.js web preview
            </div>
          </div>
        </div>
      </section>

      {/* Two-column breakdown: subsystems & missing paths */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-stretch">
        <section className="surface-panel rounded-xl overflow-hidden lg:col-span-7">
          <div className="px-6 py-4 divider-b">
            <h2 className="text-sm font-semibold" style={{ color: 'var(--text-primary)' }}>
              Imported subsystems
            </h2>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead>
                <tr className="divider-b text-xs" style={{ color: 'var(--text-muted)' }}>
                  <th className="px-6 py-3 text-left font-medium">Directory group</th>
                  <th className="px-6 py-3 text-right font-medium">Files</th>
                </tr>
              </thead>
              <tbody>
                {repoSnapshot.groups.map((g) => (
                  <tr key={g.group} className="divider-b last:border-b-0">
                    <td className="px-6 py-2.5 font-mono-data text-xs" style={{ color: 'var(--text-primary)' }}>
                      {g.group}
                    </td>
                    <td className="px-6 py-2.5 text-right font-mono-data text-xs" style={{ color: 'var(--text-secondary)' }}>
                      {g.count}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>

        <section className="surface-panel rounded-xl overflow-hidden lg:col-span-5">
          <div className="px-6 py-4 divider-b">
            <h2 className="text-sm font-semibold" style={{ color: 'var(--text-primary)' }}>
              Missing from truncated import
            </h2>
            <p className="text-xs mt-0.5" style={{ color: 'var(--text-muted)' }}>
              Required for a full Gradle Android build
            </p>
          </div>
          <ul className="divide-y" style={{ borderColor: 'var(--border-subtle)' }}>
            {repoSnapshot.missingPaths.map((mp) => (
              <li
                key={mp}
                className="px-6 py-2.5 font-mono-data text-xs flex items-center justify-between gap-3"
                style={{ borderColor: 'var(--border-subtle)' }}
              >
                <span style={{ color: 'var(--text-primary)' }}>{mp}</span>
                <span className="text-[11px] font-sans" style={{ color: 'var(--status-warn)' }}>
                  Not imported
                </span>
              </li>
            ))}
          </ul>
        </section>
      </div>

      {/* Live searchable file tree */}
      <section className="surface-panel rounded-xl overflow-hidden">
        <div className="px-6 py-4 divider-b space-y-4">
          <div className="flex flex-col md:flex-row md:items-center md:justify-between gap-3">
            <div className="flex items-center gap-2">
              <FolderSearch className="h-4 w-4" style={{ color: 'var(--accent)' }} />
              <h2 className="text-sm font-semibold" style={{ color: 'var(--text-primary)' }}>
                Search imported Android files
              </h2>
            </div>

            <div className="relative w-full md:w-72">
              <Search
                className="h-4 w-4 absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none"
                style={{ color: 'var(--text-muted)' }}
              />
              <input
                type="text"
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                placeholder="Filter path (e.g. CarPlay, audio)"
                className="surface-muted w-full rounded-lg pl-9 pr-3 py-2 text-xs min-h-10"
                style={{ color: 'var(--text-primary)' }}
              />
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-1.5">
            <button
              type="button"
              onClick={() => setExtFilter('all')}
              className="rounded-md px-3 py-1.5 text-xs font-mono-data cursor-pointer min-h-8"
              style={{
                backgroundColor: extFilter === 'all' ? 'var(--accent)' : 'var(--bg-surface-muted)',
                color: extFilter === 'all' ? 'var(--accent-ink)' : 'var(--text-secondary)',
              }}
            >
              all ({repoSnapshot.importedFileCount})
            </button>
            {topExtensions.map((item) => {
              const active = extFilter === item.ext;
              return (
                <button
                  key={item.ext}
                  type="button"
                  onClick={() => setExtFilter(item.ext)}
                  className="rounded-md px-3 py-1.5 text-xs font-mono-data cursor-pointer min-h-8"
                  style={{
                    backgroundColor: active ? 'var(--accent)' : 'var(--bg-surface-muted)',
                    color: active ? 'var(--accent-ink)' : 'var(--text-secondary)',
                  }}
                >
                  {item.ext} ({item.count})
                </button>
              );
            })}
          </div>
        </div>

        <div className="max-h-96 overflow-y-auto divide-y" style={{ borderColor: 'var(--border-subtle)' }}>
          {filteredFiles.length === 0 ? (
            <div className="px-6 py-8 text-sm" style={{ color: 'var(--text-secondary)' }}>
              No files match your filter.
            </div>
          ) : (
            filteredFiles.slice(0, 120).map((filePath) => (
              <div
                key={filePath}
                className="px-6 py-2 font-mono-data text-xs truncate"
                style={{ color: 'var(--text-secondary)', borderColor: 'var(--border-subtle)' }}
                title={filePath}
              >
                {filePath}
              </div>
            ))
          )}
        </div>
        {filteredFiles.length > 120 && (
          <div className="px-6 py-3 divider-t text-xs" style={{ color: 'var(--text-muted)' }}>
            Showing first 120 of {filteredFiles.length} matching files. Narrow your search to see specific paths.
          </div>
        )}
      </section>
    </div>
  );
}
