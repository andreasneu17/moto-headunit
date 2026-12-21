import { useEffect, useRef, useState } from 'react';
import {
  Bluetooth,
  Gauge,
  Navigation,
  Pause,
  Play,
  RotateCcw,
  Save,
  Smartphone,
  Trash2,
  Usb,
  Wifi,
} from 'lucide-react';
import {
  UNIT_CONFIG,
  formatDuration,
  skinLabel,
  type SavedTrip,
  type SkinId,
  type SpeedUnit,
} from '../types';

interface CockpitViewProps {
  skin: SkinId;
  onSkinChange: (skin: SkinId) => void;
  unit: SpeedUnit;
  onUnitChange: (unit: SpeedUnit) => void;
  onNavigateRepo: () => void;
  onNavigateRadio: () => void;
  onNavigateHeadset: () => void;
}

const STORAGE_TRIPS_KEY = 'moto_headunit_trips_v1';
const STORAGE_ACTIVE_TRIP_KEY = 'moto_headunit_active_trip_v1';
const SKINS: SkinId[] = ['dark', 'sunlight', 'night', 'monochrome'];
const UNITS: SpeedUnit[] = ['kmh', 'mph', 'kn'];
const PRESETS_KMH = [0, 50, 80, 110];

interface ActiveTripState {
  running: boolean;
  durationSec: number;
  distanceKm: number;
  maxSpeedKmh: number;
}

function loadTrips(): SavedTrip[] {
  try {
    const raw = window.localStorage.getItem(STORAGE_TRIPS_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

function loadActiveTrip(): ActiveTripState {
  try {
    const raw = window.localStorage.getItem(STORAGE_ACTIVE_TRIP_KEY);
    if (!raw) return { running: false, durationSec: 0, distanceKm: 0, maxSpeedKmh: 0 };
    const p = JSON.parse(raw);
    return {
      running: false,
      durationSec: Number(p.durationSec) || 0,
      distanceKm: Number(p.distanceKm) || 0,
      maxSpeedKmh: Number(p.maxSpeedKmh) || 0,
    };
  } catch {
    return { running: false, durationSec: 0, distanceKm: 0, maxSpeedKmh: 0 };
  }
}

export function CockpitView({
  skin,
  onSkinChange,
  unit,
  onUnitChange,
  onNavigateRepo,
  onNavigateRadio,
  onNavigateHeadset,
}: CockpitViewProps) {
  const [speedSource, setSpeedSource] = useState<'preview' | 'gps'>('preview');
  const [simulatedKmh, setSimulatedKmh] = useState<number>(0);
  const [gpsKmh, setGpsKmh] = useState<number | null>(null);
  const [gpsMessage, setGpsMessage] = useState<string>('');
  const [trip, setTrip] = useState<ActiveTripState>(() => loadActiveTrip());
  const [savedTrips, setSavedTrips] = useState<SavedTrip[]>(() => loadTrips());
  const [selectedLink, setSelectedLink] = useState<'usb' | 'wifi' | 'self'>('wifi');

  const currentSpeedKmh = speedSource === 'gps' ? (gpsKmh ?? 0) : simulatedKmh;
  const speedRef = useRef(currentSpeedKmh);
  speedRef.current = currentSpeedKmh;

  // Persist trip state
  useEffect(() => {
    try {
      window.localStorage.setItem(
        STORAGE_ACTIVE_TRIP_KEY,
        JSON.stringify({
          durationSec: trip.durationSec,
          distanceKm: trip.distanceKm,
          maxSpeedKmh: trip.maxSpeedKmh,
        })
      );
    } catch {
      // Ignore storage quota failures
    }
  }, [trip.durationSec, trip.distanceKm, trip.maxSpeedKmh]);

  useEffect(() => {
    try {
      window.localStorage.setItem(STORAGE_TRIPS_KEY, JSON.stringify(savedTrips));
    } catch {
      // Ignore storage quota failures
    }
  }, [savedTrips]);

  // Trip ticker
  useEffect(() => {
    if (!trip.running) return;
    const id = window.setInterval(() => {
      const spd = speedRef.current;
      setTrip((prev) => ({
        ...prev,
        durationSec: prev.durationSec + 1,
        distanceKm: prev.distanceKm + spd / 3600,
        maxSpeedKmh: Math.max(prev.maxSpeedKmh, spd),
      }));
    }, 1000);
    return () => window.clearInterval(id);
  }, [trip.running]);

  // Browser GPS watcher when explicitly requested
  useEffect(() => {
    if (speedSource !== 'gps') {
      setGpsMessage('');
      return;
    }
    if (!('geolocation' in navigator)) {
      setGpsMessage('Geolocation is not available in this browser. Using preview slider instead.');
      setSpeedSource('preview');
      return;
    }
    setGpsMessage('Waiting for GPS fix from browser...');
    const watchId = navigator.geolocation.watchPosition(
      (pos) => {
        const mps = pos.coords.speed;
        const kmh = typeof mps === 'number' && !Number.isNaN(mps) && mps >= 0 ? mps * 3.6 : 0;
        setGpsKmh(kmh);
        setGpsMessage(
          `GPS active · ±${Math.round(pos.coords.accuracy)} m accuracy${mps === null ? ' (stationary speed unavailable)' : ''}`
        );
      },
      (err) => {
        setGpsMessage(`GPS unavailable (${err.message}). Switched back to preview speed.`);
        setSpeedSource('preview');
      },
      { enableHighAccuracy: true, maximumAge: 1000, timeout: 10000 }
    );
    return () => navigator.geolocation.clearWatch(watchId);
  }, [speedSource]);

  const u = UNIT_CONFIG[unit];
  const displaySpeed = currentSpeedKmh * u.speedFactor;
  const displayDistance = trip.distanceKm * u.distFactor;
  const displayMax = trip.maxSpeedKmh * u.speedFactor;
  const avgKmh = trip.durationSec > 0 ? trip.distanceKm / (trip.durationSec / 3600) : 0;
  const displayAvg = avgKmh * u.speedFactor;

  const progress = Math.min(1, Math.max(0, displaySpeed / u.maxDial));
  const arcLength = 351.86; // 240 deg arc on r=84
  const dashOffset = arcLength * (1 - progress);

  const handleResetTrip = () => {
    setTrip({ running: false, durationSec: 0, distanceKm: 0, maxSpeedKmh: 0 });
  };

  const handleSaveTrip = () => {
    if (trip.durationSec < 1 && trip.distanceKm <= 0) return;
    const entry: SavedTrip = {
      id: `${Date.now()}`,
      endedAt: new Date().toLocaleString([], {
        month: 'short',
        day: 'numeric',
        hour: '2-digit',
        minute: '2-digit',
      }),
      durationSec: trip.durationSec,
      distanceKm: trip.distanceKm,
      maxSpeedKmh: trip.maxSpeedKmh,
      avgSpeedKmh: avgKmh,
    };
    setSavedTrips((prev) => [entry, ...prev].slice(0, 10));
    setTrip({ running: false, durationSec: 0, distanceKm: 0, maxSpeedKmh: 0 });
  };

  const handleDeleteTrip = (id: string) => {
    setSavedTrips((prev) => prev.filter((t) => t.id !== id));
  };

  const linkDetails = {
    usb: {
      title: 'Wired USB (AOA / CarPlay)',
      body: 'Uses USB host mode with Open Headunit native transport or Carlinkit/AutoKit dongles. Requires real Android USB hardware.',
    },
    wifi: {
      title: 'Wireless (Native / Headunit Server)',
      body: 'Supports Wi-Fi Direct, Headunit Hotspot, or developer Headunit Server loopback. On AA 17.4+, prefer Native Mode or Headunit Server.',
    },
    self: {
      title: 'Self Mode (On-Device)',
      body: 'Runs projection on the same device. Note: AA 17.4+ restricts legacy wireless triggers without root or Headunit Server.',
    },
  };

  return (
    <div className="space-y-6">
      {/* Honest import notice banner — flat single-elevation hairline container */}
      <div className="surface-panel rounded-xl px-5 py-4 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
        <div className="space-y-0.5">
          <h1 className="text-base font-semibold" style={{ color: 'var(--text-primary)' }}>
            Interactive web preview for Moto headUnit
          </h1>
          <p className="text-sm" style={{ color: 'var(--text-secondary)' }}>
            The imported repository (<span className="font-mono-data">andreasneu17/moto-headunit</span>) is a native Android app truncated at 999 files. All Android files remain untouched under <span className="font-mono-data">app/</span>.
          </p>
        </div>
        <button
          type="button"
          onClick={onNavigateRepo}
          className="surface-muted rounded-lg px-4 py-2 text-xs font-semibold whitespace-nowrap shrink-0 cursor-pointer min-h-10 transition-opacity hover:opacity-85"
          style={{ color: 'var(--text-primary)' }}
        >
          Inspect Import Details
        </button>
      </div>

      {/* Controls row: 4 Skins + Unit Selector */}
      <div className="flex flex-col lg:flex-row lg:items-center lg:justify-between gap-4">
        <div className="flex flex-wrap items-center gap-2">
          <span className="text-xs font-medium mr-1" style={{ color: 'var(--text-muted)' }}>
            Moto skin
          </span>
          <div className="surface-panel inline-flex items-center gap-1 rounded-lg p-1">
            {SKINS.map((s) => {
              const active = skin === s;
              return (
                <button
                  key={s}
                  type="button"
                  onClick={() => onSkinChange(s)}
                  className="rounded-md px-3 py-1.5 text-xs font-medium whitespace-nowrap shrink-0 cursor-pointer min-h-9 transition-colors"
                  style={{
                    backgroundColor: active ? 'var(--accent)' : 'transparent',
                    color: active ? 'var(--accent-ink)' : 'var(--text-secondary)',
                  }}
                >
                  {skinLabel(s)}
                </button>
              );
            })}
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <span className="text-xs font-medium mr-1" style={{ color: 'var(--text-muted)' }}>
            Units
          </span>
          <div className="surface-panel inline-flex items-center gap-1 rounded-lg p-1">
            {UNITS.map((code) => {
              const active = unit === code;
              return (
                <button
                  key={code}
                  type="button"
                  onClick={() => onUnitChange(code)}
                  className="rounded-md px-3 py-1.5 text-xs font-medium whitespace-nowrap shrink-0 cursor-pointer min-h-9 transition-colors"
                  style={{
                    backgroundColor: active ? 'var(--bg-surface-muted)' : 'transparent',
                    color: active ? 'var(--text-primary)' : 'var(--text-secondary)',
                  }}
                >
                  {UNIT_CONFIG[code].label}
                </button>
              );
            })}
          </div>
        </div>
      </div>

      {/* Main 2-column Cockpit Split */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-stretch">
        {/* Dominant focal anchor: Speedometer gauge */}
        <section className="surface-panel rounded-xl p-6 lg:col-span-7 flex flex-col justify-between gap-6">
          <div className="flex items-center justify-between gap-4">
            <div className="flex items-center gap-2">
              <Gauge className="h-4 w-4" style={{ color: 'var(--accent)' }} />
              <h2 className="text-sm font-semibold" style={{ color: 'var(--text-primary)' }}>
                Speedometer
              </h2>
            </div>

            <div className="inline-flex items-center gap-1 rounded-lg p-1 surface-muted">
              <button
                type="button"
                onClick={() => setSpeedSource('preview')}
                className="rounded px-3 py-1 text-xs font-medium whitespace-nowrap shrink-0 cursor-pointer min-h-8"
                style={{
                  backgroundColor: speedSource === 'preview' ? 'var(--bg-surface)' : 'transparent',
                  color: speedSource === 'preview' ? 'var(--text-primary)' : 'var(--text-secondary)',
                }}
              >
                Preview slider
              </button>
              <button
                type="button"
                onClick={() => setSpeedSource('gps')}
                className="inline-flex items-center gap-1.5 rounded px-3 py-1 text-xs font-medium whitespace-nowrap shrink-0 cursor-pointer min-h-8"
                style={{
                  backgroundColor: speedSource === 'gps' ? 'var(--bg-surface)' : 'transparent',
                  color: speedSource === 'gps' ? 'var(--text-primary)' : 'var(--text-secondary)',
                }}
              >
                <Navigation className="h-3 w-3" />
                <span>Browser GPS</span>
              </button>
            </div>
          </div>

          <div className="flex flex-col items-center justify-center py-2">
            <div className="relative flex items-center justify-center w-64 h-56 sm:w-72 sm:h-60">
              <svg viewBox="0 0 220 200" className="w-full h-full" aria-hidden="true">
                <path
                  d="M 37.25 142 A 84 84 0 1 1 182.75 142"
                  fill="none"
                  stroke="var(--track)"
                  strokeWidth="14"
                  strokeLinecap="round"
                />
                <path
                  d="M 37.25 142 A 84 84 0 1 1 182.75 142"
                  fill="none"
                  stroke="var(--accent)"
                  strokeWidth="14"
                  strokeLinecap="round"
                  strokeDasharray={arcLength}
                  strokeDashoffset={dashOffset}
                  style={{ transition: 'stroke-dashoffset 180ms cubic-bezier(0.16, 1, 0.3, 1)' }}
                />
              </svg>
              <div className="absolute inset-0 flex flex-col items-center justify-center pt-3">
                <span
                  className="font-display text-7xl sm:text-8xl font-bold leading-none tabular-nums"
                  style={{ color: 'var(--text-primary)' }}
                >
                  {Math.round(displaySpeed)}
                </span>
                <span
                  className="mt-1 text-sm font-medium tracking-wide"
                  style={{ color: 'var(--text-secondary)' }}
                >
                  {u.speedUnit}
                </span>
              </div>
            </div>
          </div>

          {speedSource === 'preview' ? (
            <div className="space-y-3 pt-2 divider-t">
              <div className="flex items-center justify-between text-xs" style={{ color: 'var(--text-secondary)' }}>
                <label htmlFor="speed-slider">Simulated road speed</label>
                <span className="font-mono-data">
                  {Math.round(displaySpeed)} / {u.maxDial} {u.speedUnit}
                </span>
              </div>
              <input
                id="speed-slider"
                type="range"
                min={0}
                max={180}
                step={1}
                value={simulatedKmh}
                onChange={(e) => setSimulatedKmh(Number(e.target.value))}
                className="moto-slider w-full"
              />
              <div className="flex flex-wrap items-center gap-2">
                {PRESETS_KMH.map((preset) => {
                  const val = Math.round(preset * u.speedFactor);
                  return (
                    <button
                      key={preset}
                      type="button"
                      onClick={() => setSimulatedKmh(preset)}
                      className="surface-muted rounded-md px-3 py-1.5 text-xs font-mono-data cursor-pointer min-h-9 transition-opacity hover:opacity-85"
                      style={{ color: 'var(--text-primary)' }}
                    >
                      {val} {u.speedUnit}
                    </button>
                  );
                })}
              </div>
            </div>
          ) : (
            <p className="text-xs pt-3 divider-t" style={{ color: 'var(--text-secondary)' }}>
              {gpsMessage || 'Browser GPS enabled.'}
            </p>
          )}
        </section>

        {/* Trip Computer & quick navigation */}
        <section className="surface-panel rounded-xl p-6 lg:col-span-5 flex flex-col justify-between gap-6">
          <div className="space-y-5">
            <div className="flex items-center justify-between gap-3">
              <h2 className="text-sm font-semibold" style={{ color: 'var(--text-primary)' }}>
                Trip computer
              </h2>
              <span className="text-xs font-medium" style={{ color: trip.running ? 'var(--accent)' : 'var(--text-muted)' }}>
                {trip.running ? 'Recording' : 'Paused'}
              </span>
            </div>

            <div className="grid grid-cols-2 gap-x-6 gap-y-5">
              <div>
                <div className="text-xs" style={{ color: 'var(--text-muted)' }}>
                  Distance
                </div>
                <div className="mt-1 font-display text-4xl font-bold tabular-nums leading-none">
                  {displayDistance.toFixed(2)}
                </div>
                <div className="mt-1 text-xs" style={{ color: 'var(--text-secondary)' }}>
                  {u.distUnit}
                </div>
              </div>
              <div>
                <div className="text-xs" style={{ color: 'var(--text-muted)' }}>
                  Elapsed time
                </div>
                <div className="mt-1 font-display text-4xl font-bold tabular-nums leading-none">
                  {formatDuration(trip.durationSec)}
                </div>
                <div className="mt-1 text-xs" style={{ color: 'var(--text-secondary)' }}>
                  mm:ss
                </div>
              </div>
              <div>
                <div className="text-xs" style={{ color: 'var(--text-muted)' }}>
                  Average speed
                </div>
                <div className="mt-1 font-display text-3xl font-semibold tabular-nums leading-none">
                  {displayAvg.toFixed(1)}
                </div>
                <div className="mt-1 text-xs" style={{ color: 'var(--text-secondary)' }}>
                  {u.speedUnit}
                </div>
              </div>
              <div>
                <div className="text-xs" style={{ color: 'var(--text-muted)' }}>
                  Max speed
                </div>
                <div className="mt-1 font-display text-3xl font-semibold tabular-nums leading-none">
                  {displayMax.toFixed(1)}
                </div>
                <div className="mt-1 text-xs" style={{ color: 'var(--text-secondary)' }}>
                  {u.speedUnit}
                </div>
              </div>
            </div>

            <div className="flex flex-wrap items-center gap-2 pt-2">
              <button
                type="button"
                onClick={() => setTrip((prev) => ({ ...prev, running: !prev.running }))}
                className="btn-accent inline-flex items-center justify-center gap-2 rounded-lg px-4 py-2.5 text-sm font-semibold cursor-pointer flex-1 min-h-11 whitespace-nowrap"
              >
                {trip.running ? <Pause className="h-4 w-4" /> : <Play className="h-4 w-4" />}
                <span>{trip.running ? 'Pause' : 'Start'}</span>
              </button>
              <button
                type="button"
                onClick={handleSaveTrip}
                disabled={trip.durationSec < 1 && trip.distanceKm <= 0}
                className="surface-muted inline-flex items-center justify-center gap-2 rounded-lg px-4 py-2.5 text-sm font-medium cursor-pointer min-h-11 whitespace-nowrap disabled:opacity-40 disabled:cursor-not-allowed"
                style={{ color: 'var(--text-primary)' }}
              >
                <Save className="h-4 w-4" />
                <span>Save</span>
              </button>
              <button
                type="button"
                onClick={handleResetTrip}
                className="surface-muted inline-flex items-center justify-center gap-2 rounded-lg px-3 py-2.5 text-sm font-medium cursor-pointer min-h-11 whitespace-nowrap"
                style={{ color: 'var(--text-secondary)' }}
                aria-label="Reset trip"
              >
                <RotateCcw className="h-4 w-4" />
              </button>
            </div>
          </div>

          <div className="pt-4 divider-t grid grid-cols-2 gap-3">
            <button
              type="button"
              onClick={onNavigateRadio}
              className="surface-muted rounded-lg px-4 py-3 text-left cursor-pointer transition-opacity hover:opacity-85 min-h-12"
            >
              <div className="text-xs font-semibold" style={{ color: 'var(--text-primary)' }}>
                Radio &amp; Audio
              </div>
              <div className="text-xs mt-0.5" style={{ color: 'var(--text-muted)' }}>
                Radio Browser deck
              </div>
            </button>
            <button
              type="button"
              onClick={onNavigateHeadset}
              className="surface-muted rounded-lg px-4 py-3 text-left cursor-pointer transition-opacity hover:opacity-85 min-h-12"
            >
              <div className="text-xs font-semibold flex items-center gap-1.5" style={{ color: 'var(--text-primary)' }}>
                <Bluetooth className="h-3.5 w-3.5" style={{ color: 'var(--accent)' }} />
                <span>Intercom</span>
              </div>
              <div className="text-xs mt-0.5" style={{ color: 'var(--text-muted)' }}>
                Paired headset prefs
              </div>
            </button>
          </div>
        </section>
      </div>

      {/* Connection Modes row */}
      <section className="surface-panel rounded-xl p-6 space-y-4">
        <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
          <div>
            <h2 className="text-sm font-semibold" style={{ color: 'var(--text-primary)' }}>
              Projection connection modes
            </h2>
            <p className="text-xs mt-0.5" style={{ color: 'var(--text-muted)' }}>
              From Open Headunit README · Hardware USB, Wi-Fi Direct, and Bluetooth require the Android APK.
            </p>
          </div>
          <div className="inline-flex items-center gap-1 rounded-lg p-1 surface-muted self-start sm:self-auto">
            <button
              type="button"
              onClick={() => setSelectedLink('usb')}
              className="inline-flex items-center gap-1.5 rounded px-3 py-1.5 text-xs font-medium cursor-pointer min-h-9 whitespace-nowrap"
              style={{
                backgroundColor: selectedLink === 'usb' ? 'var(--bg-surface)' : 'transparent',
                color: selectedLink === 'usb' ? 'var(--text-primary)' : 'var(--text-secondary)',
              }}
            >
              <Usb className="h-3.5 w-3.5" />
              <span>USB</span>
            </button>
            <button
              type="button"
              onClick={() => setSelectedLink('wifi')}
              className="inline-flex items-center gap-1.5 rounded px-3 py-1.5 text-xs font-medium cursor-pointer min-h-9 whitespace-nowrap"
              style={{
                backgroundColor: selectedLink === 'wifi' ? 'var(--bg-surface)' : 'transparent',
                color: selectedLink === 'wifi' ? 'var(--text-primary)' : 'var(--text-secondary)',
              }}
            >
              <Wifi className="h-3.5 w-3.5" />
              <span>Wi-Fi</span>
            </button>
            <button
              type="button"
              onClick={() => setSelectedLink('self')}
              className="inline-flex items-center gap-1.5 rounded px-3 py-1.5 text-xs font-medium cursor-pointer min-h-9 whitespace-nowrap"
              style={{
                backgroundColor: selectedLink === 'self' ? 'var(--bg-surface)' : 'transparent',
                color: selectedLink === 'self' ? 'var(--text-primary)' : 'var(--text-secondary)',
              }}
            >
              <Smartphone className="h-3.5 w-3.5" />
              <span>Self Mode</span>
            </button>
          </div>
        </div>
        <div className="pt-3 divider-t">
          <div className="text-sm font-semibold" style={{ color: 'var(--text-primary)' }}>
            {linkDetails[selectedLink].title}
          </div>
          <p className="mt-1 text-sm max-w-3xl" style={{ color: 'var(--text-secondary)' }}>
            {linkDetails[selectedLink].body}
          </p>
        </div>
      </section>

      {/* Saved trips table */}
      <section className="surface-panel rounded-xl overflow-hidden">
        <div className="px-6 py-4 divider-b flex items-center justify-between gap-4">
          <h2 className="text-sm font-semibold" style={{ color: 'var(--text-primary)' }}>
            Saved trips
          </h2>
          <span className="text-xs font-mono-data" style={{ color: 'var(--text-muted)' }}>
            {savedTrips.length} stored locally
          </span>
        </div>
        {savedTrips.length === 0 ? (
          <div className="px-6 py-8 text-sm" style={{ color: 'var(--text-secondary)' }}>
            No saved trips yet. Move the speed slider (or enable Browser GPS), press Start, and click Save to keep a trip record in this browser.
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead>
                <tr className="divider-b text-xs" style={{ color: 'var(--text-muted)' }}>
                  <th className="px-6 py-3 text-left font-medium">Recorded</th>
                  <th className="px-4 py-3 text-right font-medium">Duration</th>
                  <th className="px-4 py-3 text-right font-medium">Distance</th>
                  <th className="px-4 py-3 text-right font-medium">Avg speed</th>
                  <th className="px-4 py-3 text-right font-medium">Max speed</th>
                  <th className="px-6 py-3 text-right font-medium">Action</th>
                </tr>
              </thead>
              <tbody>
                {savedTrips.map((t) => (
                  <tr key={t.id} className="divider-b last:border-b-0">
                    <td className="px-6 py-3 whitespace-nowrap" style={{ color: 'var(--text-primary)' }}>
                      {t.endedAt}
                    </td>
                    <td className="px-4 py-3 text-right font-mono-data whitespace-nowrap" style={{ color: 'var(--text-secondary)' }}>
                      {formatDuration(t.durationSec)}
                    </td>
                    <td className="px-4 py-3 text-right font-mono-data whitespace-nowrap" style={{ color: 'var(--text-primary)' }}>
                      {(t.distanceKm * u.distFactor).toFixed(2)} {u.distUnit}
                    </td>
                    <td className="px-4 py-3 text-right font-mono-data whitespace-nowrap" style={{ color: 'var(--text-secondary)' }}>
                      {(t.avgSpeedKmh * u.speedFactor).toFixed(1)} {u.speedUnit}
                    </td>
                    <td className="px-4 py-3 text-right font-mono-data whitespace-nowrap" style={{ color: 'var(--text-secondary)' }}>
                      {(t.maxSpeedKmh * u.speedFactor).toFixed(1)} {u.speedUnit}
                    </td>
                    <td className="px-6 py-3 text-right whitespace-nowrap">
                      <button
                        type="button"
                        onClick={() => handleDeleteTrip(t.id)}
                        className="inline-flex items-center gap-1 rounded px-2 py-1 text-xs cursor-pointer hover:opacity-80"
                        style={{ color: 'var(--text-muted)' }}
                        aria-label={`Delete trip from ${t.endedAt}`}
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </div>
  );
}
