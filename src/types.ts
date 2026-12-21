export type SkinId = 'dark' | 'sunlight' | 'night' | 'monochrome';
export type SpeedUnit = 'kmh' | 'mph' | 'kn';
export type NavTab = 'cockpit' | 'radio' | 'headset' | 'repository' | 'build';

export interface SavedTrip {
  id: string;
  endedAt: string;
  durationSec: number;
  distanceKm: number;
  maxSpeedKmh: number;
  avgSpeedKmh: number;
}

export interface RadioStation {
  stationuuid: string;
  name: string;
  url_resolved: string;
  country: string;
  language: string;
  tags: string;
  bitrate: number;
}

export interface PairedHeadset {
  id: string;
  name: string;
  type: 'intercom' | 'helmet-audio' | 'earbuds';
  profile: string;
  androidNote: string;
}

export const UNIT_CONFIG: Record<
  SpeedUnit,
  {
    label: string;
    speedUnit: string;
    distUnit: string;
    speedFactor: number;
    distFactor: number;
    maxDial: number;
  }
> = {
  kmh: {
    label: 'km/h · km',
    speedUnit: 'km/h',
    distUnit: 'km',
    speedFactor: 1,
    distFactor: 1,
    maxDial: 180,
  },
  mph: {
    label: 'mph · mi',
    speedUnit: 'mph',
    distUnit: 'mi',
    speedFactor: 0.621371,
    distFactor: 0.621371,
    maxDial: 120,
  },
  kn: {
    label: 'knots · nm',
    speedUnit: 'kn',
    distUnit: 'nm',
    speedFactor: 0.539957,
    distFactor: 0.539957,
    maxDial: 100,
  },
};

export function formatDuration(totalSec: number): string {
  const s = Math.max(0, Math.floor(totalSec));
  const hrs = Math.floor(s / 3600);
  const mins = Math.floor((s % 3600) / 60);
  const secs = s % 60;
  const mm = String(mins).padStart(2, '0');
  const ss = String(secs).padStart(2, '0');
  return hrs > 0 ? `${hrs}:${mm}:${ss}` : `${mm}:${ss}`;
}

export function skinLabel(id: SkinId): string {
  switch (id) {
    case 'dark':
      return 'Dark';
    case 'sunlight':
      return 'Sunlight';
    case 'night':
      return 'Night';
    case 'monochrome':
      return 'Monochrome';
  }
}
