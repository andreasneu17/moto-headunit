import { useEffect, useState } from 'react';
import { Bluetooth, CheckCircle2, Headphones } from 'lucide-react';
import type { PairedHeadset } from '../types';

const PREFS_KEY = 'moto_headunit_headset_prefs_v1';

const DEMO_DEVICES: PairedHeadset[] = [
  {
    id: 'helmet-primary',
    name: 'Cardo Packtalk Edge (Preview)',
    type: 'intercom',
    profile: 'HFP / A2DP / AVRCP',
    androidNote: 'Direct connect/disconnect via Companion Device Manager on Android 17+.',
  },
  {
    id: 'helmet-secondary',
    name: 'Sena 50S Mesh (Preview)',
    type: 'intercom',
    profile: 'HFP / A2DP',
    androidNote: 'Presence monitoring on Android 16+; system Bluetooth fallback on older Android.',
  },
  {
    id: 'earbuds-commute',
    name: 'Helmet Audio Speakers (Preview)',
    type: 'helmet-audio',
    profile: 'A2DP Stereo',
    androidNote: 'Classic-only headset behavior depends on system Bluetooth stack and firmware.',
  },
];

export function HeadsetView() {
  const [preferredId, setPreferredId] = useState<string>(() => {
    try {
      const p = JSON.parse(window.localStorage.getItem(PREFS_KEY) || '{}');
      return typeof p.preferredId === 'string' ? p.preferredId : DEMO_DEVICES[0].id;
    } catch {
      return DEMO_DEVICES[0].id;
    }
  });
  const [autoReconnect, setAutoReconnect] = useState<boolean>(() => {
    try {
      const p = JSON.parse(window.localStorage.getItem(PREFS_KEY) || '{}');
      return typeof p.autoReconnect === 'boolean' ? p.autoReconnect : true;
    } catch {
      return true;
    }
  });
  const [connectedId, setConnectedId] = useState<string | null>(null);

  useEffect(() => {
    try {
      window.localStorage.setItem(PREFS_KEY, JSON.stringify({ preferredId, autoReconnect }));
    } catch {
      // Ignore storage errors
    }
  }, [preferredId, autoReconnect]);

  const preferred = DEMO_DEVICES.find((d) => d.id === preferredId) ?? DEMO_DEVICES[0];

  return (
    <div className="space-y-6">
      <section className="surface-panel rounded-xl p-6 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div className="space-y-1">
          <h1 className="text-lg font-semibold flex items-center gap-2" style={{ color: 'var(--text-primary)' }}>
            <Bluetooth className="h-5 w-5" style={{ color: 'var(--accent)' }} />
            <span>Helmet &amp; intercom manager</span>
          </h1>
          <p className="text-sm" style={{ color: 'var(--text-secondary)' }}>
            UI preview of the Moto headset workflow using sample device names. Real Bluetooth pairing requires the Android APK on device hardware.
          </p>
        </div>

        <button
          type="button"
          onClick={() => setAutoReconnect((v) => !v)}
          className="surface-muted inline-flex items-center gap-2.5 rounded-lg px-4 py-2.5 text-xs font-semibold cursor-pointer min-h-10 whitespace-nowrap shrink-0"
          style={{ color: autoReconnect ? 'var(--accent)' : 'var(--text-secondary)' }}
        >
          <CheckCircle2 className="h-4 w-4" />
          <span>Auto-reconnect: {autoReconnect ? 'On' : 'Off'}</span>
        </button>
      </section>

      <section className="surface-panel rounded-xl overflow-hidden">
        <div className="px-6 py-4 divider-b">
          <h2 className="text-sm font-semibold" style={{ color: 'var(--text-primary)' }}>
            Preferred paired headset
          </h2>
          <p className="text-xs mt-0.5" style={{ color: 'var(--text-muted)' }}>
            Selected: {preferred.name} · Preference saved locally in this browser
          </p>
        </div>

        <div className="divide-y" style={{ borderColor: 'var(--border-subtle)' }}>
          {DEMO_DEVICES.map((device) => {
            const isPreferred = device.id === preferredId;
            const isConnected = device.id === connectedId;
            return (
              <div
                key={device.id}
                className="px-6 py-4 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4"
                style={{ borderColor: 'var(--border-subtle)' }}
              >
                <div className="flex items-start gap-3">
                  <Headphones className="h-5 w-5 mt-0.5 shrink-0" style={{ color: isPreferred ? 'var(--accent)' : 'var(--text-muted)' }} />
                  <div>
                    <div className="text-sm font-semibold" style={{ color: 'var(--text-primary)' }}>
                      {device.name}
                    </div>
                    <div className="text-xs mt-0.5" style={{ color: 'var(--text-muted)' }}>
                      {device.profile} · {isConnected ? 'Simulated connected' : 'Disconnected'}
                    </div>
                    <p className="text-xs mt-1" style={{ color: 'var(--text-secondary)' }}>
                      {device.androidNote}
                    </p>
                  </div>
                </div>

                <div className="flex items-center gap-2 shrink-0">
                  <button
                    type="button"
                    onClick={() => setPreferredId(device.id)}
                    className="surface-muted rounded-lg px-3 py-2 text-xs font-medium cursor-pointer min-h-9 whitespace-nowrap"
                    style={{
                      color: isPreferred ? 'var(--accent)' : 'var(--text-primary)',
                    }}
                  >
                    {isPreferred ? 'Preferred' : 'Set preferred'}
                  </button>
                  <button
                    type="button"
                    onClick={() => setConnectedId(isConnected ? null : device.id)}
                    className={isConnected ? 'surface-muted rounded-lg px-3 py-2 text-xs font-medium cursor-pointer min-h-9 whitespace-nowrap' : 'btn-accent rounded-lg px-3 py-2 text-xs font-semibold cursor-pointer min-h-9 whitespace-nowrap'}
                    style={isConnected ? { color: 'var(--text-primary)' } : undefined}
                  >
                    {isConnected ? 'Disconnect' : 'Simulate connect'}
                  </button>
                </div>
              </div>
            );
          })}
        </div>
      </section>

      <section className="surface-panel rounded-xl overflow-hidden">
        <div className="px-6 py-4 divider-b">
          <h2 className="text-sm font-semibold" style={{ color: 'var(--text-primary)' }}>
            Android version support (from README)
          </h2>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-sm">
            <thead>
              <tr className="divider-b text-xs" style={{ color: 'var(--text-muted)' }}>
                <th className="px-6 py-3 text-left font-medium">OS Version</th>
                <th className="px-6 py-3 text-left font-medium">Headset connection behavior</th>
              </tr>
            </thead>
            <tbody>
              <tr className="divider-b">
                <td className="px-6 py-3 font-medium whitespace-nowrap">Android 17+</td>
                <td className="px-6 py-3" style={{ color: 'var(--text-secondary)' }}>
                  Direct connect and disconnect after a user-approved Companion Device Manager association, plus best-effort background reconnect via presence events.
                </td>
              </tr>
              <tr className="divider-b">
                <td className="px-6 py-3 font-medium whitespace-nowrap">Android 16+</td>
                <td className="px-6 py-3" style={{ color: 'var(--text-secondary)' }}>
                  Monitors associated headset presence; Classic-only headset behavior depends on the system Bluetooth stack and firmware.
                </td>
              </tr>
              <tr>
                <td className="px-6 py-3 font-medium whitespace-nowrap">Android 6.0 – 15</td>
                <td className="px-6 py-3" style={{ color: 'var(--text-secondary)' }}>
                  Hands connection management to system Bluetooth settings while keeping preferred device and auto-reconnect settings synced.
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </div>
  );
}
