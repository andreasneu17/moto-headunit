import { useEffect, useRef, useState } from 'react';
import {
  AlertTriangle,
  Heart,
  Pause,
  Play,
  Radio,
  Search,
  SkipBack,
  SkipForward,
  Volume2,
  X,
} from 'lucide-react';
import type { RadioStation } from '../types';

const FAVORITES_KEY = 'moto_headunit_radio_favs_v1';
const CACHE_KEY = 'moto_headunit_radio_cache_v1';

function loadJson<T>(key: string, fallback: T): T {
  try {
    const raw = window.localStorage.getItem(key);
    if (!raw) return fallback;
    return JSON.parse(raw) as T;
  } catch {
    return fallback;
  }
}

export function RadioView() {
  const [query, setQuery] = useState('');
  const [country, setCountry] = useState('');
  const [stations, setStations] = useState<RadioStation[]>(() => loadJson<RadioStation[]>(CACHE_KEY, []));
  const [favorites, setFavorites] = useState<RadioStation[]>(() => loadJson<RadioStation[]>(FAVORITES_KEY, []));
  const [tab, setTab] = useState<'directory' | 'favorites'>('directory');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [activeStation, setActiveStation] = useState<RadioStation | null>(null);
  const [isPlaying, setIsPlaying] = useState(false);
  const [volume, setVolume] = useState(0.75);
  const [playbackError, setPlaybackError] = useState('');
  const [pendingHttpStation, setPendingHttpStation] = useState<RadioStation | null>(null);

  const audioRef = useRef<HTMLAudioElement | null>(null);

  useEffect(() => {
    try {
      window.localStorage.setItem(FAVORITES_KEY, JSON.stringify(favorites));
    } catch {
      // Ignore storage errors
    }
  }, [favorites]);

  useEffect(() => {
    if (audioRef.current) {
      audioRef.current.volume = volume;
    }
  }, [volume]);

  const fetchStations = async (searchName: string, searchCountry: string) => {
    setLoading(true);
    setError('');
    try {
      const params = new URLSearchParams({
        limit: '16',
        hidebroken: 'true',
        order: 'clickcount',
        reverse: 'true',
      });
      if (searchName.trim()) params.set('name', searchName.trim());
      if (searchCountry.trim()) params.set('country', searchCountry.trim());

      const res = await fetch(`https://de1.api.radio-browser.info/json/stations/search?${params.toString()}`);
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      const data = (await res.json()) as RadioStation[];
      const cleaned = data.filter((s) => s.name && s.url_resolved);
      setStations(cleaned);
      try {
        window.localStorage.setItem(CACHE_KEY, JSON.stringify(cleaned));
      } catch {
        // Ignore storage errors
      }
      if (cleaned.length === 0) {
        setError('No stations matched that filter.');
      }
    } catch {
      setError('Could not reach Radio Browser directory. Showing cached results if available.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    if (stations.length === 0) {
      void fetchStations('', '');
    }
  }, []);

  const startStation = (station: RadioStation, allowHttp = false) => {
    setPlaybackError('');
    if (station.url_resolved.startsWith('http://') && !allowHttp) {
      setPendingHttpStation(station);
      return;
    }
    setActiveStation(station);
    const el = audioRef.current;
    if (!el) return;
    el.src = station.url_resolved;
    el.volume = volume;
    void el
      .play()
      .then(() => setIsPlaying(true))
      .catch(() => {
        setIsPlaying(false);
        setPlaybackError('Stream could not start in this browser (mixed content, CORS, or codec unsupported).');
      });
  };

  const togglePlay = () => {
    const el = audioRef.current;
    if (!el || !activeStation) return;
    if (isPlaying) {
      el.pause();
      setIsPlaying(false);
    } else {
      void el
        .play()
        .then(() => setIsPlaying(true))
        .catch(() => setPlaybackError('Playback blocked by the browser or stream server.'));
    }
  };

  const activeList = tab === 'favorites' ? favorites : stations;
  const secureQueue = activeList.filter((s) => s.url_resolved.startsWith('https://'));

  const stepStation = (delta: number) => {
    if (secureQueue.length === 0) return;
    const currentIdx = activeStation
      ? secureQueue.findIndex((s) => s.stationuuid === activeStation.stationuuid)
      : -1;
    const nextIdx = (currentIdx + delta + secureQueue.length) % secureQueue.length;
    startStation(secureQueue[nextIdx], false);
  };

  const isFavorite = (uuid: string) => favorites.some((f) => f.stationuuid === uuid);
  const toggleFavorite = (station: RadioStation) => {
    setFavorites((prev) =>
      prev.some((f) => f.stationuuid === station.stationuuid)
        ? prev.filter((f) => f.stationuuid !== station.stationuuid)
        : [station, ...prev]
    );
  };

  return (
    <div className="space-y-6">
      <audio
        ref={audioRef}
        onPause={() => setIsPlaying(false)}
        onPlay={() => setIsPlaying(true)}
        onError={() => {
          setIsPlaying(false);
          if (activeStation) {
            setPlaybackError('Stream error or format unsupported by this browser.');
          }
        }}
      />

      {/* Now Playing Transport Deck */}
      <section className="surface-panel rounded-xl p-6 flex flex-col lg:flex-row lg:items-center lg:justify-between gap-5">
        <div className="flex items-start gap-4 min-w-0">
          <div
            className="flex h-12 w-12 shrink-0 items-center justify-center rounded-lg"
            style={{ backgroundColor: 'var(--accent-soft)', color: 'var(--accent)' }}
          >
            <Radio className="h-6 w-6" />
          </div>
          <div className="min-w-0">
            <h1 className="text-lg font-semibold truncate" style={{ color: 'var(--text-primary)' }}>
              {activeStation ? activeStation.name : 'Radio Browser deck'}
            </h1>
            <p className="text-sm truncate" style={{ color: 'var(--text-secondary)' }}>
              {activeStation
                ? `${activeStation.country || 'International'} · ${activeStation.bitrate || '—'} kbps · ${activeStation.url_resolved.startsWith('https://') ? 'HTTPS' : 'HTTP unencrypted'}`
                : 'Select a station below to stream live audio. Favorites and results cache locally.'}
            </p>
            {playbackError && (
              <p className="mt-1 text-xs" style={{ color: 'var(--status-err)' }}>
                {playbackError}
              </p>
            )}
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-3 shrink-0">
          <button
            type="button"
            onClick={() => stepStation(-1)}
            disabled={secureQueue.length === 0}
            className="surface-muted inline-flex h-11 w-11 items-center justify-center rounded-lg cursor-pointer disabled:opacity-40"
            aria-label="Previous secure station"
          >
            <SkipBack className="h-4 w-4" />
          </button>
          <button
            type="button"
            onClick={togglePlay}
            disabled={!activeStation}
            className="btn-accent inline-flex h-11 items-center gap-2 rounded-lg px-5 text-sm font-semibold cursor-pointer disabled:opacity-40"
          >
            {isPlaying ? <Pause className="h-4 w-4" /> : <Play className="h-4 w-4" />}
            <span>{isPlaying ? 'Pause' : 'Play'}</span>
          </button>
          <button
            type="button"
            onClick={() => stepStation(1)}
            disabled={secureQueue.length === 0}
            className="surface-muted inline-flex h-11 w-11 items-center justify-center rounded-lg cursor-pointer disabled:opacity-40"
            aria-label="Next secure station"
          >
            <SkipForward className="h-4 w-4" />
          </button>

          <div className="flex items-center gap-2 pl-2">
            <Volume2 className="h-4 w-4" style={{ color: 'var(--text-muted)' }} />
            <input
              type="range"
              min={0}
              max={1}
              step={0.05}
              value={volume}
              onChange={(e) => setVolume(Number(e.target.value))}
              aria-label="Volume"
              className="moto-slider w-24"
            />
          </div>
        </div>
      </section>

      {/* Search & Tabs */}
      <section className="surface-panel rounded-xl p-6 space-y-5">
        <div className="flex flex-col md:flex-row md:items-center md:justify-between gap-4">
          <div className="inline-flex items-center gap-1 rounded-lg p-1 surface-muted self-start">
            <button
              type="button"
              onClick={() => setTab('directory')}
              className="rounded-md px-3 py-1.5 text-xs font-medium cursor-pointer min-h-9 whitespace-nowrap"
              style={{
                backgroundColor: tab === 'directory' ? 'var(--bg-surface)' : 'transparent',
                color: tab === 'directory' ? 'var(--text-primary)' : 'var(--text-secondary)',
              }}
            >
              Directory ({stations.length})
            </button>
            <button
              type="button"
              onClick={() => setTab('favorites')}
              className="rounded-md px-3 py-1.5 text-xs font-medium cursor-pointer min-h-9 whitespace-nowrap"
              style={{
                backgroundColor: tab === 'favorites' ? 'var(--bg-surface)' : 'transparent',
                color: tab === 'favorites' ? 'var(--text-primary)' : 'var(--text-secondary)',
              }}
            >
              Favorites ({favorites.length})
            </button>
          </div>

          {tab === 'directory' && (
            <form
              onSubmit={(e) => {
                e.preventDefault();
                void fetchStations(query, country);
              }}
              className="flex flex-wrap items-center gap-2"
            >
              <input
                type="text"
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                placeholder="Station name or genre"
                className="surface-muted rounded-lg px-3 py-2 text-sm min-h-10 w-48"
                style={{ color: 'var(--text-primary)' }}
              />
              <input
                type="text"
                value={country}
                onChange={(e) => setCountry(e.target.value)}
                placeholder="Country (optional)"
                className="surface-muted rounded-lg px-3 py-2 text-sm min-h-10 w-40"
                style={{ color: 'var(--text-primary)' }}
              />
              <button
                type="submit"
                disabled={loading}
                className="btn-accent inline-flex items-center gap-1.5 rounded-lg px-4 py-2 text-xs font-semibold cursor-pointer min-h-10"
              >
                <Search className="h-3.5 w-3.5" />
                <span>{loading ? 'Searching…' : 'Search'}</span>
              </button>
            </form>
          )}
        </div>

        {error && (
          <p className="text-xs" style={{ color: 'var(--status-warn)' }}>
            {error}
          </p>
        )}

        <div className="divide-y" style={{ borderColor: 'var(--border-subtle)' }}>
          {activeList.length === 0 ? (
            <div className="py-8 text-sm" style={{ color: 'var(--text-secondary)' }}>
              {tab === 'favorites'
                ? 'No favorite stations saved yet. Click the heart icon on any directory station to save it locally.'
                : loading
                  ? 'Loading stations from Radio Browser...'
                  : 'No stations to show.'}
            </div>
          ) : (
            activeList.map((st) => {
              const selected = activeStation?.stationuuid === st.stationuuid;
              const isHttp = st.url_resolved.startsWith('http://');
              const fav = isFavorite(st.stationuuid);
              return (
                <div
                  key={st.stationuuid}
                  className="flex items-center justify-between gap-4 py-3"
                  style={{ borderColor: 'var(--border-subtle)' }}
                >
                  <button
                    type="button"
                    onClick={() => startStation(st, false)}
                    className="flex-1 min-w-0 text-left cursor-pointer"
                  >
                    <div
                      className="text-sm font-medium truncate"
                      style={{ color: selected ? 'var(--accent)' : 'var(--text-primary)' }}
                    >
                      {st.name}
                    </div>
                    <div className="text-xs truncate mt-0.5" style={{ color: 'var(--text-muted)' }}>
                      {[
                        st.country || 'International',
                        st.language || null,
                        st.bitrate ? `${st.bitrate} kbps` : null,
                        isHttp ? 'HTTP (unencrypted)' : 'HTTPS',
                      ]
                        .filter(Boolean)
                        .join(' · ')}
                    </div>
                  </button>

                  <div className="flex items-center gap-2 shrink-0">
                    <button
                      type="button"
                      onClick={() => toggleFavorite(st)}
                      className="surface-muted inline-flex h-9 w-9 items-center justify-center rounded-md cursor-pointer"
                      aria-label={fav ? `Remove ${st.name} from favorites` : `Save ${st.name} to favorites`}
                      style={{ color: fav ? 'var(--accent)' : 'var(--text-muted)' }}
                    >
                      <Heart className="h-4 w-4" fill={fav ? 'currentColor' : 'none'} />
                    </button>
                    <button
                      type="button"
                      onClick={() => startStation(st, false)}
                      className="surface-muted rounded-md px-3 py-1.5 text-xs font-medium cursor-pointer min-h-9"
                      style={{ color: 'var(--text-primary)' }}
                    >
                      {selected && isPlaying ? 'Playing' : 'Listen'}
                    </button>
                  </div>
                </div>
              );
            })
          )}
        </div>
      </section>

      {/* Unencrypted HTTP Warning Modal (matches Moto README policy; no window.alert) */}
      {pendingHttpStation && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center p-4"
          style={{ backgroundColor: 'rgba(0, 0, 0, 0.7)' }}
          role="dialog"
          aria-modal="true"
          aria-labelledby="http-warning-title"
        >
          <div className="surface-panel w-full max-w-md rounded-xl p-6 space-y-4">
            <div className="flex items-start justify-between gap-4">
              <div className="flex items-center gap-2" style={{ color: 'var(--status-warn)' }}>
                <AlertTriangle className="h-5 w-5 shrink-0" />
                <h2 id="http-warning-title" className="text-base font-semibold" style={{ color: 'var(--text-primary)' }}>
                  Unencrypted HTTP stream
                </h2>
              </div>
              <button
                type="button"
                onClick={() => setPendingHttpStation(null)}
                className="cursor-pointer p-1"
                style={{ color: 'var(--text-muted)' }}
                aria-label="Close warning"
              >
                <X className="h-4 w-4" />
              </button>
            </div>
            <p className="text-sm" style={{ color: 'var(--text-secondary)' }}>
              <strong>{pendingHttpStation.name}</strong> uses an unencrypted <span className="font-mono-data">http://</span> stream. Just like the Android Moto edition, playback requires explicit confirmation and may be blocked by browser mixed-content rules.
            </p>
            <div className="flex items-center justify-end gap-2 pt-2">
              <button
                type="button"
                onClick={() => setPendingHttpStation(null)}
                className="surface-muted rounded-lg px-4 py-2 text-xs font-medium cursor-pointer min-h-10"
                style={{ color: 'var(--text-primary)' }}
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={() => {
                  const s = pendingHttpStation;
                  setPendingHttpStation(null);
                  startStation(s, true);
                }}
                className="btn-accent rounded-lg px-4 py-2 text-xs font-semibold cursor-pointer min-h-10"
              >
                Play anyway
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
