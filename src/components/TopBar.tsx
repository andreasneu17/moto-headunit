import { useState } from 'react';
import { Check, Copy } from 'lucide-react';
import type { NavTab } from '../types';

interface TopBarProps {
  activeTab: NavTab;
  onSelectTab: (tab: NavTab) => void;
}

const NAV_ITEMS: { id: NavTab; label: string }[] = [
  { id: 'cockpit', label: 'Cockpit' },
  { id: 'radio', label: 'Radio' },
  { id: 'headset', label: 'Headset' },
  { id: 'repository', label: 'Repository' },
  { id: 'build', label: 'Build' },
];

export function TopBar({ activeTab, onSelectTab }: TopBarProps) {
  const [copied, setCopied] = useState(false);

  const handleCopyBuild = async () => {
    try {
      await navigator.clipboard.writeText('./gradlew :app:assembleMotoDebug');
      setCopied(true);
      window.setTimeout(() => setCopied(false), 1800);
    } catch {
      setCopied(false);
    }
  };

  return (
    <header
      className="sticky top-0 z-30 divider-b backdrop-blur-sm"
      style={{ backgroundColor: 'color-mix(in srgb, var(--bg-canvas) 92%, transparent)' }}
    >
      <div className="mx-auto flex h-16 max-w-6xl items-center justify-between gap-8 px-5 sm:px-8">
        <button
          type="button"
          onClick={() => onSelectTab('cockpit')}
          className="font-display text-2xl font-bold tracking-tight whitespace-nowrap shrink-0 cursor-pointer"
          style={{ color: 'var(--text-primary)' }}
        >
          Moto headUnit
        </button>

        <nav aria-label="Primary" className="hidden md:flex items-center gap-6">
          {NAV_ITEMS.map((item) => {
            const isActive = activeTab === item.id;
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => onSelectTab(item.id)}
                className="relative py-2 text-sm font-medium whitespace-nowrap shrink-0 cursor-pointer transition-colors"
                style={{ color: isActive ? 'var(--text-primary)' : 'var(--text-secondary)' }}
              >
                {item.label}
                {isActive && (
                  <span
                    className="absolute inset-x-0 bottom-0 h-0.5"
                    style={{ backgroundColor: 'var(--accent)' }}
                  />
                )}
              </button>
            );
          })}
        </nav>

        <button
          type="button"
          onClick={handleCopyBuild}
          className="btn-accent inline-flex items-center gap-2 rounded-lg px-4 py-2 text-xs font-semibold whitespace-nowrap shrink-0 cursor-pointer min-h-10"
        >
          {copied ? <Check className="h-3.5 w-3.5" /> : <Copy className="h-3.5 w-3.5" />}
          <span>{copied ? 'Copied' : 'Copy Build'}</span>
        </button>
      </div>

      {/* Compact single-row mobile nav */}
      <nav
        aria-label="Mobile sections"
        className="flex md:hidden items-center gap-1 overflow-x-auto px-4 pb-2"
      >
        {NAV_ITEMS.map((item) => {
          const isActive = activeTab === item.id;
          return (
            <button
              key={item.id}
              type="button"
              onClick={() => onSelectTab(item.id)}
              className="rounded-md px-3 py-2 text-xs font-medium whitespace-nowrap shrink-0 cursor-pointer transition-colors min-h-9"
              style={{
                backgroundColor: isActive ? 'var(--bg-surface-muted)' : 'transparent',
                color: isActive ? 'var(--text-primary)' : 'var(--text-secondary)',
              }}
            >
              {item.label}
            </button>
          );
        })}
      </nav>
    </header>
  );
}
