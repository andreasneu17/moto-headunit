import { useEffect, useState } from 'react';
import { TopBar } from './components/TopBar';
import { CockpitView } from './components/CockpitView';
import { RadioView } from './components/RadioView';
import { HeadsetView } from './components/HeadsetView';
import { RepositoryView } from './components/RepositoryView';
import { BuildGuideView } from './components/BuildGuideView';
import type { NavTab, SkinId, SpeedUnit } from './types';

const SKIN_STORAGE_KEY = 'moto_headunit_skin_v1';
const UNIT_STORAGE_KEY = 'moto_headunit_unit_v1';

export default function App() {
  const [activeTab, setActiveTab] = useState<NavTab>('cockpit');
  const [skin, setSkin] = useState<SkinId>(() => {
    try {
      const saved = window.localStorage.getItem(SKIN_STORAGE_KEY);
      if (saved === 'dark' || saved === 'sunlight' || saved === 'night' || saved === 'monochrome') {
        return saved;
      }
    } catch {
      // Ignore storage access errors
    }
    return 'dark';
  });

  const [unit, setUnit] = useState<SpeedUnit>(() => {
    try {
      const saved = window.localStorage.getItem(UNIT_STORAGE_KEY);
      if (saved === 'kmh' || saved === 'mph' || saved === 'kn') {
        return saved;
      }
    } catch {
      // Ignore storage access errors
    }
    return 'kmh';
  });

  useEffect(() => {
    document.documentElement.setAttribute('data-skin', skin);
    document.documentElement.classList.toggle('dark', skin !== 'sunlight');
    try {
      window.localStorage.setItem(SKIN_STORAGE_KEY, skin);
    } catch {
      // Ignore storage errors
    }
  }, [skin]);

  useEffect(() => {
    try {
      window.localStorage.setItem(UNIT_STORAGE_KEY, unit);
    } catch {
      // Ignore storage errors
    }
  }, [unit]);

  return (
    <div className="min-h-screen flex flex-col">
      <TopBar activeTab={activeTab} onSelectTab={setActiveTab} />

      <main className="mx-auto w-full max-w-6xl flex-1 px-5 py-6 sm:px-8 sm:py-8">
        {activeTab === 'cockpit' && (
          <CockpitView
            skin={skin}
            onSkinChange={setSkin}
            unit={unit}
            onUnitChange={setUnit}
            onNavigateRepo={() => setActiveTab('repository')}
            onNavigateRadio={() => setActiveTab('radio')}
            onNavigateHeadset={() => setActiveTab('headset')}
          />
        )}
        {activeTab === 'radio' && <RadioView />}
        {activeTab === 'headset' && <HeadsetView />}
        {activeTab === 'repository' && <RepositoryView />}
        {activeTab === 'build' && <BuildGuideView />}
      </main>

      <footer className="divider-t mt-8">
        <div
          className="mx-auto max-w-6xl px-5 py-5 sm:px-8 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-2 text-xs"
          style={{ color: 'var(--text-muted)' }}
        >
          <span>Moto headUnit web preview · Source branch: moto-development</span>
          <span>Original Android source files preserved under app/</span>
        </div>
      </footer>
    </div>
  );
}
