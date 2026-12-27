/** Hauptlayout: Titelleiste, Seitenleiste mit Konto, abgerundete Inhaltsfläche mit animierten Seiten, Fortschrittsleiste. */
import { useCallback, useEffect, useState } from 'react';
import { AccountMenu } from './components/AccountMenu';
import { SceneBackdrop } from './components/Scene';
import { LaunchBar, Toasts } from './components/Common';
import { ConfirmHost } from './components/Confirm';
import { SetupWizard } from './components/SetupWizard';
import { Sidebar } from './components/Sidebar';
import { Splash } from './components/Splash';
import { TitleBar } from './components/TitleBar';
import { ReportDialog } from './components/ReportDialog';
import { Home } from './pages/Home';
import { Extras } from './pages/Extras';
import { Servers } from './pages/Servers';
import { Shop } from './pages/Shop';
import { Modpacks } from './pages/Modpacks';
import { Settings } from './pages/Settings';
import { AppProvider, useApp } from './store';
import { setTranslateLanguage } from './autotranslate';

function Shell() {
  const { page, packId, reloadInstances, progress, download, settings } = useApp();

  // Texte mit fest im Code stehendem Deutsch (Shop, Server ...) bei Sprache Englisch uebersetzen
  const language = settings?.language ?? 'de';
  useEffect(() => setTranslateLanguage(language), [language]);
  const [booted, setBooted] = useState(false);
  /** true, sobald der Ladebildschirm abtritt: ab dann laufen die Einlauf-Animationen */
  const [entered, setEntered] = useState(false);
  const onSplashLeaving = useCallback(() => setEntered(true), []);
  const onSplashDone = useCallback(() => {
    setBooted(true);
    void reloadInstances(); // Standard-Instanz wurde ggf. gerade angelegt
  }, [reloadInstances]);

  return (
    <div className={`flex h-full flex-col ${entered ? '' : 'app-pre'} ${booted ? '' : 'app-boot'}`}>
      <SceneBackdrop />
      <TitleBar right={<AccountMenu />} />
      <div className="flex min-h-0 flex-1">
        <Sidebar />
        {/* Inhalt: eine ruhige, abgerundete Fläche neben der Seitenleiste */}
        <main className={`view-page panel-in relative mb-2 mr-2 flex min-w-0 flex-1 flex-col overflow-hidden rounded-2xl border border-white/[0.06] ${page === 'home' ? '' : 'bg-ink-950/40'}`} style={{ ['--base' as string]: '80ms' }}>
          <div className={`min-h-0 flex-1 overflow-y-auto ${page === 'home' ? 'p-2.5' : 'pb-8 pl-9 pr-6 pt-8 [scrollbar-gutter:stable]'}`}>
            {/* key = page → Animation bei jedem Seitenwechsel */}
            <div key={`${page}-${packId ?? ''}`} className={`page-enter ${page === 'home' ? 'h-full' : ''}`}>
              {page === 'home' && <Home />}
              {page === 'modpacks' && <Modpacks />}
              {page === 'servers' && <Servers />}
              {page === 'shop' && <Shop />}
              {page === 'extras' && <Extras />}
              {page === 'settings' && <Settings />}
            </div>
            {(progress || download) && <div className="h-20" />}
          </div>
          <LaunchBar />
        </main>
      </div>
      <ReportDialog />
      <Toasts />
      <ConfirmHost />
      {booted && settings && !settings.setupDone && <SetupWizard />}
      {!booted && <Splash onDone={onSplashDone} onLeaving={onSplashLeaving} />}
    </div>
  );
}

export default function App() {
  return (
    <AppProvider>
      <Shell />
    </AppProvider>
  );
}
