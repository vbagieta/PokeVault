import { useEffect, useRef, useState } from 'preact/hooks';
import { initCore, startAutoPriceSync } from './core';
import { CardDetailSheet, type DetailTarget } from './ui/components/CardDetailSheet';
import { FloatingNavBar, type AppTab } from './ui/components/FloatingNavBar';
import { Toast } from './ui/components/Toast';
import { ChartScreen } from './ui/screens/ChartScreen';
import { CollectionScreen } from './ui/screens/CollectionScreen';
import { SetsScreen } from './ui/screens/SetsScreen';
import { SettingsScreen } from './ui/screens/SettingsScreen';

export function App() {
  const [tab, setTab] = useState<AppTab>('collection');
  const prevTabRef = useRef<AppTab>('collection');
  const [detailTarget, setDetailTarget] = useState<DetailTarget | null>(null);
  const [toastMsg, setToastMsg] = useState<string | null>(null);
  const toastTimer = useRef<number | null>(null);

  useEffect(() => {
    initCore();
    return startAutoPriceSync();
  }, []);

  const showToast = (msg: string) => {
    setToastMsg(msg);
    if (toastTimer.current != null) window.clearTimeout(toastTimer.current);
    toastTimer.current = window.setTimeout(() => setToastMsg(null), 2200);
  };

  const openSettings = () => {
    if (tab !== 'settings') {
      prevTabRef.current = tab;
      setTab('settings');
      window.scrollTo(0, 0);
    }
  };

  const closeSettings = () => {
    setTab(prevTabRef.current === 'settings' ? 'collection' : prevTabRef.current);
  };

  return (
    <>
      {tab === 'collection' && (
        <CollectionScreen
          onOpenSettings={openSettings}
          onOpenSets={() => setTab('sets')}
          onSelectTarget={setDetailTarget}
        />
      )}
      {tab === 'sets' && (
        <SetsScreen onOpenSettings={openSettings} onSelectTarget={setDetailTarget} />
      )}
      {tab === 'chart' && <ChartScreen onOpenSettings={openSettings} />}
      {tab === 'settings' && <SettingsScreen onBack={closeSettings} onToast={showToast} />}

      <FloatingNavBar current={tab} onNavigate={setTab} />
      <CardDetailSheet target={detailTarget} onClose={() => setDetailTarget(null)} onToast={showToast} />
      <Toast message={toastMsg} />
    </>
  );
}
